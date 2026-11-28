package tw.com.c_trec.rtmr.train.standing.client;

import dev.architectury.event.events.client.ClientTickEvent;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import tw.com.c_trec.rtmr.network.PacketStandingReport;
import tw.com.c_trec.rtmr.network.PacketStandingSync;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.BlockEntityCulling;
import tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents;
import tw.com.c_trec.rtmr.train.standing.CarPose;
import tw.com.c_trec.rtmr.train.standing.CarShape;
import tw.com.c_trec.rtmr.train.standing.Standing;
import tw.com.c_trec.rtmr.train.standing.StandingPhysics;
import tw.com.c_trec.rtmr.train.standing.StandingTracker;

/**
 * Client side of the standing floor, at the end of each client tick (the cars have moved):
 * <ul>
 * <li>the own player: gets onto a car below it, is put where its car position is now (its movement in the car ran in
 *     Entity#move, mixin EntityStandingMixin), leaves when teleported; reports its car position to the server when it
 *     changed (once a second at least);</li>
 * <li>other entities (players, mobs, items) standing on cars: placed from the server's car positions
 *     ({@link PacketStandingSync}) on this client's car, so they ride with the car as it is drawn here.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class StandingClient {
    private static final float REPORT_EPSILON = 1.0E-3F;
    /** remote standing entities: entity id -> car id + position */
    private static final Int2ObjectMap<Remote> REMOTE = new Int2ObjectOpenHashMap<>();
    private static boolean reportNow;
    private static boolean reportedStanding;

    private static final class Remote {
        int carId;
        float x, y, z;
        int missing;
    }

    private StandingClient() {
    }

    public static void init() {
        PacketStandingSync.clientHandler = StandingClient::onSync;
        StandingTracker.clientChanged = () -> reportNow = true;
        CarShape.boundsProvider = StandingClient::modelBounds;
        ClientTickEvent.CLIENT_POST.register(StandingClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        StandingCamera.init();
    }

    private static float[] modelBounds(ModelSetTrain set) {
        return set.modelObj == null || set.modelObj.model == null ? null : BlockEntityCulling.getModelBounds(set.modelObj.model);
    }

    private static void clear() {
        REMOTE.clear();
        StandingTracker.clear(true);
        reportNow = false;
        reportedStanding = false;
    }

    private static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null) {
            return;
        }
        Standing s = Standing.get(p);
        if (s != null) {
            if (!StandingPhysics.canStand(p) || s.car.isRemoved() || s.car.level() != level || StandingPhysics.movedElsewhere(p, s)) {
                StandingPhysics.detach(p, s, false);
            } else {
                StandingPhysics.place(p, s, CarPose.of(s.car));
            }
        } else if (StandingPhysics.canStand(p)) {
            for (EntityTrainBase car : level.getEntitiesOfClass(EntityTrainBase.class, p.getBoundingBox().inflate(StandingPhysics.SEARCH, 6.0D, StandingPhysics.SEARCH))) {
                if (!car.isRemoved() && StandingPhysics.tryAttach(p, car) != null) {
                    break;
                }
            }
        }
        StandingTracker.applyCarried(true, null);
        report(Standing.get(p));
        placeRemote(level, p);
    }

    private static void report(Standing s) {
        if (s == null) {
            if (reportedStanding) {
                RTMCore.NETWORK_WRAPPER.sendToServer(new PacketStandingReport());
                reportedStanding = false;
            }
            reportNow = false;
            return;
        }
        float x = (float) s.x, y = (float) s.y, z = (float) s.z;
        ++s.reportAge;
        if (reportNow || !reportedStanding || s.reportAge >= 20 || Float.isNaN(s.reportedX)
                || Math.abs(x - s.reportedX) > REPORT_EPSILON || Math.abs(y - s.reportedY) > REPORT_EPSILON || Math.abs(z - s.reportedZ) > REPORT_EPSILON) {
            RTMCore.NETWORK_WRAPPER.sendToServer(new PacketStandingReport(s.car.getId(), x, y, z));
            s.reportedX = x;
            s.reportedY = y;
            s.reportedZ = z;
            s.reportAge = 0;
            reportedStanding = true;
        }
        reportNow = false;
    }

    private static void placeRemote(ClientLevel level, LocalPlayer self) {
        if (REMOTE.isEmpty()) {
            return;
        }
        for (ObjectIterator<Int2ObjectMap.Entry<Remote>> it = REMOTE.int2ObjectEntrySet().iterator(); it.hasNext(); ) {
            Int2ObjectMap.Entry<Remote> en = it.next();
            Remote r = en.getValue();
            Entity e = level.getEntity(en.getIntKey());
            Entity c = level.getEntity(r.carId);
            if (e == null || e == self || !(c instanceof EntityTrainBase car)) {
                if (++r.missing > 100) {
                    it.remove();
                    if (e != null && e != self) {
                        Standing.set(e, null);
                    }
                }
                continue;
            }
            r.missing = 0;
            Standing s = Standing.get(e);
            if (s == null || s.car != car) {
                s = new Standing(car, r.x, r.y, r.z);
                Standing.set(e, s);
            }
            s.x = r.x;
            s.y = r.y;
            s.z = r.z;
            StandingPhysics.place(e, s, CarPose.of(car));
        }
    }

    private static void onSync(PacketStandingSync p) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        ClientLevel level = mc.level;
        if (self == null || level == null) {
            return;
        }
        for (int i = 0; i < p.ids.length; ++i) {
            int id = p.ids[i];
            if (id == self.getId()) {
                continue; // this client moves its own player
            }
            Remote r = REMOTE.computeIfAbsent(id, k -> new Remote());
            r.carId = p.carId;
            r.x = p.pos[i * 3];
            r.y = p.pos[i * 3 + 1];
            r.z = p.pos[i * 3 + 2];
        }
        for (int id : p.left) {
            if (id == self.getId()) {
                // the server put the own player off the car (refused report, teleport, ...)
                Standing s = Standing.get(self);
                if (s != null && (p.carId < 0 || s.car.getId() == p.carId)) {
                    StandingPhysics.detach(self, s, false);
                    reportedStanding = false;
                }
                continue;
            }
            Remote r = REMOTE.get(id);
            if (r != null && r.carId == p.carId) {
                REMOTE.remove(id);
                Entity e = level.getEntity(id);
                if (e != null) {
                    Standing.set(e, null);
                }
            }
        }
    }
}
