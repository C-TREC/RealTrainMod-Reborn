package tw.com.c_trec.rtmr.compat.dh;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.vehicle.RenderVehicleBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import tw.com.c_trec.rtmr.compat.dh.FarModelCapture.Box;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cars in the far view: those the client knows beyond the normal render distance, and those the server lists farther
 * away (FarTrainSync, "3b"). Each kind of car (entity type and model state without the scripts' data map) is taken
 * once as triangles, unturned, and drawn turned as the car is (FarMeshes). Where FarMeshes cannot draw (a shader
 * pack), cars the client knows show as DH boxes instead, taken per 15 degrees of yaw (DH boxes do not turn).
 * A kind the client has no car of is taken from a car made on the client for it (never added to the level). Client.
 */
@Environment(EnvType.CLIENT)
public final class FarTrains {
    /** yaw steps per turn (boxes) */
    private static final int STEPS = 24;
    /** the box capture window around a car (blocks) */
    private static final int SIDE = 15, BELOW = 1, ABOVE = 6;
    /** a car that drew nothing (its model not built yet) is tried again this many times, a second apart */
    private static final int TRIES = 5;

    /** a capture: a kind as triangles (step < 0) or as boxes turned to a step; the car drawn for it, made here or not */
    private record Job(String kind, int step, EntityTrainBase car, boolean made, int tries, long notBefore) {
    }

    /** a car to draw: a car of the level, or a car the server listed (its entity id) */
    private record Target(String kind, EntityTrainBase car, int farId) {
    }

    private static final Map<String, List<Box>> BOXES = new HashMap<>();
    /** each kind's lift (RenderVehicleBase draws the model that far above the car's position, then turns it) */
    private static final Map<String, Float> LIFT = new HashMap<>();
    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private static final Set<String> QUEUED = new HashSet<>();
    private static final List<Target> TARGETS = new ArrayList<>();
    private static boolean errorLogged;

    private FarTrains() {
    }

    private static int step(float yaw) {
        return Math.floorMod(Math.round(yaw * STEPS / 360.0F), STEPS);
    }

    /** the kind of a car (the same string as the server's, FarTrainSync, with "train:" before it) */
    static String kind(ResourceLocation type, CompoundTag state) {
        return "train:" + type + "|" + state;
    }

    private static String kind(EntityTrainBase car) {
        CompoundTag tag = car.getResourceState().writeToNBT();
        tag.remove("DataMap");
        return kind(BuiltInRegistries.ENTITY_TYPE.getKey(car.getType()), tag);
    }

    /** end of a client tick: which cars show and what is still to be taken */
    public static void tick() {
        if (!DistantHorizonsCompat.active()) return;
        Minecraft mc = Minecraft.getInstance();
        FarTrainSyncClient.tick(DistantHorizonsCompat.farRange());
        TARGETS.clear();
        if (mc.level == null || mc.player == null || !RTMConfig.distantHorizonsFarView) {
            DhFarTrains.clear();
            return;
        }
        double far = mc.options.getEffectiveRenderDistance() * 16.0D - 16.0D;
        Set<Integer> known = new HashSet<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof EntityTrainBase car) || car.isRemoved()) continue;
            known.add(car.getId());
            if (car.distanceToSqr(mc.player) < far * far) continue;
            try {
                TARGETS.add(new Target(kind(car), car, -1));
            } catch (RuntimeException ex) {
                if (!errorLogged) {
                    errorLogged = true;
                    RTMCore.LOGGER.warn("[RTM] far view: the model of car {} could not be read (reported once)", car.getId(), ex);
                }
            }
        }
        for (Map.Entry<Integer, FarTrainSyncClient.Car> e : FarTrainSyncClient.CARS.entrySet()) {
            if (known.contains(e.getKey())) continue; // the client has the car itself
            FarTrainSyncClient.Kind k = FarTrainSyncClient.KINDS.get(e.getValue().kind);
            if (k == null) continue;
            TARGETS.add(new Target(kind(k.type(), k.state()), null, e.getKey()));
        }
        boolean meshes = FarMeshes.drawing();
        Set<Integer> boxed = new HashSet<>();
        for (Target t : TARGETS) {
            if (!FarMeshes.has(t.kind)) queue(t, -1);
            if (meshes || t.car == null) continue;
            // DH boxes: cars of the level only, while the triangles cannot be drawn
            int step = step(t.car.getYRot());
            String key = t.kind + "#" + step;
            List<Box> boxes = BOXES.get(key);
            if (boxes == null) {
                queue(t, step);
                continue;
            }
            if (boxes.isEmpty()) continue;
            boxed.add(t.car.getId());
            DhFarTrains.show(t.car.getId(), key, boxes, t.car.getX(), t.car.getY(), t.car.getZ());
        }
        DhFarTrains.keepOnly(boxed);
    }

    private static void queue(Target t, int step) {
        String key = step < 0 ? t.kind : t.kind + "#" + step;
        if (!QUEUED.add(key)) return;
        if (t.car != null) {
            QUEUE.add(new Job(t.kind, step, t.car, false, 0, 0L));
            return;
        }
        FarTrainSyncClient.Car c = FarTrainSyncClient.CARS.get(t.farId);
        EntityTrainBase made = c == null ? null : make(FarTrainSyncClient.KINDS.get(c.kind));
        if (made == null) {
            QUEUED.remove(key);
            if (step < 0) FarMeshes.taken(t.kind, FarMesh.EMPTY); // cannot be made here: not tried again
            return;
        }
        QUEUE.add(new Job(t.kind, step, made, true, 0, 0L));
    }

    /** a car of a kind the server sent, made on the client to be drawn once (not added to the level) */
    private static EntityTrainBase make(FarTrainSyncClient.Kind k) {
        Minecraft mc = Minecraft.getInstance();
        if (k == null || mc.level == null) return null;
        try {
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(k.type()).orElse(null);
            if (type == null || !(type.create(mc.level) instanceof EntityTrainBase car)) return null;
            car.getResourceState().readFromNBT(k.state().copy());
            return car;
        } catch (Throwable e) {
            // a new car sets up its model set and pack scripts, which never crash the game
            if (!errorLogged) {
                errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: a car the server listed could not be made on the client (reported once)", e);
            }
            return null;
        }
    }

    /** end of the level pass: takes one queued car */
    public static void frame() {
        if (!DistantHorizonsCompat.active() || QUEUE.isEmpty()) return;
        if (tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat.loaded() && tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat.isShaderPackInUse()) return;
        Minecraft mc = Minecraft.getInstance();
        Job job = QUEUE.poll();
        if (job.notBefore > System.currentTimeMillis()) {
            QUEUE.add(job);
            return;
        }
        String key = job.step < 0 ? job.kind : job.kind + "#" + job.step;
        QUEUED.remove(key);
        EntityTrainBase car = job.car;
        if (!job.made && (car.isRemoved() || car.level() != mc.level)) return;
        if (!(mc.getEntityRenderDispatcher().getRenderer(car) instanceof RenderVehicleBase rv)) {
            if (job.step < 0) FarMeshes.taken(job.kind, FarMesh.EMPTY);
            else BOXES.put(key, List.of());
            return;
        }
        // the car unturned (triangles) or turned to the step (boxes), level
        float yRot = car.getYRot(), yRotO = car.yRotO, xRot = car.getXRot(), xRotO = car.xRotO, roll = car.rotationRoll, rollO = car.prevRotationRoll;
        float yaw = job.step < 0 ? 0.0F : job.step * 360.0F / STEPS;
        try {
            car.setYRot(yaw);
            car.yRotO = yaw;
            car.setXRot(0.0F);
            car.xRotO = 0.0F;
            car.rotationRoll = 0.0F;
            car.prevRotationRoll = 0.0F;
            boolean empty;
            if (job.step < 0) {
                FarMesh m = FarMeshCapture.capture(pass -> rv.renderForFarView(car, 0.0D, 0.0D, 0.0D), new org.joml.Matrix4f());
                empty = m.isEmpty();
                if (!empty || job.tries + 1 >= TRIES) {
                    LIFT.put(job.kind, car.getRenderYOffset(1.0F));
                    FarMeshes.taken(job.kind, m);
                }
            } else {
                int ox = (int) Math.floor(car.getX()), oy = (int) Math.floor(car.getY()), oz = (int) Math.floor(car.getZ());
                List<Box> boxes = FarModelCapture.capture(pass -> rv.renderForFarView(car, ox, oy, oz), ox, oy, oz, SIDE, BELOW, ABOVE, 2);
                empty = boxes.isEmpty();
                if (!empty || job.tries + 1 >= TRIES) BOXES.put(key, boxes); // relative to the car's position
            }
            if (empty && job.tries + 1 < TRIES) {
                QUEUED.add(key);
                QUEUE.add(new Job(job.kind, job.step, car, job.made, job.tries + 1, System.currentTimeMillis() + 1000L)); // not built yet
            }
        } catch (Throwable e) {
            // draws the car through its renderer and pack scripts, which never crash the game
            if (job.step < 0) FarMeshes.taken(job.kind, FarMesh.EMPTY);
            else BOXES.put(key, List.of());
            if (!errorLogged) {
                errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: a car could not be taken (reported once)", e);
            }
        } finally {
            car.setYRot(yRot);
            car.yRotO = yRotO;
            car.setXRot(xRot);
            car.xRotO = xRotO;
            car.rotationRoll = roll;
            car.prevRotationRoll = rollO;
        }
    }

    /** a car to draw: its kind, where (x y z) and how turned (yaw pitch roll, degrees), its lift */
    interface Sink {
        void car(String kind, double x, double y, double z, float yaw, float pitch, float roll, float lift);
    }

    /** render thread: the cars to draw now (cars of the level interpolated for this frame, listed cars moving) */
    static void forEach(float partialTicks, Sink sink) {
        long now = System.currentTimeMillis();
        double[] p = new double[6];
        for (Target t : TARGETS) {
            // the lift is known for kinds taken in this session; kinds from the far view cache turn about the car's
            // position (pitch and roll are small on rails: the difference is a fraction of a block)
            float lift = LIFT.getOrDefault(t.kind, 0.0F);
            if (t.car != null) {
                EntityTrainBase c = t.car;
                sink.car(t.kind, Mth.lerp(partialTicks, c.xo, c.getX()), Mth.lerp(partialTicks, c.yo, c.getY()), Mth.lerp(partialTicks, c.zo, c.getZ()),
                        c.yRotO + Mth.wrapDegrees(c.getYRot() - c.yRotO) * partialTicks, Mth.lerp(partialTicks, c.xRotO, c.getXRot()),
                        Mth.lerp(partialTicks, c.prevRotationRoll, c.rotationRoll), lift);
            } else {
                FarTrainSyncClient.Car c = FarTrainSyncClient.CARS.get(t.farId);
                if (c == null) continue;
                c.pose(now, p);
                sink.car(t.kind, p[0], p[1], p[2], (float) p[3], (float) p[4], (float) p[5], lift);
            }
        }
    }
}
