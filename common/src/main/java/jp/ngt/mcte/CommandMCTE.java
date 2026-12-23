/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.mcte;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import jp.ngt.mcte.editor.Editor;
import jp.ngt.mcte.editor.EditorManager;
import tw.com.c_trec.rtmr.ngtlib.command.LegacyCommand;
import jp.ngt.ngtlib.command.CommandNGT;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * 1.12 CommandMCTE ("/mcte", permission level 0): the 1.12 argument handling on a brigadier greedy string.
 * "clear" (removes every player's editor) and "tp" (digs out and paves the arrival point, past any protection) need
 * level 2 like /ngt ({@link CommandNGT#canUse}); "minesweeper" stays level 0.
 */
public class CommandMCTE {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("mcte")
                .requires(source -> source.hasPermission(0))
                .executes(ctx -> execute(ctx.getSource(), new String[0]))
                .then(Commands.argument("args", StringArgumentType.greedyString())
                        .suggests(LegacyCommand.suggestions("mcte", CommandMCTE::getTabCompletions))
                        .executes(ctx -> execute(ctx.getSource(), StringArgumentType.getString(ctx, "args").split(" ")))));
    }

    /**
     * tab completion (1.12 none): the sub commands ("clr_m" only where it works, not on a multiplayer server)
     * and the minesweeper difficulty 1-9.
     */
    public static List<String> getTabCompletions(CommandSourceStack source, String[] args) {
        if (args.length == 1) {
            if (!CommandNGT.canUse(source)) {
                return LegacyCommand.getListOfStringsMatchingLastWord(args, "minesweeper");
            }
            return NGTUtil.isSMP() ? LegacyCommand.getListOfStringsMatchingLastWord(args, "clear", "minesweeper", "tp")
                    : LegacyCommand.getListOfStringsMatchingLastWord(args, "clear", "minesweeper", "tp", "clr_m");
        } else if (args.length == 2 && args[0].equals("minesweeper")) {
            return LegacyCommand.getListOfStringsMatchingLastWord(args, "1", "2", "3", "4", "5", "6", "7", "8", "9");
        }
        return List.of();
    }

    private static int execute(CommandSourceStack source, String[] strings) {
        CommandSource sender = source.getEntity() != null ? source.getEntity() : source.getServer();
        if (strings.length >= 1) {
            if ((strings[0].equals("clear") || strings[0].equals("tp")) && !CommandNGT.canUse(source)) {
                source.sendFailure(Component.translatable("rtmr.mcte.permission", strings[0]));
                return 0;
            }
            if (strings[0].equals("clear")) {
                EditorManager.INSTANCE.removeAll();
                return 1;
            } else if (strings[0].equals("minesweeper")) {
                createMinesweeper(source, sender, strings);
                return 1;
            } else if (strings[0].equals("tp")) {
                teleport(source);
                return 1;
            } else if (strings[0].equals("clr_m")) {
                if (!NGTUtil.isSMP()) {
                    MCTE.proxy.clearMiniatureTextures(); // 1.12 RenderMiniature.INSTANCE.clear()
                }
                // 1.12: no return here, the help follows (kept)
            }
        }
        help(sender);
        return 1;
    }

    /** 1.12 teleport: getCommandSenderAsPlayer (PlayerNotFoundException printed), then MCTETeleporter */
    private static void teleport(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            new IllegalStateException("You must specify which player you wish to perform this action on.").printStackTrace();
            return;
        }
        jp.ngt.mcte.world.MCTETeleporter.teleport(player);
    }

    private static void help(CommandSource sender) {
        NGTLog.sendChatMessage(sender, "/mcte clear : Clear all editors");
        NGTLog.sendChatMessage(sender, "/mcte minesweeper [difficulty(1~9)]");
        NGTLog.sendChatMessage(sender, "/mcte tp");
    }

    private static void createMinesweeper(CommandSourceStack source, CommandSource sender, String[] strings) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            // 1.12 getCommandSenderAsPlayer threw PlayerNotFoundException (printed, then return)
            new IllegalStateException("You must specify which player you wish to perform this action on.").printStackTrace();
            return;
        }

        Editor editor = EditorManager.INSTANCE.getEditor(player);
        if (editor == null) {
            NGTLog.sendChatMessage(player, "Please Select Range");
            return;
        }

        int difficulty = 1;
        if (strings.length == 2) {
            try {
                difficulty = Integer.parseInt(strings[1]);
            } catch (NumberFormatException e) {
            }

            if (difficulty <= 0) {
                NGTLog.sendChatMessage(player, "Illegal number");
                difficulty = 1;
            }
        } else {
            // 1.12 switch without break (kept): every difficulty ends at 6
            switch (player.level().getDifficulty()) {
                case PEACEFUL:
                    difficulty = 9;
                case EASY:
                    difficulty = 8;
                case NORMAL:
                    difficulty = 7;
                case HARD:
                    difficulty = 6;
            }
        }

        editor.editBlocks(Editor.EditType_Minesweeper, difficulty);
    }
}
