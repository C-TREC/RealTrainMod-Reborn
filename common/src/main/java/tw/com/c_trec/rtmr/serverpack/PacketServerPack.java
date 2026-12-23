package tw.com.c_trec.rtmr.serverpack;

import io.netty.buffer.ByteBuf;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

import java.nio.ByteBuffer;

/**
 * Server packs: the one packet of the protocol, both directions. {@link #kind} is {@link #OFFER} or
 * {@link #MESSAGE}, one {@link SpMessage}. Replaces 1.12's PacketModelPack at the same discriminator.
 */
public class PacketServerPack implements IMessage {
    /**
     * the version of the protocol; a client and a server of different versions do nothing with each other's packets
     * (the client tells the player)
     */
    public static final int PROTOCOL = 4;

    /** S->C: this server has server packs ({@link #PROTOCOL} as an int) */
    public static final byte OFFER = 1;
    /** both: one {@link SpMessage} */
    public static final byte MESSAGE = 2;

    /** largest packet accepted (Minecraft's own limit for a payload from the server is 1 MiB) */
    static final int MAX_BYTES = 1024 * 1024;

    public byte kind;
    public byte[] data;

    public PacketServerPack() {
    }

    public PacketServerPack(byte kind, byte[] data) {
        this.kind = kind;
        this.data = data;
    }

    static PacketServerPack offer() {
        return new PacketServerPack(OFFER, ByteBuffer.allocate(4).putInt(PROTOCOL).array());
    }

    static PacketServerPack message(byte[] message) {
        return new PacketServerPack(MESSAGE, message);
    }

    /** the protocol of an offer, -1 when it carries none */
    int offeredProtocol() {
        return this.kind == OFFER && this.data.length >= 4 ? ByteBuffer.wrap(this.data).getInt() : -1;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeByte(this.kind);
        buffer.writeInt(this.data.length);
        buffer.writeBytes(this.data);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.kind = buffer.readByte();
        int n = buffer.readInt();
        if (n < 0 || n > MAX_BYTES || n > buffer.readableBytes()) {
            throw new IllegalArgumentException("server pack packet of " + n + " bytes");
        }
        this.data = new byte[n];
        buffer.readBytes(this.data);
    }

    /** handled on the client (network thread) */
    public static class ClientHandler implements IMessageHandler<PacketServerPack, IMessage> {
        @Override
        public IMessage onMessage(PacketServerPack message, MessageContext ctx) {
            ClientServerPacks.onPacket(message);
            return null;
        }
    }

    /** handled on the server (network thread) */
    public static class ServerHandler implements IMessageHandler<PacketServerPack, IMessage> {
        @Override
        public IMessage onMessage(PacketServerPack message, MessageContext ctx) {
            ServerPackService.onPacket(ctx.getServerHandler().player, message);
            return null;
        }
    }
}
