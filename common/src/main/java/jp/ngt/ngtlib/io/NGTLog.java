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

package jp.ngt.ngtlib.io;

import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

public final class NGTLog {
    public static final Logger logger = LogManager.getLogger("NGT");

    public static void debug(String par1) {
        debug(par1, new Object[0]);
    }

    public static void debug(String par1, Object... par2) {
        _log_(par1, par2, Level.INFO);
    }

    public static void trace(String par1, Object... par2) {
        _log_(par1, par2, Level.TRACE);
    }

    public static void _log_(String par1, Object[] par2, Level par3) {
        try {
            String message = par1;
            if (par2 != null && par2.length > 0) {
                message = String.format(par1, par2);
            }
            logger.log(par3, message);
        } catch (Exception e) {
        }
    }

    public static void sendChatMessage(CommandSource player, String message, Object... objects) {
        player.sendSystemMessage(Component.translatable(message, objects));
    }

    public static void sendChatMessageToAll(String message, Object... objects) {
        if (NGTUtil.getServer() == null) {
            debug("[NGTLog] Can't send message. This is client.");
        } else {
            NGTUtil.getServer().getPlayerList().broadcastSystemMessage(Component.translatable(message, objects), false);
        }
    }

    @Environment(EnvType.CLIENT)
    public static void showChatMessage(Component component) {
        Minecraft.getInstance().gui.getChat().addMessage(component); // port: NGTUtilClient.getMinecraft() == Minecraft.getInstance()
    }

    @Environment(EnvType.CLIENT)
    public static void showChatMessage(String message, Object... objects) {
        showChatMessage(Component.literal(String.format(message, objects)));
    }

    private static final List<Long> startTimes = new ArrayList();

    public static void startTimer() {
        startTimes.add(System.currentTimeMillis());
    }

    public static void resetTimer(String msg) {
        stopTimer(msg);
        startTimer();
    }

    public static void stopTimer(String msg) {
        if (startTimes.isEmpty()) {
            NGTLog.debug("Timer is not started");
        } else {
            long start = startTimes.remove(startTimes.size() - 1);
            long time = System.currentTimeMillis() - start;
            NGTLog.debug(msg + ":" + time + "ms");
        }
    }
}
