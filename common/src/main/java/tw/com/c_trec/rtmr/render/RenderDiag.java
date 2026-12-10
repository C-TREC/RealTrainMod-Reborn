package tw.com.c_trec.rtmr.render;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderPerf;
import tw.com.c_trec.rtmr.render.retained.BlockEntityKinds;
import tw.com.c_trec.rtmr.render.retained.RetainedCache;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The client command {@code /rtmrender} (registered by the loader modules, never sent to the server): switches the
 * render optimizations off / on while playing, so that a rendering error can be traced to the one that causes it. A
 * line at the top left lists what is off (visible in screenshots); every change is logged. Nothing is saved: "off"
 * lasts until the game is closed, "on" goes back to what rtm.cfg (and the -Drtm.perf.* start-up switches) say.
 * <pre>
 * /rtmrender                 list of the switches (on / off)
 * /rtmrender NAME off|on     one switch (NAME: see the list; several: a+b+c)
 * /rtmrender all off|on      every switch
 * /rtmrender info            switches, shader pack, GL renderer into the chat and the log
 * </pre>
 * Came from the 0.3.5 render diagnostics builds; part of every build since 0.3.6.
 */
@Environment(EnvType.CLIENT)
public final class RenderDiag {
    private RenderDiag() {
    }

    public static final String NAME = "rtmrender";
    /** switches fed by rtm.cfg (RenderConfig#apply reads them from a JVM property first) */
    private static final String[] CONFIG = {"trainreplay", "bereplay", "beregion", "wirereplay", "wireregion", "railnear",
            "railthrottle", "replaybake", "crossbatch", "crossgroup", "instanced", "iriscull", "mergebake", "railprewarm", "animsmooth"};
    /** RenderPerf switches set by RenderPerf#applyMode */
    private static final String[] PERF = {"arena", "drawpath", "cull", "stream", "uniforms", "merge", "compactlists", "applyonce",
            "modelcache", "railsamples", "railgeom", "fastdraw", "batch", "multidraw", "iriscarry", "iristhrottle", "iriscache",
            "vehiclecarry", "texgenfast"};
    private static final String[] KINDS = {"ornament", "railroadSign", "machine", "signal", "rail"};
    /** every switch name, in list order (description: lang key rtm.renderdiag.switch.NAME) */
    private static final Set<String> SWITCHES = new LinkedHashSet<>();
    /** switches turned off with the command */
    private static final TreeSet<String> OFF = new TreeSet<>();
    /** rtm.perf.* switches given as false at start-up (kept off when the command turns them on again) */
    private static final Set<String> STARTUP_OFF = new HashSet<>();
    /** the car's own translucent parts with depth writes (RenderVehicleBase, 2026-12-05) */
    public static boolean vehicleTranslucentDepth = true;

    static {
        for (String n : CONFIG) SWITCHES.add(n);
        for (String n : PERF) SWITCHES.add(n);
        for (String k : KINDS) SWITCHES.add("be." + k);
        SWITCHES.add("vdepth");
        for (String n : CONFIG) if ("false".equals(System.getProperty("rtm.perf." + n))) STARTUP_OFF.add(n);
        for (String n : PERF) if ("false".equals(System.getProperty("rtm.perf." + n))) STARTUP_OFF.add(n);
    }

    /** the command tree; Fabric registers it with its client command dispatcher, Forge in RegisterClientCommandsEvent */
    public static <S> LiteralArgumentBuilder<S> command() {
        return LiteralArgumentBuilder.<S>literal(NAME)
                .executes(c -> onCommand(""))
                .then(RequiredArgumentBuilder.<S, String>argument("args", StringArgumentType.greedyString())
                        .suggests((c, b) -> {
                            String typed = b.getRemaining();
                            SuggestionsBuilder w = b.createOffset(b.getStart() + typed.lastIndexOf(' ') + 1);
                            complete(typed).forEach(w::suggest);
                            return w.buildFuture();
                        })
                        .executes(c -> onCommand(StringArgumentType.getString(c, "args"))));
    }

    /** completions of the last word of the argument text {@code typed} (several names: a+b) */
    static List<String> complete(String typed) {
        String[] w = typed.split(" ", -1);
        String last = w[w.length - 1];
        List<String> out = new ArrayList<>();
        if (w.length == 1) {
            String head = last.substring(0, last.lastIndexOf('+') + 1);
            if (head.isEmpty()) {
                out.add("info");
                out.add("all");
            }
            for (String n : SWITCHES) out.add(head + n);
        } else if (w.length == 2 && !w[0].equals("info")) {
            out.add("off");
            out.add("on");
        }
        out.removeIf(s -> !s.startsWith(last));
        return out;
    }

    private static int onCommand(String args) {
        Minecraft.getInstance().execute(() -> {
            try {
                run(args.trim().split("\\s+"));
            } catch (RuntimeException e) {
                say(Component.translatable("rtm.renderdiag.failed", e.toString()).withStyle(ChatFormatting.RED));
                RTMCore.LOGGER.error("[renderdiag] /{} {}", NAME, args, e);
            }
        });
        return 1;
    }

    private static void run(String[] a) {
        if (a.length == 0 || a[0].isEmpty()) {
            list();
            return;
        }
        if (a[0].equals("info")) {
            info();
            return;
        }
        if (a.length < 2 || !(a[1].equals("on") || a[1].equals("off"))) {
            say(Component.translatable("rtm.renderdiag.usage").withStyle(ChatFormatting.YELLOW));
            return;
        }
        boolean on = a[1].equals("on");
        List<String> names = new ArrayList<>();
        if (a[0].equals("all")) {
            names.addAll(SWITCHES);
        } else {
            for (String n : a[0].split("[+,]")) {
                if (!SWITCHES.contains(n)) {
                    say(Component.translatable("rtm.renderdiag.unknown", n).withStyle(ChatFormatting.RED));
                    return;
                }
                names.add(n);
            }
        }
        if (on) names.forEach(OFF::remove);
        else OFF.addAll(names);
        apply();
        say(prefix().append(Component.translatable(on ? "rtm.renderdiag.turned_on" : "rtm.renderdiag.turned_off",
                String.join(", ", names), offList())).withStyle(ChatFormatting.GREEN));
        RTMCore.LOGGER.info("[renderdiag] {} {} -> off {}", a[0], a[1], OFF);
    }

    /** puts the switches in the state of {@link #OFF} (the others as rtm.cfg / the start-up switches say) and drops what was built */
    private static void apply() {
        List<String> perfOff = new ArrayList<>();
        for (String n : PERF) if (OFF.contains(n) || STARTUP_OFF.contains(n)) perfOff.add(n);
        RenderPerf.applyMode(perfOff.isEmpty() ? "opt" : "opt-" + String.join("+", perfOff));
        for (String n : CONFIG) {
            if (OFF.contains(n) || STARTUP_OFF.contains(n)) System.setProperty("rtm.perf." + n, "false");
            else System.clearProperty("rtm.perf." + n);
        }
        RenderConfig.apply();
        for (int i = 0; i < KINDS.length; ++i) {
            if (OFF.contains("be." + KINDS[i])) {
                RetainedCache<?> c = BlockEntityKinds.ALL.get(i);
                c.enabled = false;
                if (c.sections.enabled) c.sections.clear();
                c.sections.enabled = false;
            }
        }
        vehicleTranslucentDepth = !OFF.contains("vdepth");
        // what was built with the old switches is built again
        LegacyGL.requestMeshRebuild();
        LegacyGL.freeReplayBakes();
        for (RetainedCache<?> c : BlockEntityKinds.ALL) if (c.sections.enabled) c.sections.clear();
        if (WiringRenderCache.CACHE.sections.enabled) WiringRenderCache.CACHE.sections.clear();
    }

    private static void list() {
        say(prefix().append(Component.translatable("rtm.renderdiag.header", "/" + NAME)).withStyle(ChatFormatting.YELLOW));
        for (String n : SWITCHES) {
            boolean off = OFF.contains(n);
            say(Component.empty()
                    .append(Component.translatable(off ? "rtm.renderdiag.state_off" : "rtm.renderdiag.state_on")
                            .withStyle(off ? ChatFormatting.RED : ChatFormatting.GREEN))
                    .append(" ")
                    .append(Component.literal(n).withStyle(ChatFormatting.WHITE))
                    .append(" ")
                    .append(Component.translatable("rtm.renderdiag.switch." + n).withStyle(ChatFormatting.GRAY)));
        }
    }

    private static void info() {
        Minecraft mc = Minecraft.getInstance();
        String gl = com.mojang.blaze3d.platform.GlUtil.getRenderer() + " / " + com.mojang.blaze3d.platform.GlUtil.getOpenGLVersion();
        String shaderKey = IrisCompat.loaded() ? (IrisCompat.isShaderPackInUse() ? "rtm.renderdiag.shader.in_use" : "rtm.renderdiag.shader.unused")
                : "rtm.renderdiag.shader.absent";
        boolean fabulous = Minecraft.useShaderTransparency();
        say(prefix().append(Component.translatable("rtm.renderdiag.info", offList(), Component.translatable(shaderKey),
                CommonComponents.optionStatus(fabulous), gl, mc.options.getEffectiveRenderDistance())).withStyle(ChatFormatting.YELLOW));
        RTMCore.LOGGER.info("[renderdiag] info: off {} | iris {} | fabulous {} | GL {} | render distance {}", OFF, shaderKey,
                fabulous, gl, mc.options.getEffectiveRenderDistance());
    }

    /** top left, while something is off */
    public static void hud(GuiGraphics g) {
        if (OFF.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        g.drawString(mc.font, Component.translatable("rtm.renderdiag.hud", String.join(", ", OFF)), 2, 2, 0xFFFF5555, true);
    }

    private static Component offList() {
        return OFF.isEmpty() ? Component.translatable("rtm.renderdiag.none") : Component.literal(String.join(", ", OFF));
    }

    private static MutableComponent prefix() {
        return Component.translatable("rtm.renderdiag.prefix");
    }

    private static void say(Component c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(c, false);
    }
}
