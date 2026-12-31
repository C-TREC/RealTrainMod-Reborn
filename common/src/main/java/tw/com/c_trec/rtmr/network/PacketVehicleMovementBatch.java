package tw.com.c_trec.rtmr.network;

import io.netty.buffer.ByteBuf;
import jp.ngt.rtm.network.PacketVehicleMovement;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

import java.util.ArrayList;
import java.util.List;

/**
 * The vehicle / bogie movement updates of one server tick for one player ({@link VehicleMovementSync}): each entry is
 * a {@link PacketVehicleMovement}, applied in order on the client thread exactly as that packet.
 */
public class PacketVehicleMovementBatch implements IMessage, IMessageHandler<PacketVehicleMovementBatch, IMessage> {
    /** decoding limit (the server sends at most VehicleMovementSync.MAX_BATCH) */
    private static final int MAX_ENTRIES = 4096;

    private List<PacketVehicleMovement> entries;

    public PacketVehicleMovementBatch() {
    }

    public PacketVehicleMovementBatch(List<PacketVehicleMovement> entries) {
        this.entries = entries;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeShort(this.entries.size());
        for (PacketVehicleMovement m : this.entries) {
            m.writeState(buffer);
        }
        for (PacketVehicleMovement m : this.entries) {
            m.writeFine(buffer);
        }
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        int n = buffer.readUnsignedShort();
        if (n > MAX_ENTRIES) {
            throw new IllegalArgumentException("vehicle movement batch of " + n + " entries");
        }
        this.entries = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            PacketVehicleMovement m = new PacketVehicleMovement();
            m.readState(buffer);
            this.entries.add(m);
        }
        for (PacketVehicleMovement m : this.entries) {
            m.readFine(buffer);
        }
    }

    @Override
    public IMessage onMessage(PacketVehicleMovementBatch message, MessageContext ctx) {
        List<PacketVehicleMovement> list = message.entries;
        com.anatawa12.fixRtm.ThreadUtil.runOnClientThread(() -> {
            for (PacketVehicleMovement m : list) {
                PacketVehicleMovement.apply(m);
            }
        });
        return null;
    }
}
