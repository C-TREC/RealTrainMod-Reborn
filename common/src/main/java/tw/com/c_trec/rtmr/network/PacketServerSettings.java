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
 * <li>Script/kaizPatchXPersonaPacks (user decision 2026-11-30): the packs whose scripts get the KaizPatchX persona;
 *     scripts run on both sides, so a client on a server sets its scripts up with the server's list (PackPersona) and
 *     says so when it differs from its own (applies at its next pack load).</li>
 * </ul>
 * The client forgets them when it leaves the server ({@link RTMConfig#clearServerSettings}).
 */
public class PacketServerSettings implements IMessage, IMessageHandler<PacketServerSettings, IMessage> {
    private boolean disableAutoSplitByDefault;
    private String kaizPatchXPersonaPacks;

    public PacketServerSettings() {
    }

    public static PacketServerSettings fromConfig() {
        PacketServerSettings p = new PacketServerSettings();
        p.disableAutoSplitByDefault = RTMConfig.disableAutoSplitByDefault;
        p.kaizPatchXPersonaPacks = tw.com.c_trec.rtmr.compat.script.PackPersona.packs();
        return p;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(this.disableAutoSplitByDefault);
        tw.com.c_trec.rtmr.compat.net.ByteBufUtils.writeUTF8String(buf, this.kaizPatchXPersonaPacks == null ? "" : this.kaizPatchXPersonaPacks);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.disableAutoSplitByDefault = buf.readBoolean();
        // a server without the field (older RTMR): no list, the client keeps its own
        this.kaizPatchXPersonaPacks = buf.isReadable() ? tw.com.c_trec.rtmr.compat.net.ByteBufUtils.readUTF8String(buf) : null;
    }

    @Override
    public IMessage onMessage(PacketServerSettings message, MessageContext ctx) {
        RTMConfig.serverDisableAutoSplit = message.disableAutoSplitByDefault;
        if (message.kaizPatchXPersonaPacks != null && ctx.side == net.fabricmc.api.EnvType.CLIENT) {
            com.anatawa12.fixRtm.ThreadUtil.runOnMainThread(ctx.side, () -> tw.com.c_trec.rtmr.compat.script.gui.KaizPatchXClient.onServerList(message.kaizPatchXPersonaPacks));
        }
        return null;
    }
}
