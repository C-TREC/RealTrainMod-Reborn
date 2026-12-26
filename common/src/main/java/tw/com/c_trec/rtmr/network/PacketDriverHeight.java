package tw.com.c_trec.rtmr.network;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import org.jetbrains.annotations.Nullable;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import tw.com.c_trec.rtmr.train.DriverHeight;
import tw.com.c_trec.rtmr.train.DriverHeightClient;

/** Server to the client of the player who ran {@code /rtm driverheight}: which height to use, or only to show the current one */
public class PacketDriverHeight implements IMessage, IMessageHandler<PacketDriverHeight, IMessage> {
    /** null = show */
    @Nullable
    private DriverHeight height;

    public PacketDriverHeight() {
    }

    public PacketDriverHeight(@Nullable DriverHeight height) {
        this.height = height;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, this.height == null ? "" : this.height.configValue);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        String value = ByteBufUtils.readUTF8String(buf);
        this.height = value.isEmpty() ? null : DriverHeight.fromConfig(value);
    }

    @Override
    public IMessage onMessage(PacketDriverHeight message, MessageContext ctx) {
        ThreadUtil.runOnMainThread(ctx.side, () -> DriverHeightClient.onCommand(message.height));
        return null;
    }
}
