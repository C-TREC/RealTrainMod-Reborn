package tw.com.c_trec.rtmr.compat.net;

/**
 * Forge 1.12 {@code simpleimpl.IMessageHandler}. Called on the network thread, exactly like Forge did;
 * a non-null reply is sent back to the sender.
 */
public interface IMessageHandler<REQ extends IMessage, REPLY extends IMessage> {
    REPLY onMessage(REQ message, MessageContext ctx);
}
