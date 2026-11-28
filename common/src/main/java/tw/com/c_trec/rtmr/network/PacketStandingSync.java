package tw.com.c_trec.rtmr.network;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

/**
 * Server -> clients (standing floor): the entities standing on one car and where (model space of the car), and the
 * ones that left it. Sent to the players near the car when something changed (and once a second as a refresh); while
 * an entity stands, the vanilla position updates for it are not sent (ServerEntity treats it like a passenger), the
 * clients place it on their own car.
 */
public class PacketStandingSync implements IMessage, IMessageHandler<PacketStandingSync, IMessage> {
    /** client side handler, set by the client init (StandingClient) */
    public static volatile java.util.function.Consumer<PacketStandingSync> clientHandler = p -> {
    };

    public int carId;
    public int[] ids = new int[0];
    public float[] pos = new float[0];
    public int[] left = new int[0];

    public PacketStandingSync() {
    }

    public PacketStandingSync(int carId, int[] ids, float[] pos, int[] left) {
        this.carId = carId;
        this.ids = ids;
        this.pos = pos;
        this.left = left;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.carId);
        buf.writeShort(this.ids.length);
        for (int i = 0; i < this.ids.length; ++i) {
            buf.writeInt(this.ids[i]);
            buf.writeFloat(this.pos[i * 3]);
            buf.writeFloat(this.pos[i * 3 + 1]);
            buf.writeFloat(this.pos[i * 3 + 2]);
        }
        buf.writeShort(this.left.length);
        for (int id : this.left) {
            buf.writeInt(id);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.carId = buf.readInt();
        int n = buf.readUnsignedShort();
        this.ids = new int[n];
        this.pos = new float[n * 3];
        for (int i = 0; i < n; ++i) {
            this.ids[i] = buf.readInt();
            this.pos[i * 3] = buf.readFloat();
            this.pos[i * 3 + 1] = buf.readFloat();
            this.pos[i * 3 + 2] = buf.readFloat();
        }
        int m = buf.readUnsignedShort();
        this.left = new int[m];
        for (int i = 0; i < m; ++i) {
            this.left[i] = buf.readInt();
        }
    }

    @Override
    public IMessage onMessage(PacketStandingSync message, MessageContext ctx) {
        ThreadUtil.runOnClientThread(() -> clientHandler.accept(message));
        return null;
    }
}
