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

package jp.apple.appleextended.arse.network;

import io.netty.buffer.ByteBuf;
import jp.ngt.rtm.compat.net.IMessage;
import jp.ngt.rtm.compat.net.IMessageHandler;
import jp.ngt.rtm.compat.net.MessageContext;
import net.fabricmc.api.EnvType;
import net.minecraft.world.entity.Entity;

/**
 * Server -> client: play {@code soundName} on a train ("none" / empty = stop its sounds).
 * Strings are encoded with the platform default charset, as in 1.12 ({@code String#getBytes()}).
 */
public class PacketArsePlaySound implements IMessage {
    private int entityId;
    private String soundName;
    private boolean loop;

    public PacketArsePlaySound() {
    }

    public PacketArsePlaySound(Entity entity, String soundName, boolean loop) {
        this.entityId = entity.getId();
        this.soundName = soundName;
        this.loop = loop;
    }

    public int getEntityId() {
        return this.entityId;
    }

    public String getSoundName() {
        return this.soundName;
    }

    public boolean isLoop() {
        return this.loop;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.entityId);
        byte[] bytes = this.soundName.getBytes();
        buffer.writeInt(bytes.length);
        buffer.writeBytes(bytes);
        buffer.writeBoolean(this.loop);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.entityId = buffer.readInt();
        int length = buffer.readInt();
        byte[] bytes = new byte[length];
        buffer.readBytes(bytes);
        this.soundName = new String(bytes);
        this.loop = buffer.readBoolean();
    }

    public static class Handler implements IMessageHandler<PacketArsePlaySound, IMessage> {
        @Override
        public IMessage onMessage(final PacketArsePlaySound message, MessageContext ctx) {
            if (ctx.side == EnvType.CLIENT) {
                // port: client-only code in its own class (dedicated servers never load it)
                ArsePacketClient.handlePlaySound(message);
            }
            return null;
        }
    }
}
