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

package jp.ngt.rtm.network;

import jp.ngt.ngtlib.io.NGTLog;
import io.netty.buffer.ByteBuf;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

/**
 * 1.12: client -> server "set slot n of the container I have open to this item" (player name, item, slot), sent by
 * GuiSalesperson for every slot a trade changed, so any client could put any item in a slot.
 * the server does the trades itself ({@link tw.com.c_trec.rtmr.network.PacketNpcTrade}); this packet is ignored and
 * stays registered only so the ids of the packets after it do not move.
 */
public class PacketSyncItem implements IMessage, IMessageHandler<PacketSyncItem, IMessage> {
    private static boolean loggedRejection;

    public PacketSyncItem() {
    }

    @Override
    public void toBytes(ByteBuf buffer) {
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        buffer.skipBytes(buffer.readableBytes());
    }

    @Override
    public IMessage onMessage(PacketSyncItem message, MessageContext ctx) {
        if (!loggedRejection) {
            loggedRejection = true;
            NGTLog.debug("[RTM] Ignored PacketSyncItem from %s (NPC trades are done by the server)",
                    ctx.getServerHandler().player.getName().getString());
        }
        return null;
    }
}
