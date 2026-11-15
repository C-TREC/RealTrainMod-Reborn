/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.network;

import jp.ngt.ngtlib.event.TickProcessEntry;
import jp.ngt.ngtlib.event.TickProcessQueue;
import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.world.level.Level;
import jp.ngt.rtm.compat.net.IMessage;
import jp.ngt.rtm.compat.net.IMessageHandler;
import jp.ngt.rtm.compat.net.MessageContext;
import net.fabricmc.api.EnvType;

public class PacketNBTHandlerClient implements IMessageHandler<PacketNBT, IMessage> {
    @Override
    public IMessage onMessage(final PacketNBT message, MessageContext ctx) {
        if (message.nbtData == null) {
            return null;
        }

        final Level world = NGTUtil.getClientWorld();

        if (message.nbtData.getBoolean("ToClient")) {
            TickProcessQueue.getInstance(EnvType.CLIENT).add(new TickProcessEntry() {
                @Override
                public boolean process(Level par1) {
                    return message.onGetPacket(world);
                }
            }, 50, 5);
        }
        return null;
    }
}