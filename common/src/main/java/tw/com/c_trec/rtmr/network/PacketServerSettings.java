package tw.com.c_trec.rtmr.network;

import io.netty.buffer.ByteBuf;
import jp.ngt.rtm.RTMConfig;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

/**
 * port addition (server -> client, sent when a player joins): the server's settings a client must use instead of its
 * own config, so what the client shows matches what the server does.
 * <ul>
 * <li>Rail/disableAutoSplitByDefault (user decision 2026-11-28): the default of "Disable Auto Split" on rail items
 *     whose player never chose it; the server lays the rail, the client's model screen shows the check box.</li>
 * </ul>
 * The client forgets them when it leaves the server ({@link RTMConfig#clearServerSettings}).
 */
public class PacketServerSettings implements IMessage, IMessageHandler<PacketServerSettings, IMessage> {
    private boolean disableAutoSplitByDefault;

    public PacketServerSettings() {
    }

    public static PacketServerSettings fromConfig() {
        PacketServerSettings p = new PacketServerSettings();
        p.disableAutoSplitByDefault = RTMConfig.disableAutoSplitByDefault;
        return p;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(this.disableAutoSplitByDefault);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.disableAutoSplitByDefault = buf.readBoolean();
    }

    @Override
    public IMessage onMessage(PacketServerSettings message, MessageContext ctx) {
        RTMConfig.serverDisableAutoSplit = message.disableAutoSplitByDefault;
        return null;
    }
}
