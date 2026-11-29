package tw.com.c_trec.rtmr.train.standing;

import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Standing on cars (user decisions 2026-11-28), replacing the AppleExtended floor (TrainPlatformHandler: a level plane
 * at the car centre's height, world block collisions, yaw only):
 * <ul>
 * <li>an entity on a car is kept in the car's model space ({@link Standing}); its movement (vanilla physics) is applied
 *     there, against the car's own shapes only ({@link CarShape}): the floor follows the car's slope and cant, world
 *     blocks (rails, platforms, tunnels) do not touch it;</li>
 * <li>players, mobs, item entities, experience orbs; not passengers, vehicles, projectiles;</li>
 * <li>leaving the floor area (sides open everywhere) gives the entity the car's velocity at that point;</li>
 * <li>walking over a gangway moves the entity to the coupled car.</li>
 * </ul>
 * The side that moves an entity runs it: the client for its own player, the server for the other entities. The other
 * side only places it ({@link StandingServer}, {@link tw.com.c_trec.rtmr.train.standing.client.StandingClient}).
 */
public final class StandingPhysics {
    /** a coupled car end's floor reaches this far over the gangway */
    public static final float GANGWAY = 1.2F;
    /** leaving the floor area: this far past its edge */
    private static final float LEAVE_MARGIN = 0.3F;
    /** how far around an entity cars are looked for (half the longest car) */
    public static final double SEARCH = 24.0D;

    private StandingPhysics() {
    }

    /** whether an entity can stand on cars at all */
    public static boolean canStand(Entity e) {
        if (e.isPassenger() || e.isVehicle() || e.isSpectator() || e.isRemoved()) {
            return false;
        }
        if (e instanceof EntityVehicleBase || e instanceof EntityBogie || e instanceof EntityVehiclePart) {
            return false;
        }
        if (e instanceof Player p) {
            return !p.getAbilities().flying;
        }
        return e instanceof LivingEntity || e instanceof ItemEntity || e instanceof ExperienceOrb;
    }

    /** the floor extension over the gangways: {front (+z), back (-z)} */
    public static float[] gangways(EntityTrainBase car, CarPose pose) {
        float front = 0.0F, back = 0.0F;
        for (int dir = 0; dir < 2; ++dir) {
            EntityTrainBase other = car.getConnectedTrain(dir);
            if (other != null && other != car) {
                if (pose.toLocal(other.getX(), other.getY() + other.getVehicleYOffset(), other.getZ()).z > 0.0D) {
                    front = GANGWAY;
                } else {
                    back = GANGWAY;
                }
            }
        }
        return new float[]{front, back};
    }

    /**
     * Entity#move of a standing entity: the vanilla movement (world axes) applied in the car, against the car's shapes.
     * The entity leaves the car (or goes to the coupled one) when it ends outside the floor area.
     */
    public static void move(Entity e, Standing s, Vec3 worldMovement) {
        EntityTrainBase car = s.car;
        CarShape shape = CarShape.of(car);
        if (shape == null || car.isRemoved()) {
            detach(e, s, false);
            e.setPos(e.getX() + worldMovement.x, e.getY() + worldMovement.y, e.getZ() + worldMovement.z);
            return;
        }
        CarPose pose = CarPose.of(car);
        float[] ends = gangways(car, pose);
        List<String> exclusion = car.getResourceState().exclusionParts;
        Vec3 m = pose.movementToLocal(worldMovement);
        double hw = e.getBbWidth() / 2.0D;
        AABB box = new AABB(s.x - hw, s.y, s.z - hw, s.x + hw, s.y + e.getBbHeight(), s.z + hw);

        // sneaking on the floor: do not walk off its edge (vanilla Entity#maybeBackOffFromEdge on the car)
        if (e.isSteppingCarefully() && e.onGround()) {
            double nx = Mth.clamp(s.x + m.x, shape.minX, shape.maxX);
            double nz = Mth.clamp(s.z + m.z, shape.minZ - ends[1], shape.maxZ + ends[0]);
            m = new Vec3(nx - s.x, m.y, nz - s.z);
        }

        List<VoxelShape> shapes = new ArrayList<>();
        shape.collect(box.expandTowards(m).inflate(e.maxUpStep() + 0.1D), exclusion, ends[0], ends[1], shapes);
        Vec3 done = collide(e, m, box, shapes);

        boolean cx = !Mth.equal(m.x, done.x), cy = m.y != done.y, cz = !Mth.equal(m.z, done.z);
        s.x += done.x;
        s.y += done.y;
        s.z += done.z;
        e.horizontalCollision = cx || cz;
        e.minorHorizontalCollision = false;
        e.verticalCollision = cy;
        e.verticalCollisionBelow = cy && m.y < 0.0D;
        e.setOnGround(e.verticalCollisionBelow);
        if (e.onGround()) {
            e.resetFallDistance();
        }
        if (cx || cy || cz) {
            Vec3 v = pose.movementToLocal(e.getDeltaMovement());
            e.setDeltaMovement(pose.movementToWorld(new Vec3(cx ? 0.0D : v.x, cy ? 0.0D : v.y, cz ? 0.0D : v.z)));
        }
        place(e, s, pose);

        if (!shape.inside(s.x, s.z, LEAVE_MARGIN, ends[0], ends[1]) || s.y < -1.5D) {
            leave(e, s, pose, done, s.y < -1.5D);
        }
    }

    /** vanilla Entity#collide (with the step up) against the given shapes only */
    private static Vec3 collide(Entity e, Vec3 m, AABB box, List<VoxelShape> shapes) {
        Vec3 done = m.lengthSqr() == 0.0D ? m : collideWithShapes(m, box, shapes);
        boolean fx = m.x != done.x, fy = m.y != done.y, fz = m.z != done.z;
        boolean ground = e.onGround() || fy && m.y < 0.0D;
        float step = e.maxUpStep();
        if (step > 0.0F && ground && (fx || fz)) {
            Vec3 a = collideWithShapes(new Vec3(m.x, step, m.z), box, shapes);
            Vec3 up = collideWithShapes(new Vec3(0.0D, step, 0.0D), box.expandTowards(m.x, 0.0D, m.z), shapes);
            if (up.y < step) {
                Vec3 b = collideWithShapes(new Vec3(m.x, 0.0D, m.z), box.move(up), shapes).add(up);
                if (b.horizontalDistanceSqr() > a.horizontalDistanceSqr()) {
                    a = b;
                }
            }
            if (a.horizontalDistanceSqr() > done.horizontalDistanceSqr()) {
                return a.add(collideWithShapes(new Vec3(0.0D, -a.y + m.y, 0.0D), box.move(a), shapes));
            }
        }
        return done;
    }

    /** vanilla Entity#collideWithShapes */
    private static Vec3 collideWithShapes(Vec3 m, AABB box, List<VoxelShape> shapes) {
        if (shapes.isEmpty()) {
            return m;
        }
        double x = m.x, y = m.y, z = m.z;
        if (y != 0.0D) {
            y = Shapes.collide(Direction.Axis.Y, box, shapes, y);
            if (y != 0.0D) {
                box = box.move(0.0D, y, 0.0D);
            }
        }
        boolean zFirst = Math.abs(x) < Math.abs(z);
        if (zFirst && z != 0.0D) {
            z = Shapes.collide(Direction.Axis.Z, box, shapes, z);
            if (z != 0.0D) {
                box = box.move(0.0D, 0.0D, z);
            }
        }
        if (x != 0.0D) {
            x = Shapes.collide(Direction.Axis.X, box, shapes, x);
            if (!zFirst && x != 0.0D) {
                box = box.move(x, 0.0D, 0.0D);
            }
        }
        if (!zFirst && z != 0.0D) {
            z = Shapes.collide(Direction.Axis.Z, box, shapes, z);
        }
        return new Vec3(x, y, z);
    }

    /** puts the entity where its car position is now */
    public static void place(Entity e, Standing s, CarPose pose) {
        Vec3 w = pose.toWorld(s.x, s.y, s.z);
        e.setPos(w.x, w.y, w.z);
        s.wx = w.x;
        s.wy = w.y;
        s.wz = w.z;
    }

    /** whether something other than the standing code moved the entity (teleport, command, ender pearl) */
    public static boolean movedElsewhere(Entity e, Standing s) {
        double dx = e.getX() - s.wx, dy = e.getY() - s.wy, dz = e.getZ() - s.wz;
        return dx * dx + dy * dy + dz * dz > 1.0D;
    }

    /**
     * Off the floor area: onto a coupled car if it is there, else off the train with the car's velocity. On the car the
     * world blocks do not touch the entity, so where it steps off may be inside blocks (a platform a little above the
     * floor, a wall): it steps up onto them as vanilla would (at most its step height), else it does not leave and this
     * tick's walk is taken back, as a wall (1.12 AppleExtended TrainPlatformHandler moved standing players with world
     * collisions, so they never ended inside blocks either). Falling through the floor ({@code fell}) leaves as before.
     */
    private static void leave(Entity e, Standing s, CarPose fromPose, Vec3 walked, boolean fell) {
        EntityTrainBase from = s.car;
        for (EntityTrainBase car : e.level().getEntitiesOfClass(EntityTrainBase.class, e.getBoundingBox().inflate(SEARCH, 4.0D, SEARCH))) {
            if (car == from || car.isRemoved()) {
                continue;
            }
            CarShape shape = CarShape.of(car);
            if (shape == null) {
                continue;
            }
            CarPose pose = CarPose.of(car);
            float[] ends = gangways(car, pose);
            Vec3 l = pose.toLocal(e.getX(), e.getY(), e.getZ());
            if (shape.inside(l.x, l.z, 0.0F, ends[0], ends[1]) && Math.abs(l.y) <= 0.6D) {
                s.car = car;
                s.x = l.x;
                s.y = Math.max(l.y, 0.0D);
                s.z = l.z;
                place(e, s, pose);
                StandingTracker.changedCar(e, from, s);
                return;
            }
        }
        if (!fell && !stepOffOntoFreeSpace(e)) {
            s.x -= walked.x;
            s.z -= walked.z;
            place(e, s, fromPose);
            Vec3 v = fromPose.movementToLocal(e.getDeltaMovement());
            e.setDeltaMovement(fromPose.movementToWorld(new Vec3(0.0D, v.y, 0.0D)));
            e.horizontalCollision = true;
            return;
        }
        detach(e, s, true);
    }

    /**
     * Whether the entity's box is clear of world blocks where it steps off the car, after stepping up onto them by at
     * most its step height (it is moved up then); entities themselves are not obstacles here (the car is one).
     */
    private static boolean stepOffOntoFreeSpace(Entity e) {
        AABB box = e.getBoundingBox();
        double top = Double.NEGATIVE_INFINITY;
        for (VoxelShape v : e.level().getBlockCollisions(e, box)) {
            if (!v.isEmpty()) {
                top = Math.max(top, v.max(Direction.Axis.Y));
            }
        }
        if (top == Double.NEGATIVE_INFINITY) {
            return true;
        }
        double up = top - box.minY;
        if (up <= 0.0D || up > e.maxUpStep() + 1.0E-3D) {
            return false;
        }
        AABB lifted = box.move(0.0D, up, 0.0D);
        for (VoxelShape v : e.level().getBlockCollisions(e, lifted)) {
            if (!v.isEmpty()) {
                return false;
            }
        }
        e.setPos(e.getX(), e.getY() + up, e.getZ());
        e.setOnGround(true);
        return true;
    }

    /**
     * Gets an entity onto a car when its feet are over the car's floor area within a step of the ground there, or it
     * fell through the floor's height this tick.
     */
    @Nullable
    public static Standing tryAttach(Entity e, EntityTrainBase car) {
        CarShape shape = CarShape.of(car);
        if (shape == null) {
            return null;
        }
        CarPose pose = CarPose.of(car);
        float[] ends = gangways(car, pose);
        Vec3 l = pose.toLocal(e.getX(), e.getY(), e.getZ());
        if (!shape.inside(l.x, l.z, 0.0F, ends[0], ends[1]) || l.y > 1.0D || l.y < -2.5D) {
            return null;
        }
        List<String> exclusion = car.getResourceState().exclusionParts;
        double hw = e.getBbWidth() / 2.0D;
        double ground = shape.groundBelow(l.x, l.y, l.z, hw, exclusion, ends[0], ends[1]);
        double y;
        if (!Double.isNaN(ground) && l.y - ground <= 0.6D && l.y >= ground - 0.6D) {
            y = Math.max(l.y, ground);
        } else {
            // fast fall: the feet crossed the floor (y = 0) since the last tick
            Vec3 p = pose.toLocal(e.xo, e.yo, e.zo);
            if (!(p.y >= -1.0E-3D && l.y < 0.0D && e.getDeltaMovement().y < 0.0D)) {
                return null;
            }
            y = 0.0D;
        }
        Standing s = new Standing(car, l.x, y, l.z);
        Standing.set(e, s);
        if (y != l.y) {
            Vec3 v = pose.movementToLocal(e.getDeltaMovement());
            e.setDeltaMovement(pose.movementToWorld(new Vec3(v.x, Math.max(v.y, 0.0D), v.z)));
            e.setOnGround(true);
        }
        place(e, s, pose);
        e.resetFallDistance();
        StandingTracker.attached(e, s);
        return s;
    }

    /** off the car; with the car's velocity at the entity's spot when it walked / was pushed off */
    public static void detach(Entity e, Standing s, boolean carryVelocity) {
        if (carryVelocity && !s.car.isRemoved()) {
            CarPose now = CarPose.of(s.car);
            CarPose prev = new CarPose().setPrevious(s.car);
            Vec3 a = prev.toWorld(s.x, s.y, s.z), b = now.toWorld(s.x, s.y, s.z);
            // added at the end of the tick (StandingTracker#applyCarried): the vanilla travel of this tick already chose
            // ground friction (it was on the floor) and would take most of it away
            StandingTracker.carry(e, b.subtract(a));
        }
        Standing.set(e, null);
        StandingTracker.detached(e, s);
    }
}
