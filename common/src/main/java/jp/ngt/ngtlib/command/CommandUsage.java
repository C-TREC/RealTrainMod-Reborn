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
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.Usage;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * 1.12 CommandUsage ("/usage", permission level 0, no tab completion): the usage of the held item / ridden vehicle.
 * port: a Brigadier command via {@link LegacyCommand}.
 */
public class CommandUsage {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(LegacyCommand.build("usage", 0, CommandUsage::execute, null));
    }

    public static void execute(CommandSourceStack source, String[] args) {
        ServerPlayer player = LegacyCommand.getCommandSenderAsPlayer(source);
        if (player == null) {
            // 1.12: PlayerNotFoundException printed and ignored
            NGTLog.logger.warn("[command] usage: the sender is not a player");
            return;
        }
        Usage.INSTANCE.requestUsage(player);
    }

    /** 1.12: the translated text (red) as the key of a TextComponentTranslation, shown in the chat */
    @Environment(EnvType.CLIENT)
    public static void showUsage() {
        Component component = Component.translatable(ChatFormatting.RED + NGTUtil.translate("message.usage"));
        NGTLog.showChatMessage(component);
    }
}
