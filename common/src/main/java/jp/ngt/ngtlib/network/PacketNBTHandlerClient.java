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

package jp.ngt.ngtlib.network;

import com.anatawa12.fixRtm.ThreadUtil;
import jp.ngt.ngtlib.event.TickProcessQueue;
import jp.ngt.ngtlib.util.NGTUtil;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import net.fabricmc.api.EnvType;

public class PacketNBTHandlerClient implements IMessageHandler<PacketNBT, IMessage> {
    @Override
    public IMessage onMessage(final PacketNBT message, MessageContext ctx) {
        if (message.nbtData == null || !message.nbtData.getBoolean("ToClient")) {
            return null;
        }

        // in one queue with the formations and DataMap values: applied after them, the data would bring back the
        // formation and the states a car had before
        ThreadUtil.runOnClientThread(() -> {
            if (!message.onGetPacket(NGTUtil.getClientWorld())) {
                TickProcessQueue.getInstance(EnvType.CLIENT).add(message::onGetPacket, 50, 5);
            }
        });
        return null;
    }
}