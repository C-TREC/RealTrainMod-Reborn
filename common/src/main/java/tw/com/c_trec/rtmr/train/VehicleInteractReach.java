package tw.com.c_trec.rtmr.train;

import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.train.standing.Standing;

/**
 * Server check of a player's click on an RTM vehicle (ServerGamePacketListenerImpl#handleInteract; user decision
 * 2026-11-30). A client draws RTM vehicles {@link EntityVehicleBase#getRenderDelayTicks()} ticks (snapshot
 * interpolation, 6 for trains) plus its latency behind the server, so a player beside the track clicks a moving train
 * where the server's train was that many ticks ago; vanilla's reach test (eye to the entity box: 6 blocks, Forge
 * {@code canReach(entity, 3)}) then drops the click from about 60 - 90 km/h on (1.12 the same).
 * <p>
 * For RTM vehicles, attached bogies and attached parts (seats / floors / cargo) only, the click is also accepted when
 * the entity box, moved back along the path its car really took on this server during the last
 * {@code min(renderDelay + SLACK_TICKS + ceil(latency / 50 ms), MAX_LAG_TICKS)} ticks (positions of
 * {@link VehicleTrail}, sampled every {@link #STEP} blocks between ticks), is within the same reach. The shift is
 * capped at {@link #MAX_SHIFT} blocks and stops at a jump of more than {@link #MAX_STEP_PER_TICK} blocks in one tick
 * (teleport). Players riding / standing on an RTM vehicle (their server position moves with the server's cars) and
 * every other entity keep the vanilla test; a vehicle that has not moved gives a shift of 0 (vanilla).
 */
public final class VehicleInteractReach {
    /** the client's tick order / interpolation smoothing (EntityVehicleBase#perTickAlpha) beyond the render delay */
    public static final int SLACK_TICKS = 2;
    /** at most this much latency counts (ticks, 400 ms) */
    public static final int MAX_LATENCY_TICKS = 8;
    /** at most this many ticks back (6 + 2 + 8) */
    public static final int MAX_LAG_TICKS = 16;
    /** at most this far back along the path (blocks) */
    public static final double MAX_SHIFT = 64.0D;
    /** a larger jump between two ticks is a teleport, not travel (blocks; 1150 km/h) */
    public static final double MAX_STEP_PER_TICK = 16.0D;
    /** sampling distance along the path between two ticks (blocks) */
    public static final double STEP = 0.5D;
    /** dev switch (PickSpeedSelfTest): false = the vanilla reach test only, as before */
    public static volatile boolean enabled = true;

    private VehicleInteractReach() {
    }

    /** the car whose motion the entity follows, or null (not an RTM vehicle entity, a detached bogie, an independent part) */
    public static EntityVehicleBase<?> carOf(Entity e) {
        if (e instanceof EntityVehicleBase<?> v) {
            return v;
        }
        if (e instanceof EntityBogie b) {
            return b.isDetached() ? null : b.getTrain();
        }
        if (e instanceof EntityVehiclePart p) {
            return p.isIndependentPart() ? null : p.getParentVehicle();
        }
        return null;
    }

    /** whether the player moves with RTM vehicles on this server (riding one or its seat, standing on a car) */
    public static boolean onVehicle(ServerPlayer player) {
        Entity root = player.getRootVehicle();
        return (root != player && carOf(root) != null) || Standing.get(player) != null;
    }

    /** ticks back a click of this player on this car may refer to */
    public static int lagTicks(ServerPlayer player, EntityVehicleBase<?> car) {
        int latency = (int) Math.min(MAX_LATENCY_TICKS, Math.ceil(Math.max(0, player.latency) / 50.0D));
        return Math.min(MAX_LAG_TICKS, Math.max(0, car.getRenderDelayTicks()) + SLACK_TICKS + latency);
    }

    /**
     * Whether the box (the target's box as the reach test uses it) moved back along its car's path of the last
     * {@link #lagTicks} ticks comes within maxDistSq of the eye. False for entities this does not apply to.
     */
    public static boolean withinLagged(ServerPlayer player, Entity target, AABB box, Vec3 eye, double maxDistSq) {
        EntityVehicleBase<?> car = enabled ? carOf(target) : null;
        if (car == null || car.isRemoved() || target.level() != player.level() || onVehicle(player)) {
            return false;
        }
        VehicleTrail trail = car.positionTrail;
        int ticks = lagTicks(player, car);
        double[] p = new double[3];
        double cx = car.getX(), cy = car.getY(), cz = car.getZ();
        double px = cx, py = cy, pz = cz;
        for (int n = 0; n <= ticks && trail.get(n, p); ++n) {
            double sx = p[0] - px, sy = p[1] - py, sz = p[2] - pz;
            double step = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (step > MAX_STEP_PER_TICK) {
                break;
            }
            int parts = Math.max(1, (int) Math.ceil(step / STEP));
            for (int k = 1; k <= parts; ++k) {
                double f = (double) k / parts;
                double dx = px + sx * f - cx, dy = py + sy * f - cy, dz = pz + sz * f - cz;
                if (dx * dx + dy * dy + dz * dz > MAX_SHIFT * MAX_SHIFT) {
                    return false;
                }
                if (box.move(dx, dy, dz).distanceToSqr(eye) < maxDistSq) {
                    return true;
                }
            }
            px = p[0];
            py = p[1];
            pz = p[2];
        }
        return false;
    }
}
