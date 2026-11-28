package tw.com.c_trec.rtmr.train.standing;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.world.phys.Vec3;

/**
 * Where a car body is: the origin of its model space in the world and the rotation of the model space, exactly as
 * RenderVehicleBase#renderVehicleBase draws the body: translate (x, y + getRenderYOffset, z), then GL rotations
 * Y(yaw), X(-pitch), Z(roll). Model y = 0 is the car floor (the height the AppleExtended floor used:
 * y + TRAIN_HEIGHT + the add-on lift).
 * <p>
 * Local coordinates of the standing floor are this model space: x across the car, y up from the floor, z along it.
 */
public final class CarPose {
    public double ox, oy, oz;
    /** rotation model -> world, row major: world = M * local */
    public double m00, m01, m02, m10, m11, m12, m20, m21, m22;
    public float yaw, pitch, roll;

    /** the pose at the end of the last tick */
    public static CarPose of(EntityTrainBase car) {
        return new CarPose().set(car, 1.0F);
    }

    /** the pose a frame draws (partial tick), or the start of the tick (0) */
    public static CarPose of(EntityTrainBase car, float partialTicks) {
        return new CarPose().set(car, partialTicks);
    }

    public CarPose set(EntityTrainBase car, float pt) {
        if (pt >= 1.0F) {
            this.ox = car.getX();
            this.oy = car.getY() + car.getVehicleYOffset();
            this.oz = car.getZ();
            return this.rotation(car.getYRot(), car.getXRot(), car.rotationRoll, true);
        }
        this.ox = car.xo + (car.getX() - car.xo) * pt;
        this.oy = car.yo + (car.getY() - car.yo) * pt + car.getRenderYOffset(pt);
        this.oz = car.zo + (car.getZ() - car.zo) * pt;
        float yaw = car.yRotO + NGTMath.wrapAngle(car.getYRot() - car.yRotO) * pt;
        float pitch = car.xRotO + (car.getXRot() - car.xRotO) * pt;
        float roll = car.prevRotationRoll + (car.rotationRoll - car.prevRotationRoll) * pt;
        return this.rotation(yaw, pitch, roll, true);
    }

    /**
     * the pose at the start of the tick: the previous position and angles (prevRotationRoll / xRotO / yRotO), used for
     * the velocity of a point of the car
     */
    public CarPose setPrevious(EntityTrainBase car) {
        this.ox = car.xo;
        this.oy = car.yo + car.getVehicleYOffset();
        this.oz = car.zo;
        return this.rotation(car.yRotO, car.xRotO, car.prevRotationRoll, true);
    }

    /** @param tilt false: yaw only (pitch and roll left out) */
    public CarPose rotation(float yaw, float pitch, float roll, boolean tilt) {
        this.yaw = yaw;
        this.pitch = tilt ? pitch : 0.0F;
        this.roll = tilt ? roll : 0.0F;
        double y = Math.toRadians(yaw), p = Math.toRadians(-this.pitch), r = Math.toRadians(this.roll);
        double cy = Math.cos(y), sy = Math.sin(y), cp = Math.cos(p), sp = Math.sin(p), cr = Math.cos(r), sr = Math.sin(r);
        // Ry(y) * Rx(p) * Rz(r), GL (right handed) rotations
        // Rx(p) * Rz(r) = [[cr, -sr, 0], [cp*sr, cp*cr, -sp], [sp*sr, sp*cr, cp]]
        double a00 = cr, a01 = -sr, a02 = 0.0D;
        double a10 = cp * sr, a11 = cp * cr, a12 = -sp;
        double a20 = sp * sr, a21 = sp * cr, a22 = cp;
        // Ry(y) = [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]
        this.m00 = cy * a00 + sy * a20;
        this.m01 = cy * a01 + sy * a21;
        this.m02 = cy * a02 + sy * a22;
        this.m10 = a10;
        this.m11 = a11;
        this.m12 = a12;
        this.m20 = -sy * a00 + cy * a20;
        this.m21 = -sy * a01 + cy * a21;
        this.m22 = -sy * a02 + cy * a22;
        return this;
    }

    public Vec3 toWorld(double lx, double ly, double lz) {
        return new Vec3(this.ox + this.m00 * lx + this.m01 * ly + this.m02 * lz,
                this.oy + this.m10 * lx + this.m11 * ly + this.m12 * lz,
                this.oz + this.m20 * lx + this.m21 * ly + this.m22 * lz);
    }

    /** a direction model -> world */
    public Vec3 dirToWorld(double lx, double ly, double lz) {
        return new Vec3(this.m00 * lx + this.m01 * ly + this.m02 * lz,
                this.m10 * lx + this.m11 * ly + this.m12 * lz,
                this.m20 * lx + this.m21 * ly + this.m22 * lz);
    }

    public Vec3 toLocal(double wx, double wy, double wz) {
        double dx = wx - this.ox, dy = wy - this.oy, dz = wz - this.oz;
        // the inverse of a rotation is its transpose
        return new Vec3(this.m00 * dx + this.m10 * dy + this.m20 * dz,
                this.m01 * dx + this.m11 * dy + this.m21 * dz,
                this.m02 * dx + this.m12 * dy + this.m22 * dz);
    }

    /** a direction world -> model */
    public Vec3 dirToLocal(double wx, double wy, double wz) {
        return new Vec3(this.m00 * wx + this.m10 * wy + this.m20 * wz,
                this.m01 * wx + this.m11 * wy + this.m21 * wz,
                this.m02 * wx + this.m12 * wy + this.m22 * wz);
    }

    /**
     * A world movement (vanilla physics: walking input around the world vertical, gravity / jumps along it) as a
     * movement in the car: the horizontal part turned by the car's yaw only, so walking goes along the floor plane
     * whatever its slope / cant, the vertical part along the car's up.
     */
    public Vec3 movementToLocal(Vec3 world) {
        double y = Math.toRadians(this.yaw);
        double cy = Math.cos(y), sy = Math.sin(y);
        // Ry(-yaw)
        return new Vec3(cy * world.x - sy * world.z, world.y, sy * world.x + cy * world.z);
    }

    /** the inverse of {@link #movementToLocal} */
    public Vec3 movementToWorld(Vec3 local) {
        double y = Math.toRadians(this.yaw);
        double cy = Math.cos(y), sy = Math.sin(y);
        return new Vec3(cy * local.x + sy * local.z, local.y, -sy * local.x + cy * local.z);
    }
}
