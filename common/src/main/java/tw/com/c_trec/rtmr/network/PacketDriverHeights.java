package tw.com.c_trec.rtmr.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import tw.com.c_trec.rtmr.train.DriverHeight;
import tw.com.c_trec.rtmr.train.DriverHeightClient;
import tw.com.c_trec.rtmr.train.DriverHeights;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server to clients: the driver heights of players, see {@link DriverHeights} */
public class PacketDriverHeights implements IMessage, IMessageHandler<PacketDriverHeights, IMessage> {
    private Map<UUID, DriverHeight> heights = Map.of();

    public PacketDriverHeights() {
    }

    public PacketDriverHeights(Map<UUID, DriverHeight> heights) {
        this.heights = Map.copyOf(heights);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        new FriendlyByteBuf(buf).writeMap(this.heights, FriendlyByteBuf::writeUUID, (b, height) -> b.writeUtf(height.configValue));
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.heights = new FriendlyByteBuf(buf).readMap(HashMap::new, FriendlyByteBuf::readUUID, b -> DriverHeight.fromConfig(b.readUtf()));
    }

    @Override
    public IMessage onMessage(PacketDriverHeights message, MessageContext ctx) {
        DriverHeightClient.onHeights(message.heights);
        return null;
    }
}
