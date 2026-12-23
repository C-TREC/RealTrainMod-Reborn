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
import tw.com.c_trec.rtmr.serverpack.ServerPackCommands;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /rtm packs} (level 2): without arguments the load summary;
 * {@code list}, {@code enable <pack>|all}, {@code disable <pack>|all} (resourcepacks mode; saved to rtm_modelpacks.json,
 * applied by {@code reload}), {@code reload}. Pack ids are tab-completed.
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
                                // Minecraft's resource reload runs whatever changed
                                .then(Commands.literal("full").executes(ctx -> reload(ctx, true))))
                        // "all" enables / disables every pack of resourcepacks/rtm at once
                        .then(Commands.literal("enable")
                                .then(Commands.literal("all").executes(ctx -> setAll(ctx, true)))
                                .then(Commands.argument("pack", StringArgumentType.greedyString()).suggests(disabled)
                                        .executes(ctx -> setEnabled(ctx, true))))
                        .then(Commands.literal("disable")
                                .then(Commands.literal("all").executes(ctx -> setAll(ctx, false)))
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
        String id = StringArgumentType.getString(ctx, "pack");
        String serverPack = serverPackNamed(src, id);
        if (serverPack != null) {
            String action = enable ? "enable" : "disable";
            src.sendFailure(tr("rtm.packmgr.cmd.server_pack", "%s is a server pack in rtm_server_packs/; use /rtm serverpack %s %s",
                    serverPack, action, serverPack));
            return 0;
        }
        if (PackLoadMode.current() != PackLoadMode.RESOURCEPACKS) {
            src.sendFailure(tr("rtm.packmgr.cmd.mods_mode", "Packs come from the mods folder; set ModelPack/packLoadMode=resourcepacks in config/rtm.cfg to manage them here."));
            return 0;
        }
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

    /**
     * The pack of rtm_server_packs/ that {@code id} names when resourcepacks/rtm has no such file, or null. Those packs
     * are loaded and sent by /rtm serverpack; changing this command's selection for them would only edit a list entry.
     */
    private static String serverPackNamed(CommandSourceStack src, String id) {
        if (!src.getServer().isDedicatedServer() || PackSelection.folderPacks().contains(id)) return null;
        return ServerPackCommands.packIn(id.trim());
    }

    /**
     * {@code enable all}: every pack of the folder; the enabled ones keep their order, the others follow below them
     * (lower priority) in the folder's order. {@code disable all}: none.
     */
    private static int setAll(CommandContext<CommandSourceStack> ctx, boolean enable) {
        CommandSourceStack src = ctx.getSource();
        if (PackLoadMode.current() != PackLoadMode.RESOURCEPACKS) {
            src.sendFailure(tr("rtm.packmgr.cmd.mods_mode", "Packs come from the mods folder; set ModelPack/packLoadMode=resourcepacks in config/rtm.cfg to manage them here."));
            return 0;
        }
        List<String> list = new ArrayList<>(PackSelection.enabled());
        int changed;
        if (enable) {
            changed = 0;
            for (String id : PackSelection.folderPacks()) {
                if (!list.contains(id)) {
                    list.add(id);
                    changed++;
                }
            }
            if (changed == 0) {
                src.sendFailure(tr("rtm.packmgr.cmd.all_already", "Every pack is already enabled"));
                return 0;
            }
        } else {
            changed = list.size();
            if (changed == 0) {
                src.sendFailure(tr("rtm.packmgr.cmd.none_enabled", "No pack is enabled"));
                return 0;
            }
            list.clear();
        }
        RtmPackManager.setEnabledPacks(list);
        PackSelection.save();
        int n = changed;
        src.sendSuccess(() -> tr(enable ? "rtm.packmgr.cmd.enabled_all" : "rtm.packmgr.cmd.disabled_all",
                enable ? "Enabled %s more packs (below the ones already enabled). Run /rtm packs reload to apply." : "Disabled all %s packs. Run /rtm packs reload to apply.", n), true);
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
