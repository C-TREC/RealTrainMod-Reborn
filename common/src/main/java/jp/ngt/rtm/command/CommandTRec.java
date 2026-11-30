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


package jp.ngt.rtm.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.network.PacketNotice;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

/**
 * 1.12 CommandTRec ("/trec", permission level 0): toggles the client's train macro recording (MacroRecorder).
 * port: a Brigadier command; the 1.12 command ignored its arguments, so any arguments are accepted.
 */
public class CommandTRec {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("trec")
                .requires(source -> source.hasPermission(0))
                .executes(CommandTRec::execute)
                .then(Commands.argument("args", StringArgumentType.greedyString()).executes(CommandTRec::execute));
        dispatcher.register(node);
    }

    private static int execute(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) {
            // 1.12: PlayerNotFoundException printed and ignored
            RTMCore.LOGGER.warn("[command] trec: the sender is not a player");
            return 0;
        }
        RTMCore.NETWORK_WRAPPER.sendTo(new PacketNotice(PacketNotice.Side_CLIENT, "TRec"), player);
        return 1;
    }
}
