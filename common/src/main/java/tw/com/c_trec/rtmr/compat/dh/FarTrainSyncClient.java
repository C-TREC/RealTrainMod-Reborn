package tw.com.c_trec.rtmr.compat.dh;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import jp.ngt.rtm.RTMConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Client half of {@link FarTrainSync}: asks the server for the cars within the far view's range (when the server has
 * the channel and the far view is on), keeps the kinds it was sent and the cars of the last list, and moves each car
 * smoothly from where it was drawn to its new place over one update interval. Client thread.
 */
@Environment(EnvType.CLIENT)
public final class FarTrainSyncClient {
    /** a kind of car: entity type and model state */
    record Kind(ResourceLocation type, CompoundTag state) {
    }

    /** a far car: its kind, the pose it moves from and to (x y z yaw pitch roll), since when */
    static final class Car {
        int kind;
        final double[] from = new double[6], to = new double[6];
        long since;
        boolean listed;

        /** the pose now, into {@code out} */
        void pose(long now, double[] out) {
            double t = Math.min(1.0D, Math.max(0.0D, (now - this.since) / (FarTrainSync.INTERVAL * 50.0D)));
            for (int i = 0; i < 6; ++i) {
                double a = this.from[i], b = this.to[i];
                if (i >= 3) b = a + net.minecraft.util.Mth.wrapDegrees(b - a); // the short way round
                out[i] = a + (b - a) * t;
            }
        }
    }

    static final Map<Integer, Kind> KINDS = new HashMap<>();
    static final Map<Integer, Car> CARS = new HashMap<>();
    private static int askedRange = -1;

    private FarTrainSyncClient() {
    }

    static void register() {
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, FarTrainSync.CHANNEL, (buf, context) -> {
            byte what = buf.readByte();
            if (what == FarTrainSync.KINDS) {
                int n = buf.readVarInt();
                Map<Integer, Kind> got = new HashMap<>();
                for (int i = 0; i < n; ++i) {
                    int id = buf.readVarInt();
                    got.put(id, new Kind(buf.readResourceLocation(), buf.readNbt()));
                }
                context.queue(() -> KINDS.putAll(got));
            } else if (what == FarTrainSync.CARS) {
                int dim = buf.readVarInt();
                int n = buf.readVarInt();
                int[] ids = new int[n], kinds = new int[n];
                double[] poses = new double[n * 6];
                for (int i = 0; i < n; ++i) {
                    ids[i] = buf.readVarInt();
                    kinds[i] = buf.readVarInt();
                    poses[i * 6] = buf.readDouble();
                    poses[i * 6 + 1] = buf.readDouble();
                    poses[i * 6 + 2] = buf.readDouble();
                    poses[i * 6 + 3] = buf.readFloat();
                    poses[i * 6 + 4] = buf.readFloat();
                    poses[i * 6 + 5] = buf.readFloat();
                }
                context.queue(() -> listed(dim, ids, kinds, poses));
            }
        });
    }

    private static void listed(int dim, int[] ids, int[] kinds, double[] poses) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension().location().hashCode() != dim) return; // sent for the level left
        long now = System.currentTimeMillis();
        double[] p = new double[6];
        for (Car c : CARS.values()) c.listed = false;
        for (int i = 0; i < ids.length; ++i) {
            Car c = CARS.get(ids[i]);
            boolean fresh = c == null || c.kind != kinds[i];
            if (c == null) CARS.put(ids[i], c = new Car());
            if (fresh) {
                System.arraycopy(poses, i * 6, c.from, 0, 6); // a car new here: where it is (no slide from elsewhere)
            } else {
                c.pose(now, p);
                System.arraycopy(p, 0, c.from, 0, 6);
            }
            System.arraycopy(poses, i * 6, c.to, 0, 6);
            c.kind = kinds[i];
            c.since = now;
            c.listed = true;
        }
        for (Iterator<Car> it = CARS.values().iterator(); it.hasNext(); ) if (!it.next().listed) it.remove();
    }

    /** end of a client tick: asks for the far view's range when it changed (once the server can take it) */
    static void tick(int range) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null || mc.level == null) {
            reset();
            return;
        }
        int want = RTMConfig.distantHorizonsFarView ? range : 0;
        if (want == askedRange || !NetworkManager.canServerReceive(FarTrainSync.CHANNEL)) return;
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
        out.writeByte(FarTrainSync.HELLO);
        out.writeVarInt(FarTrainSync.VERSION);
        out.writeVarInt(Math.max(0, want));
        NetworkManager.sendToServer(FarTrainSync.CHANNEL, out);
        askedRange = want;
        if (want == 0) CARS.clear();
    }

    /** left the server: asked again on the next one; kinds are per connection */
    static void reset() {
        askedRange = -1;
        KINDS.clear();
        CARS.clear();
    }
}
