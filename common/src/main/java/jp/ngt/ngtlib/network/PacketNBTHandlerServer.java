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
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketNBTHandlerServer implements IMessageHandler<PacketNBT, IMessage> {
    @Override
    public IMessage onMessage(PacketNBT message, MessageContext ctx) {
        if (!message.nbtData.getBoolean("ToClient")) {
            net.minecraft.server.level.ServerPlayer sender = ctx.getServerHandler().player; // port (security, user decision 2026-11-14)
            ThreadUtil.runOnServerThread(() -> message.onServerPacket(sender));
        }
        return null;
    }
}