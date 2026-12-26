package tw.com.c_trec.rtmr.train.spray;

import jp.ngt.rtm.rail.BlockLargeRailBase;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** a wisp of powder or a flake in the air. Its place is the lowest point of it, so that it grows upwards from the ground */
final class SnowPuff {
    private static final double DRAG = 0.93D, DRAG_UP = 0.88D;
    /** what it glides over instead of being stopped by it */
    private static final double STEP = 0.6D;
    /** a car presses powder that is no deeper in its body than this out of it */
    private static final double PRESSED = 0.5D;
    private static final int LIGHT_TICKS = 5, FADE_IN = 3;
    private static final double SWIRL_PER_TICK = 0.25D;

    /** {@code from}, {@code to}: half the width when it is new and at its end; {@code lifts}: how the whirling air carries it up at first, less and less;
     * {@code sinks}: gravity; {@code swirl}: how much the air pushes it about */
    record Look(double from, double to, float alpha, int lifetime, double lifts, double sinks, double swirl, boolean isFlake) {
    }

    final Look look;
    /** picks its texture, the way it turns and how the air moves it */
    final int variant;
    private final float turn, turning;
    double xo, yo, zo, x, y, z;
    private double xd, yd, zd;
    private int age;
    int light;
    boolean isGone;
    /** of the frame that is drawn */
    double depth;

    SnowPuff(Vec3 at, Vec3 speed, Look look, int variant) {
        this.look = look;
        this.variant = variant;
        this.xo = this.x = at.x;
        this.yo = this.y = at.y;
        this.zo = this.z = at.z;
        this.xd = speed.x;
        this.yd = speed.y;
        this.zd = speed.z;
        this.turn = (variant >> 4 & 255) / 255.0F * Mth.TWO_PI;
        this.turning = ((variant >> 12 & 255) / 255.0F - 0.5F) * 0.05F;
    }

    void tick(ClientLevel level) {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        if (++this.age >= this.look.lifetime) {
            this.isGone = true;
            return;
        }
        double swirl = this.age * SWIRL_PER_TICK + this.turn;
        this.xd = this.xd * DRAG + Math.cos(swirl) * this.look.swirl;
        this.zd = this.zd * DRAG + Math.sin(swirl) * this.look.swirl;
        this.yd = this.yd * DRAG_UP + this.look.lifts * (1.0D - (double) this.age / this.look.lifetime) - this.look.sinks;
        this.move(level);
        if (this.light == 0 || this.age % LIGHT_TICKS == 0) this.readLight(level);
    }

    private void move(ClientLevel level) {
        double nx = this.x + this.xd, ny = this.y + this.yd, nz = this.z + this.zd;
        double top = top(level, nx, Math.max(ny, this.y), nz);
        if (top - this.y > STEP) {
            this.xd = this.zd = 0.0D;
            nx = this.x;
            nz = this.z;
            top = this.y;
        }
        if (ny >= top) top = top(level, nx, ny, nz);
        if (ny < top) {
            ny = top;
            this.yd = Math.max(0.0D, this.yd);
        }
        this.x = nx;
        this.y = ny;
        this.z = nz;
    }

    /** of what is in the block of the place, or less than the place when nothing is */
    private static double top(ClientLevel level, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        BlockState state = level.getBlockState(pos);
        // rails lie on something, and their boxes follow the curve of the track
        if (state.isAir() || state.getBlock() instanceof BlockLargeRailBase) return Double.NEGATIVE_INFINITY;
        VoxelShape shape = state.getBlock() instanceof SnowLayerBlock ? state.getShape(level, pos) : state.getCollisionShape(level, pos);
        return shape.isEmpty() ? Double.NEGATIVE_INFINITY : pos.getY() + shape.max(Direction.Axis.Y);
    }

    void readLight(ClientLevel level) {
        int now = LevelRenderer.getLightColor(level, BlockPos.containing(this.x, this.y + this.look.from, this.z));
        // inside of a block, where no light is, it is as bright as before
        if (now != 0) this.light = now;
    }

    /** the body of a car is where it is: it is pressed down under the floor or out to the side, or gone */
    void stayOutOf(CarBody body) {
        double half = this.half(1.0F);
        CarBody.Place place = body.place(this.x, this.y + half, this.z);
        if (!body.contains(place)) return;
        double overFloor = place.above() - body.floor(), toSide = CarBody.ASIDE - Math.abs(place.aside());
        boolean fitsBelow = half <= body.floor();
        if ((fitsBelow ? Math.min(overFloor, toSide) : toSide) > PRESSED) {
            this.isGone = true;
        } else if (fitsBelow && overFloor < toSide) {
            this.y -= overFloor;
            this.yd = Math.min(0.0D, this.yd);
        } else {
            double out = Math.copySign(toSide, place.aside());
            this.x += body.right().x * out;
            this.z += body.right().z * out;
        }
    }

    private float part(float partialTick) {
        return Math.min(1.0F, (this.age - 1 + partialTick) / this.look.lifetime);
    }

    /** half its width and height */
    double half(float partialTick) {
        return Mth.lerp(Math.sqrt(Math.max(0.0F, this.part(partialTick))), this.look.from, this.look.to);
    }

    float alpha(float partialTick) {
        float in = Mth.clamp((this.age - 1 + partialTick) / FADE_IN, 0.0F, 1.0F), left = 1.0F - Math.max(0.0F, this.part(partialTick));
        return this.look.alpha * in * Math.min(1.0F, 1.6F * left);
    }

    float roll(float partialTick) {
        return this.turn + this.turning * (this.age + partialTick);
    }
}
