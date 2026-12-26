package tw.com.c_trec.rtmr.network;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import net.minecraft.server.level.ServerPlayer;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import tw.com.c_trec.rtmr.train.DriverHeight;
import tw.com.c_trec.rtmr.train.DriverHeights;

/**
 * Client to server: the driver height of the player who sends it. Every player may send it, as it changes nothing but
 * how the others see that player ({@link DriverHeights})
 */
public class PacketDriverHeightChoice implements IMessage, IMessageHandler<PacketDriverHeightChoice, IMessage> {
    private DriverHeight height = DriverHeight.DEFAULT;

    public PacketDriverHeightChoice() {
    }

    public PacketDriverHeightChoice(DriverHeight height) {
        this.height = height;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, this.height.configValue);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.height = DriverHeight.fromConfig(ByteBufUtils.readUTF8String(buf));
    }

    @Override
    public IMessage onMessage(PacketDriverHeightChoice message, MessageContext ctx) {
        ServerPlayer player = ctx.getServerHandler().player;
        ThreadUtil.runOnMainThread(ctx.side, () -> {
            // a choice still waiting when its player left would stay for good
            if (!player.hasDisconnected()) DriverHeights.choose(player.getUUID(), message.height);
        });
        return null;
    }
}
