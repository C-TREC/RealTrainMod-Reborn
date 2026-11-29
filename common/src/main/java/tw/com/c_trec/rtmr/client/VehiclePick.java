package tw.com.c_trec.rtmr.client;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The crosshair pick (GameRenderer#pick -> ProjectileUtil#getEntityHitResult) tests the entity boxes, which stand
 * where the entities were at the end of the last tick, while a frame draws a moving train between its last two tick
 * positions (partial tick). RTM also places the parts of a car from the car at different times of the tick: the
 * bogies before the car moves (EntityTrainBase#onVehicleUpdate -> BogieController#updateBogies, then
 * EntityVehicleBase#updatePosAndRotationClient), the floors / seats in their own tick after it. So at speed the box of
 * a bogie lags its drawn bogie by partialTick * v and the box of a seat leads the drawn seat by (1 - partialTick) * v
 * (v = travel per tick: 1.39 blocks at 100 km/h, 2.78 at 200 km/h), against boxes 2.75 (bogie) and 1.0 (seat) wide:
 * the crosshair on a drawn bogie / seat misses it.
 * <p>
 * During the crosshair pick only, the boxes of RTM vehicles and of the bogies / parts that follow them are moved to
 * where this frame draws them (the same pose math as RenderVehicleBase / RenderBogie / EntityVehiclePart#updatePartPos
 * with the partial tick). Entity positions, boxes, collisions and the server are not touched; at rest the offset is 0
 * (the pick is as before).
 */
@Environment(EnvType.CLIENT)
public final class VehiclePick {
    /**
     * how far the search area of the pick is widened for RTM vehicles (blocks): at least the travel of one tick at the
     * highest speed a pack may set (600 km/h = 8.3 blocks per tick)
     */
    public static final double SEARCH_MARGIN = 10.0D;

    /** the partial tick of the pick running now, NaN outside it */
    private static float pickPartialTick = Float.NaN;
    /** dev switch (tw.com.c_trec.rtmr.client.PickSpeedSelfTest): false = the plain entity boxes, as before */
    public static boolean enabled = true;

    private VehiclePick() {
    }

    /** GameRenderer#pick, around its ProjectileUtil#getEntityHitResult call */
    public static void begin(float partialTick) {
        pickPartialTick = partialTick;
    }

    public static void end() {
        pickPartialTick = Float.NaN;
    }

    public static boolean active() {
        return enabled && !Float.isNaN(pickPartialTick);
    }

    /** RTM vehicles (cars, trains) and what follows them (attached bogies, seats / floors, cargo) */
    public static boolean isVehicleEntity(Entity e) {
        return e instanceof EntityVehicleBase || e instanceof EntityBogie || e instanceof EntityVehiclePart;
    }

    /** ProjectileUtil#getEntityHitResult during the pick: the candidates, plus RTM vehicles whose drawn box may be in the area */
    public static List<Entity> addCandidates(List<Entity> found, Level level, Entity except, AABB area, Predicate<Entity> filter) {
        List<Entity> more = level.getEntities(except, area.inflate(SEARCH_MARGIN), e -> isVehicleEntity(e) && filter.test(e));
        List<Entity> result = null;
        for (Entity e : more) {
            if (!found.contains(e)) {
                if (result == null) {
                    result = new ArrayList<>(found);
                }
                result.add(e);
            }
        }
        return result == null ? found : result;
    }

    /** ProjectileUtil#getEntityHitResult during the pick: the box of an RTM vehicle entity where this frame draws it */
    public static AABB pickBox(Entity e, AABB box) {
        if (!isVehicleEntity(e)) {
            return box;
        }
        net.minecraft.world.phys.Vec3 drawn = drawnPos(e, pickPartialTick);
        if (drawn == null) {
            return box;
        }
        return box.move(drawn.x - e.getX(), drawn.y - e.getY(), drawn.z - e.getZ());
    }

    /**
     * Where a frame at partialTick draws the entity (its position, the origin of its box), null when it is drawn at
     * its own interpolated position the vanilla way (not an RTM vehicle entity, a detached bogie, an independent part).
     */
    public static net.minecraft.world.phys.Vec3 drawnPos(Entity e, float pt) {
        try {
            if (e instanceof EntityBogie bogie) {
                return bogiePos(bogie, pt);
            }
            if (e instanceof EntityVehiclePart part) {
                return partPos(part, pt);
            }
            if (e instanceof EntityVehicleBase<?> vehicle) {
                // RenderVehicleBase: the body between the last two tick positions
                return new net.minecraft.world.phys.Vec3(Mth.lerp(pt, vehicle.xOld, vehicle.getX()),
                        Mth.lerp(pt, vehicle.yOld, vehicle.getY()), Mth.lerp(pt, vehicle.zOld, vehicle.getZ()));
            }
        } catch (RuntimeException ex) {
            // a car without its model set yet (the plain box then)
        }
        return null;
    }

    /** RenderBogie#renderBogie: an attached bogie is drawn at its place under the interpolated car */
    private static net.minecraft.world.phys.Vec3 bogiePos(EntityBogie bogie, float pt) {
        EntityTrainBase train = bogie.getTrain();
        if (train == null || bogie.isDetached()) {
            return null;
        }
        float[][] pos = train.getResourceState().getResourceSet().getConfig().getBogiePos();
        int i = bogie.getBogieId();
        if (pos == null || i < 0 || i >= pos.length || pos[i] == null || pos[i].length < 3) {
            return null;
        }
        Vec3 v = new Vec3(pos[i][0], pos[i][1], pos[i][2]);
        v = v.rotateAroundX(train.xRotO + NGTMath.wrapAngle(train.getXRot() - train.xRotO) * pt);
        v = v.rotateAroundY(train.yRotO + NGTMath.wrapAngle(train.getYRot() - train.yRotO) * pt);
        return new net.minecraft.world.phys.Vec3(v.getX() + Mth.lerp(pt, train.xOld, train.getX()),
                v.getY() + Mth.lerp(pt, train.yOld, train.getY()), v.getZ() + Mth.lerp(pt, train.zOld, train.getZ()));
    }

    /** EntityVehiclePart#updatePartPos with the car pose this frame draws (the seats are drawn by the car model) */
    private static net.minecraft.world.phys.Vec3 partPos(EntityVehiclePart part, float pt) {
        EntityVehicleBase<?> vehicle = part.getParentVehicle();
        if (vehicle == null || part.isIndependentPart() || vehicle.isRemoved()) {
            return null;
        }
        float roll = vehicle.prevRotationRoll + (vehicle.rotationRoll - vehicle.prevRotationRoll) * pt;
        float pitch = vehicle.xRotO + (vehicle.getXRot() - vehicle.xRotO) * pt;
        float yaw = vehicle.yRotO + NGTMath.wrapAngle(vehicle.getYRot() - vehicle.yRotO) * pt;
        Vec3 v = part.getPartVec();
        v = v.rotateAroundZ(-roll);
        v = v.rotateAroundX(pitch);
        v = v.rotateAroundY(yaw);
        float lift = vehicle instanceof EntityTrainBase train ? train.getRenderLiftOffset(pt) : vehicle.getLiftOffset();
        return new net.minecraft.world.phys.Vec3(Mth.lerp(pt, vehicle.xOld, vehicle.getX()) + v.getX(),
                Mth.lerp(pt, vehicle.yOld, vehicle.getY()) + v.getY() + lift, Mth.lerp(pt, vehicle.zOld, vehicle.getZ()) + v.getZ());
    }
}
