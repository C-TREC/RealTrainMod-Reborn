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
import com.mojang.brigadier.context.CommandContext;
import jp.ngt.rtm.RTMCore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/**
 * 1.12 CommandNPC ("/npc", CommandBase default permission level 4): does nothing ("npc &lt;target&gt; &lt;order&gt;" was
 * never implemented). port: a Brigadier command accepting any arguments.
 */
public class CommandNPC {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("npc")
                .requires(source -> source.hasPermission(4))
                .executes(CommandNPC::execute)
                .then(Commands.argument("args", StringArgumentType.greedyString()).executes(CommandNPC::execute)));
    }

    private static int execute(CommandContext<CommandSourceStack> ctx) {
        if (ctx.getSource().getPlayer() == null) {
            // 1.12: PlayerNotFoundException printed and ignored
            RTMCore.LOGGER.warn("[command] npc: the sender is not a player");
            return 0;
        }
        //npc <target> <order>
        return 1;
    }
}
