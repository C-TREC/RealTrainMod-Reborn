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

import tw.com.c_trec.rtmr.ngtlib.command.CommandNGTClient;
import tw.com.c_trec.rtmr.ngtlib.command.LegacyCommand;

import com.mojang.brigadier.CommandDispatcher;
import jp.ngt.ngtlib.NGTCore;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.network.PacketNotice;
import jp.ngt.ngtlib.util.NGTCertificate;
import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/**
 * 1.12 CommandNGT ("/ngt", permission level 0, 1.12 no tab completion; port: "clearMedia" where it works): "/ngt clearMedia" (not on a multiplayer server)
 * clears the client media (debug), "/ngt &lt;key&gt;" registers an NGT certificate key.
 * port: a Brigadier command via {@link LegacyCommand}.
 * port (security, user decision 2026-11-12): "/ngt &lt;key&gt;" makes the server open an HTTP connection (Dropbox,
 * NGTCore.CERTIFICATION_URL) on the server thread, so the command needs permission level 2 (OP) like the other admin
 * commands. The owner of a singleplayer world keeps using it without cheats (1.12 level 0 there; "/ngt clearMedia"
 * only works in singleplayer anyway).
 */
public class CommandNGT {
    public static final int PERMISSION_LEVEL = 2;

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(LegacyCommand.build("ngt", 0, CommandNGT::execute,
                (source, args) -> args.length == 1 && !NGTUtil.isSMP() ? LegacyCommand.getListOfStringsMatchingLastWord(args, "clearMedia") : java.util.List.of()).requires(CommandNGT::canUse));
    }

    public static boolean canUse(CommandSourceStack source) {
        if (source.hasPermission(PERMISSION_LEVEL)) {
            return true;
        }
        ServerPlayer player = source.getPlayer();
        return player != null && !NGTUtil.isSMP() && source.getServer().isSingleplayerOwner(player.getGameProfile());
    }

    public static void execute(CommandSourceStack source, String[] args) {
        if (args.length > 0) {
            if (args[0].equals("clearMedia") && !NGTUtil.isSMP()) {
                // port: 1.12 called the client-only MediaBase.clear() on the integrated server thread (texture deletion
                //  without a GL context there); here it runs on the client thread. isSMP() is false only with the client present.
                CommandNGTClient.clearMedia();
                return;
            }
        }

        ServerPlayer player = LegacyCommand.getCommandSenderAsPlayer(source);
        if (player == null) {
            // 1.12: PlayerNotFoundException printed and ignored
            NGTLog.logger.warn("[command] ngt: the sender is not a player");
            return;
        }

        if (args.length == 1) {
            // port: the certification fetch runs off the server thread, once per game run (NGTCertificate)
            NGTCertificate.registerKeyAsync(player, args[0], source.getServer(),
                    () -> NGTCore.NETWORK_WRAPPER.sendTo(new PacketNotice(PacketNotice.Side_CLIENT, "regKey"), player));
        } else {
            NGTLog.sendChatMessage(player, "commands.ngt.invalid_command");
        }
    }
}
