package tw.com.c_trec.rtmr.train.standing;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * An entity standing on a car: the car and the entity's feet position in the car's model space (see {@link CarPose}).
 * Kept on the entity itself ({@link Holder}, mixin EntityStandingMixin) so the per-move check costs one field read.
 */
public final class Standing {
    public EntityTrainBase car;
    public double x, y, z;
    /** the world position last given to the entity (a different one means something else moved it: detach) */
    public double wx, wy, wz;
    /** server: the local position last sent to the clients */
    float sentX = Float.NaN, sentY, sentZ;
    /** client, local player: the local position last sent to the server */
    public float reportedX = Float.NaN, reportedY, reportedZ;
    /** client, local player: ticks since the last report (a report at least once a second) */
    public int reportAge;
    /** the local position at the last walk animation update (LivingEntity#calculateEntityAnimation) */
    public double ax, az;

    public Standing(EntityTrainBase car, double x, double y, double z) {
        this.car = car;
        this.x = x;
        this.y = y;
        this.z = z;
        this.ax = x;
        this.az = z;
    }

    /** implemented by Entity (mixin) */
    public interface Holder {
        @Nullable
        Standing rtmr$getStanding();

        void rtmr$setStanding(@Nullable Standing standing);
    }

    @Nullable
    public static Standing get(Entity entity) {
        return ((Holder) entity).rtmr$getStanding();
    }

    public static void set(Entity entity, @Nullable Standing standing) {
        ((Holder) entity).rtmr$setStanding(standing);
    }

    public static boolean isStanding(Entity entity) {
        return ((Holder) entity).rtmr$getStanding() != null;
    }
}
