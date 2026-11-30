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
import jp.ngt.ngtlib.command.CommandNGT;
import jp.ngt.ngtlib.command.CommandPermit;
import jp.ngt.ngtlib.command.CommandProtection;
import jp.ngt.ngtlib.command.CommandUsage;
import net.minecraft.commands.CommandSourceStack;

/**
 * port: FMLServerStartingEvent#registerServerCommand -> Fabric CommandRegistrationCallback (RTMCore).
 */
public final class RTMCommand {
    public static void init(CommandDispatcher<CommandSourceStack> dispatcher) {
        CommandNPC.register(dispatcher);
        CommandRTM.register(dispatcher);
        CommandMCtrl.register(dispatcher);
        CommandTRec.register(dispatcher);
    }

    /** port: 1.12 NGTCore#serverStarting (NGTLib's commands) */
    public static void initNGT(CommandDispatcher<CommandSourceStack> dispatcher) {
        CommandNGT.register(dispatcher);
        CommandProtection.register(dispatcher);
        CommandPermit.register(dispatcher);
        CommandUsage.register(dispatcher);
    }
}
