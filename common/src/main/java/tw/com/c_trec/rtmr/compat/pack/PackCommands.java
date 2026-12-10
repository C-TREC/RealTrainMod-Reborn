package tw.com.c_trec.rtmr.compat.pack;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;

/**
 * port addition (pack manager, phase 2): {@code /rtm packs} (level 2): without arguments the load summary as before;
 * {@code list}, {@code enable <pack>}, {@code disable <pack>} (resourcepacks mode; saved to rtm_modelpacks.json, applied by
 * {@code reload}), {@code reload}. Pack ids are tab-completed.
 */
public final class PackCommands {
    private PackCommands() {
    }

    private static Component tr(String key, String fallback, Object... args) {
        return Component.translatableWithFallback(key, fallback, args);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        SuggestionProvider<CommandSourceStack> disabled = (ctx, b) -> SharedSuggestionProvider.suggest(ids(false), b);
        SuggestionProvider<CommandSourceStack> enabled = (ctx, b) -> SharedSuggestionProvider.suggest(ids(true), b);
        dispatcher.register(Commands.literal("rtm")
                .then(Commands.literal("packs")
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            for (String line : PackLoadReport.summaryLines()) {
                                ctx.getSource().sendSuccess(() -> Component.literal(line), false);
                            }
                            return 1;
                        })
                        .then(Commands.literal("list").executes(PackCommands::list))
                        .then(Commands.literal("reload").executes(ctx -> reload(ctx, false))
                                // port (resource reload skip): Minecraft's resource reload runs whatever changed
                                .then(Commands.literal("full").executes(ctx -> reload(ctx, true))))
                        .then(Commands.literal("enable")
                                .then(Commands.argument("pack", StringArgumentType.greedyString()).suggests(disabled)
                                        .executes(ctx -> setEnabled(ctx, true))))
                        .then(Commands.literal("disable")
                                .then(Commands.argument("pack", StringArgumentType.greedyString()).suggests(enabled)
                                        .executes(ctx -> setEnabled(ctx, false))))));
    }

    /** pack ids (resourcepacks mode) that are enabled / disabled */
    private static List<String> ids(boolean enabled) {
        List<String> ids = new ArrayList<>();
        if (PackLoadMode.current() != PackLoadMode.RESOURCEPACKS) return ids;
        for (RtmPackManager.PackInfo p : RtmPackManager.listPacks()) {
            if (!p.builtin() && p.enabled() == enabled) ids.add(p.id());
        }
        return ids;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        PackLoadMode mode = PackLoadMode.current();
        src.sendSuccess(() -> tr("rtm.packmgr.cmd.mode", "Pack load mode: %s", mode.configValue), false);
        for (RtmPackManager.PackInfo p : RtmPackManager.listPacks()) {
            String state = p.builtin() ? "[*]" : !p.enabled() ? "[ ]" : !p.present() ? "[?]" : p.order() < 0 ? "[x]" : "[" + (p.order() + 1) + "]";
            String line = String.format("%s %s  models %d%s", state, p.id(), p.modelCount(),
                    p.errorCount() > 0 ? ", errors " + p.errorCount() : "");
            src.sendSuccess(() -> Component.literal(line), false);
        }
        if (mode == PackLoadMode.MODS) {
            src.sendSuccess(() -> tr("rtm.packmgr.cmd.mods_mode", "Packs come from the mods folder; set ModelPack/packLoadMode=resourcepacks in config/rtm.cfg to manage them here."), false);
        }
        return 1;
    }

    private static int setEnabled(CommandContext<CommandSourceStack> ctx, boolean enable) {
        CommandSourceStack src = ctx.getSource();
        if (PackLoadMode.current() != PackLoadMode.RESOURCEPACKS) {
            src.sendFailure(tr("rtm.packmgr.cmd.mods_mode", "Packs come from the mods folder; set ModelPack/packLoadMode=resourcepacks in config/rtm.cfg to manage them here."));
            return 0;
        }
        String id = StringArgumentType.getString(ctx, "pack");
        List<String> list = new ArrayList<>(PackSelection.enabled());
        if (enable) {
            if (!PackSelection.folderPacks().contains(id)) {
                src.sendFailure(tr("rtm.packmgr.cmd.unknown", "No pack %s in resourcepacks/rtm", id));
                return 0;
            }
            if (list.contains(id)) {
                src.sendFailure(tr("rtm.packmgr.cmd.already", "%s is already enabled", id));
                return 0;
            }
            list.add(0, id); // top = highest priority, like a pack moved into vanilla's selected list
        } else if (!list.remove(id)) {
            src.sendFailure(tr("rtm.packmgr.cmd.not_enabled", "%s is not enabled", id));
            return 0;
        }
        RtmPackManager.setEnabledPacks(list);
        PackSelection.save();
        src.sendSuccess(() -> tr(enable ? "rtm.packmgr.cmd.enabled" : "rtm.packmgr.cmd.disabled",
                enable ? "Enabled %s (top priority). Run /rtm packs reload to apply." : "Disabled %s. Run /rtm packs reload to apply.", id), true);
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx, boolean full) {
        CommandSourceStack src = ctx.getSource();
        if (RtmPackManager.isReloading()) {
            src.sendFailure(tr("rtm.packmgr.cmd.busy", "A pack reload is already running"));
            return 0;
        }
        MinecraftServer server = src.getServer();
        src.sendSuccess(() -> tr("rtm.packmgr.cmd.reloading", "Reloading RTM packs..."), true);
        // the integrated server of a LAN host reloads through the client (one shared model pack manager)
        (server.isDedicatedServer() ? RtmPackManager.reloadServer(server, null, full) : RtmPackManager.reload(null, full))
                .thenAccept(r -> server.execute(() -> {
                    if (r.success()) {
                        src.sendSuccess(() -> tr("rtm.packmgr.cmd.reloaded", "RTM packs reloaded in %s ms: %s pack files, %s model sets, %s skipped",
                                r.millis(), r.packFiles(), r.modelSets(), r.failedModels()), true);
                    } else {
                        src.sendFailure(tr("rtm.packmgr.cmd.failed", "RTM pack reload failed: %s", r.message()));
                    }
                }));
        return 1;
    }
}
