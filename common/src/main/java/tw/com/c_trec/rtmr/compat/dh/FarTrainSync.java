package tw.com.c_trec.rtmr.compat.dh;

import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import io.netty.buffer.Unpooled;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.fabricmc.api.EnvType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Far trains from the server: a client drawing the far view asks for the cars within
 * a distance ({@link #HELLO}: its far view's range); twice a second the server sends it where the loaded cars in that
 * range are and how they are turned. Each kind of car (entity type and model state, without the scripts' data map) is
 * sent once per connection with a number; positions carry that number. Own channel: a client or server without it
 * never sends or gets anything (old clients do not ask; the client asks only when the server has the channel).
 * The server side needs no Distant Horizons.
 */
public final class FarTrainSync {
    static final ResourceLocation CHANNEL = new ResourceLocation("rtm", "far_trains");
    static final int VERSION = 1;
    /** client -> server: version, range in blocks (0: stop) */
    static final byte HELLO = 0;
    /** server -> client: new kinds (number, entity type, model state) */
    static final byte KINDS = 1;
    /** server -> client: the cars now (entity id, kind, x y z, yaw pitch roll); replaces the last list */
    static final byte CARS = 2;
    /** ticks between updates */
    static final int INTERVAL = 10;
    /** the most a client may ask for (blocks); the server's own limit is RTMConfig#distantHorizonsFarTrainRange */
    public static final int MAX_RANGE = 16384;
    /** cars nearer than this go to the player the normal way (entity tracking) */
    private static final double NEAR = 48.0D;

    private static final class Asker {
        int range;
        final Map<String, Integer> kinds = new HashMap<>();
    }

    private static final Map<UUID, Asker> ASKERS = new ConcurrentHashMap<>();
    private static int ticks;

    private FarTrainSync() {
    }

    /** common init (both sides) */
    public static void init() {
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, CHANNEL, (buf, context) -> {
            if (buf.readableBytes() < 1 || buf.readByte() != HELLO) return;
            int version = buf.readVarInt();
            int range = buf.readVarInt();
            ServerPlayer player = (ServerPlayer) context.getPlayer();
            context.queue(() -> {
                int allowed = Math.min(range, RTMConfig.distantHorizonsFarTrainRange);
                if (version != VERSION || allowed <= 0) {
                    ASKERS.remove(player.getUUID());
                } else {
                    ASKERS.computeIfAbsent(player.getUUID(), u -> new Asker()).range = allowed;
                }
            });
        });
        PlayerEvent.PLAYER_QUIT.register(p -> ASKERS.remove(p.getUUID()));
        if (Platform.getEnv() == EnvType.CLIENT) FarTrainSyncClient.register();
    }

    /** end of a server tick */
    public static void serverTick(MinecraftServer server) {
        if (ASKERS.isEmpty() || ++ticks % INTERVAL != 0) return;
        Map<ServerLevel, List<EntityTrainBase>> cars = new HashMap<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Asker a = ASKERS.get(p.getUUID());
            if (a == null) continue;
            List<EntityTrainBase> all = cars.computeIfAbsent(p.serverLevel(),
                    l -> new ArrayList<>(l.getEntities(EntityTypeTest.forClass(EntityTrainBase.class), e -> !e.isRemoved())));
            send(p, a, all);
        }
    }

    private static void send(ServerPlayer p, Asker a, List<EntityTrainBase> all) {
        int range = Math.min(a.range, RTMConfig.distantHorizonsFarTrainRange);
        if (range <= 0) return;
        double r2 = (double) range * range;
        FriendlyByteBuf kinds = null;
        int newKinds = 0;
        FriendlyByteBuf list = new FriendlyByteBuf(Unpooled.buffer());
        int n = 0;
        for (EntityTrainBase car : all) {
            double d2 = car.distanceToSqr(p);
            if (d2 > r2 || d2 < NEAR * NEAR) continue;
            ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(car.getType());
            CompoundTag state;
            try {
                state = car.getResourceState().writeToNBT();
            } catch (RuntimeException e) {
                continue;
            }
            state.remove("DataMap");
            String kind = type + "|" + state;
            Integer id = a.kinds.get(kind);
            if (id == null) {
                id = a.kinds.size();
                a.kinds.put(kind, id);
                if (kinds == null) kinds = new FriendlyByteBuf(Unpooled.buffer());
                kinds.writeVarInt(id);
                kinds.writeResourceLocation(type);
                kinds.writeNbt(state);
                newKinds++;
            }
            list.writeVarInt(car.getId());
            list.writeVarInt(id);
            list.writeDouble(car.getX());
            list.writeDouble(car.getY());
            list.writeDouble(car.getZ());
            list.writeFloat(car.getYRot());
            list.writeFloat(car.getXRot());
            list.writeFloat(car.rotationRoll);
            n++;
        }
        if (kinds != null) {
            FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
            out.writeByte(KINDS);
            out.writeVarInt(newKinds);
            out.writeBytes(kinds);
            NetworkManager.sendToPlayer(p, CHANNEL, out);
        }
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());
        out.writeByte(CARS);
        out.writeVarInt(p.serverLevel().dimension().location().hashCode());
        out.writeVarInt(n);
        out.writeBytes(list);
        NetworkManager.sendToPlayer(p, CHANNEL, out);
    }
}
