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

import com.mojang.brigadier.CommandDispatcher;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.item.ItemProtectionKey;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * 1.12 CommandProtection ("/protect &lt;code&gt;", permission level 3, no tab completion): drops a protection key for
 * the code at the player. port: a Brigadier command via {@link LegacyCommand}.
 */
public class CommandProtection {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(LegacyCommand.build("protect", 3, CommandProtection::execute, null));
    }

    public static void execute(CommandSourceStack source, String[] args) {
        ServerPlayer player = LegacyCommand.getCommandSenderAsPlayer(source);
        if (player == null) {
            // 1.12: PlayerNotFoundException printed and ignored
            NGTLog.logger.warn("[command] protect: the sender is not a player");
            return;
        }

        if (args.length > 0) {
            ItemStack stack = ItemProtectionKey.getKey(args[0]);
            player.spawnAtLocation(stack, 0.5F); // 1.12 Entity#entityDropItem
            NGTLog.sendChatMessage(player, "Give Key [%s]", args[0]);
            return;
        }

        NGTLog.sendChatMessage(player, "Invalid command");
    }
}
