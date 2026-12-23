package tw.com.c_trec.rtmr.serverpack;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import jp.ngt.rtm.RTMConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Server packs (level 3, dedicated server): {@code /rtm serverpack reload} scans {@code rtm_server_packs/} again,
 * reloads the server's packs and offers the new ones to the players online ({@link ServerPackService#reload});
 * {@code /rtm serverpack disable <pack>} / {@code enable <pack>} turn a pack of the folder off / on (config
 * ServerPacks/disabledPacks, kept over a restart) and reload: a pack turned off is neither loaded nor sent, its file is
 * closed and can be replaced.
 */
public final class ServerPackCommands {
    private ServerPackCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        SuggestionProvider<CommandSourceStack> on = (ctx, b) -> SharedSuggestionProvider.suggest(folderPacks(), b);
        SuggestionProvider<CommandSourceStack> off = (ctx, b) -> SharedSuggestionProvider.suggest(ServerPackService.disabledPacks, b);
        dispatcher.register(Commands.literal("rtm")
                .then(Commands.literal("serverpack")
                        .requires(source -> source.hasPermission(3))
                        .then(Commands.literal("reload").executes(ctx -> reload(ctx.getSource())))
                        .then(Commands.literal("disable")
                                .then(Commands.argument("pack", StringArgumentType.greedyString()).suggests(on)
                                        .executes(ctx -> setDisabled(ctx, true))))
                        .then(Commands.literal("enable")
                                .then(Commands.argument("pack", StringArgumentType.greedyString()).suggests(off)
                                        .executes(ctx -> setDisabled(ctx, false))))));
    }

    /** the packs of rtm_server_packs/ that are on */
    private static List<String> folderPacks() {
        List<String> out = new ArrayList<>();
        File[] items = ServerPackRepository.folder().toFile().listFiles();
        if (items == null) return out;
        for (File f : items) {
            if (PackFiles.isPack(f) && !ServerPackService.isDisabled(f.getName())) out.add(f.getName());
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** the name of the pack {@code typed} names in rtm_server_packs/ (".zip" / ".jar" optional), or null */
    public static String packIn(String typed) {
        if (typed.isEmpty() || typed.contains("/") || typed.contains("\\") || typed.equals("..") || typed.equals(".")) return null;
        File dir = ServerPackRepository.folder().toFile();
        for (String n : new String[]{typed, typed + ".zip", typed + ".jar"}) {
            if (PackFiles.isPack(new File(dir, n))) return n;
        }
        return null;
    }

    private static int setDisabled(CommandContext<CommandSourceStack> ctx, boolean disable) {
        CommandSourceStack src = ctx.getSource();
        if (!src.getServer().isDedicatedServer()) {
            src.sendFailure(Component.translatable("rtmr.serverpack.reload.dedicated"));
            return 0;
        }
        String typed = StringArgumentType.getString(ctx, "pack").trim();
        List<String> list = new ArrayList<>(ServerPackService.disabledPacks);
        String name;
        if (disable) {
            name = packIn(typed);
            if (name == null) {
                src.sendFailure(Component.translatable("rtmr.serverpack.disable.unknown", typed));
                return 0;
            }
            if (ServerPackService.isDisabled(name)) {
                src.sendFailure(Component.translatable("rtmr.serverpack.disable.already", name));
                return 0;
            }
            if (name.contains(",")) {
                // the config list is comma separated
                src.sendFailure(Component.translatable("rtmr.serverpack.disable.comma", name));
                return 0;
            }
            list.add(name);
        } else {
            name = typed;
            // the entry as listed, or the pack it names (".zip" written or not on either side)
            if (!list.removeIf(e -> ServerPackService.listed(List.of(e), typed) || ServerPackService.listed(List.of(typed), e))) {
                src.sendFailure(Component.translatable("rtmr.serverpack.enable.not_disabled", typed));
                return 0;
            }
        }
        RTMConfig.cfg.get("ServerPacks", RTMConfig.SERVER_PACKS_DISABLED_KEY, "").set(String.join(",", list));
        RTMConfig.syncConfig(); // saves rtm.cfg and sets ServerPackService.disabledPacks
        src.sendSuccess(() -> Component.translatable(disable ? "rtmr.serverpack.disable.done" : "rtmr.serverpack.enable.done", name), true);
        return reload(src);
    }

    private static int reload(CommandSourceStack src) {
        MinecraftServer server = src.getServer();
        if (!server.isDedicatedServer()) {
            src.sendFailure(Component.translatable("rtmr.serverpack.reload.dedicated"));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("rtmr.serverpack.reload.start"), true);
        ServerPackService.reload(server, ServerPackRepository.folder(),
                () -> tw.com.c_trec.rtmr.compat.pack.RtmPackManager.reloadServer(server, null, false)).thenAccept(r -> server.execute(() -> {
            if (r.error() != null) {
                src.sendFailure(Component.translatable("rtmr.serverpack.reload.failed", r.error()));
            } else if (!r.changed()) {
                src.sendSuccess(() -> Component.translatable("rtmr.serverpack.reload.unchanged", r.packs()), true);
            } else {
                ServerPackRepository.Diff d = r.diff();
                src.sendSuccess(() -> Component.translatable("rtmr.serverpack.reload.done", r.packs(), d.packsAdded().size(), d.packsRemoved().size(),
                        d.filesChanged(), d.filesRemoved(), String.format(Locale.ROOT, "%.1f", d.bytesToSend() / (1024.0 * 1024.0)), r.offered()), true);
                if (!d.packsAdded().isEmpty()) {
                    src.sendSuccess(() -> Component.literal("  + " + String.join(", ", d.packsAdded())).withStyle(ChatFormatting.GREEN), false);
                }
                if (!d.packsRemoved().isEmpty()) {
                    src.sendSuccess(() -> Component.literal("  - " + String.join(", ", d.packsRemoved())).withStyle(ChatFormatting.RED), false);
                }
                if (r.termsChanged()) {
                    src.sendSuccess(() -> Component.translatable("rtmr.serverpack.reload.terms"), false);
                }
            }
        }));
        return 1;
    }
}
