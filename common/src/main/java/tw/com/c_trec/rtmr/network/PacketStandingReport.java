package tw.com.c_trec.rtmr.network;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import tw.com.c_trec.rtmr.train.standing.StandingServer;

/**
 * Client -> server (standing floor): the player stands on car {@link #carId} at a position in the car's model space,
 * or (carId -1) on no car. The server checks it ({@link StandingServer#onReport}).
 */
public class PacketStandingReport implements IMessage, IMessageHandler<PacketStandingReport, IMessage> {
    public int carId = -1;
    public float x, y, z;

    public PacketStandingReport() {
    }

    public PacketStandingReport(int carId, float x, float y, float z) {
        this.carId = carId;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.carId);
        if (this.carId >= 0) {
            buf.writeFloat(this.x);
            buf.writeFloat(this.y);
            buf.writeFloat(this.z);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.carId = buf.readInt();
        if (this.carId >= 0) {
            this.x = buf.readFloat();
            this.y = buf.readFloat();
            this.z = buf.readFloat();
        }
    }

    @Override
    public IMessage onMessage(PacketStandingReport message, MessageContext ctx) {
        net.minecraft.server.level.ServerPlayer player = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> StandingServer.onReport(player, message));
        return null;
    }
}
