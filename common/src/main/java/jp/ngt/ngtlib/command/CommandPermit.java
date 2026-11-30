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

package jp.ngt.ngtlib.command;

import tw.com.c_trec.rtmr.ngtlib.command.LegacyCommand;

import com.anatawa12.fixRtm.ngtlib.command.CommandPermitKt;
import com.mojang.brigadier.CommandDispatcher;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.util.PermissionManager;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;

/**
 * 1.12 CommandPermit ("/permit", permission level 3): NGT permission categories (list / myname / add / remove), tab
 * completion from fixRTM (CommandPermit.kt). port: a Brigadier command via {@link LegacyCommand}.
 */
public class CommandPermit {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(LegacyCommand.build("permit", 3, CommandPermit::execute,
                (source, args) -> CommandPermitKt.getTabCompletions(source.getServer(), args)));
    }

    public static void execute(CommandSourceStack source, String[] args) {
        CommandSource sender = LegacyCommand.sender(source);
        if (args.length > 0) {
            if (args[0].equals("list")) {
                PermissionManager.INSTANCE.showPermissionList(sender);
                return;
            } else if (args[0].equals("myname")) {
                NGTLog.sendChatMessage(sender, "My name is " + LegacyCommand.getName(sender));
                return;
            } else if (args.length >= 3) {
                String playerName = args[1];
                String target = args[2];

                if (args[0].equals("add")) {
                    PermissionManager.INSTANCE.addPermission(sender, playerName, target);
                    return;
                } else if (args[0].equals("remove")) {
                    PermissionManager.INSTANCE.removePermission(sender, playerName, target);
                    return;
                }
            }
        }

        NGTLog.sendChatMessage(sender, "/permit add <player or -all> <category>");
        NGTLog.sendChatMessage(sender, "/permit remove <player or -all> <category>");
        NGTLog.sendChatMessage(sender, "/permit list");
        NGTLog.sendChatMessage(sender, "/permit myname");
    }
}
