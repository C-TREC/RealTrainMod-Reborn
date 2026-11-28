package tw.com.c_trec.rtmr.train.standing;

import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.TickEvent;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import jp.apple.appleextended.train.TrainTickHandler;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.network.PacketStandingReport;
import tw.com.c_trec.rtmr.network.PacketStandingSync;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Server side of the standing floor, at the end of each level tick (the cars have moved):
 * <ol>
 * <li>mobs / items / orbs over a car's floor get onto it ({@link StandingPhysics#tryAttach}); one entity lookup in the
 *     area of each car (vanilla's entity sections), no scan of all entities;</li>
 * <li>every standing entity is put where its car position is now (players: the position their client reports);</li>
 * <li>the clients near a car get the standing entities that moved in it and the ones that left
 *     ({@link PacketStandingSync}): only changes, plus a refresh once a second while anything stands on the car.</li>
 * </ol>
 */
public final class StandingServer {
    /** a report further than this from the floor area is refused */
    private static final float REPORT_MARGIN = 1.5F;
    private static final float SENT_EPSILON = 1.0E-3F;

    private StandingServer() {
    }

    public static void init() {
        TickEvent.SERVER_LEVEL_POST.register(StandingServer::onLevelTick);
        LifecycleEvent.SERVER_STOPPED.register(server -> StandingTracker.clear(false));
    }

    private static void onLevelTick(ServerLevel level) {
        StandingTracker.applyCarried(false, level);
        java.util.Collection<EntityTrainBase> trains = TrainTickHandler.trains(level);
        if (trains.isEmpty() && StandingTracker.SERVER.isEmpty() && StandingTracker.LEFT.isEmpty()) {
            return;
        }
        // 1. mobs / items getting on
        for (EntityTrainBase car : trains) {
            if (car.isRemoved()) {
                continue;
            }
            AABB area = worldArea(car);
            if (area == null) {
                continue;
            }
            for (Entity e : level.getEntities(car, area, StandingServer::mayGetOn)) {
                StandingPhysics.tryAttach(e, car);
            }
        }
        // 2. place everything standing in this level
        Map<EntityTrainBase, List<Entity>> byCar = new IdentityHashMap<>();
        for (Entity e : StandingTracker.SERVER.toArray(new Entity[0])) {
            if (e.level() != level) {
                continue;
            }
            Standing s = Standing.get(e);
            if (s == null) {
                StandingTracker.SERVER.remove(e);
                continue;
            }
            if (!StandingPhysics.canStand(e) || s.car.isRemoved() || s.car.level() != level || StandingPhysics.movedElsewhere(e, s)) {
                StandingPhysics.detach(e, s, false);
                continue;
            }
            StandingPhysics.place(e, s, CarPose.of(s.car));
            if (e instanceof ServerPlayer p) {
                level.getChunkSource().move(p);
            }
            byCar.computeIfAbsent(s.car, c -> new ArrayList<>()).add(e);
        }
        // 3. tell the clients
        boolean refresh = level.getGameTime() % 20L == 0L;
        for (Map.Entry<EntityTrainBase, List<Entity>> en : byCar.entrySet()) {
            sync(level, en.getKey(), en.getValue(), refresh);
        }
        if (!StandingTracker.LEFT.isEmpty()) {
            for (EntityTrainBase car : StandingTracker.LEFT.keySet().toArray(new EntityTrainBase[0])) {
                if (car.level() == level && !byCar.containsKey(car)) {
                    sync(level, car, List.of(), false);
                }
            }
        }
    }

    private static boolean mayGetOn(Entity e) {
        return !(e instanceof Player) && StandingPhysics.canStand(e) && !Standing.isStanding(e);
    }

    /** the world box around a car's floor area, from below the floor to a little above it */
    private static AABB worldArea(EntityTrainBase car) {
        CarShape shape = CarShape.of(car);
        if (shape == null) {
            return null;
        }
        CarPose pose = CarPose.of(car);
        float g = StandingPhysics.GANGWAY;
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int i = 0; i < 8; ++i) {
            Vec3 w = pose.toWorld((i & 1) == 0 ? shape.minX : shape.maxX, (i & 2) == 0 ? -2.5D : 1.0D, (i & 4) == 0 ? shape.minZ - g : shape.maxZ + g);
            minX = Math.min(minX, w.x);
            minY = Math.min(minY, w.y);
            minZ = Math.min(minZ, w.z);
            maxX = Math.max(maxX, w.x);
            maxY = Math.max(maxY, w.y);
            maxZ = Math.max(maxZ, w.z);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static void sync(ServerLevel level, EntityTrainBase car, List<Entity> standing, boolean refresh) {
        IntArrayList left = StandingTracker.LEFT.remove(car);
        int n = 0;
        int[] ids = new int[standing.size()];
        float[] pos = new float[standing.size() * 3];
        for (Entity e : standing) {
            Standing s = Standing.get(e);
            float x = (float) s.x, y = (float) s.y, z = (float) s.z;
            if (!refresh && !Float.isNaN(s.sentX) && Math.abs(x - s.sentX) < SENT_EPSILON && Math.abs(y - s.sentY) < SENT_EPSILON && Math.abs(z - s.sentZ) < SENT_EPSILON) {
                continue;
            }
            s.sentX = x;
            s.sentY = y;
            s.sentZ = z;
            ids[n] = e.getId();
            pos[n * 3] = x;
            pos[n * 3 + 1] = y;
            pos[n * 3 + 2] = z;
            ++n;
        }
        if (n == 0 && (left == null || left.isEmpty())) {
            return;
        }
        PacketStandingSync packet = new PacketStandingSync(car.getId(), java.util.Arrays.copyOf(ids, n), java.util.Arrays.copyOf(pos, n * 3),
                left == null ? new int[0] : left.toIntArray());
        for (ServerPlayer p : level.getChunkSource().chunkMap.getPlayers(new ChunkPos(car.blockPosition()), false)) {
            RTMCore.NETWORK_WRAPPER.sendTo(packet, p);
        }
    }

    /** a player's report of where they stand (server thread) */
    public static void onReport(ServerPlayer player, PacketStandingReport r) {
        Standing s = Standing.get(player);
        if (r.carId < 0) {
            if (s != null) {
                StandingPhysics.detach(player, s, false);
            }
            return;
        }
        Entity e = player.serverLevel().getEntity(r.carId);
        EntityTrainBase car = e instanceof EntityTrainBase t && !t.isRemoved() ? t : null;
        CarShape shape = car == null ? null : CarShape.of(car);
        boolean ok = shape != null && StandingPhysics.canStand(player) && Float.isFinite(r.x) && Float.isFinite(r.y) && Float.isFinite(r.z)
                && player.distanceToSqr(car) < 48.0D * 48.0D
                && shape.inside(r.x, r.z, REPORT_MARGIN, StandingPhysics.GANGWAY, StandingPhysics.GANGWAY) && r.y >= -1.5F && r.y <= 3.0F;
        if (!ok) {
            if (s != null) {
                StandingPhysics.detach(player, s, false);
            } else {
                // the client thinks it stands: tell it it does not
                RTMCore.NETWORK_WRAPPER.sendTo(new PacketStandingSync(-1, new int[0], new float[0], new int[]{player.getId()}), player);
            }
            return;
        }
        if (s == null) {
            s = new Standing(car, r.x, r.y, r.z);
            Standing.set(player, s);
            StandingTracker.attached(player, s);
        } else if (s.car != car) {
            EntityTrainBase from = s.car;
            s.car = car;
            StandingTracker.changedCar(player, from, s);
        }
        s.x = r.x;
        s.y = r.y;
        s.z = r.z;
        StandingPhysics.place(player, s, CarPose.of(car));
        player.resetFallDistance();
    }
}
