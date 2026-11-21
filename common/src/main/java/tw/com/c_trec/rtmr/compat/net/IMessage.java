package tw.com.c_trec.rtmr.compat.net;

import io.netty.buffer.ByteBuf;

/** Forge 1.12 {@code simpleimpl.IMessage}. Implementations need a public no-arg constructor. */
public interface IMessage {
    void fromBytes(ByteBuf buf);

    void toBytes(ByteBuf buf);
}
