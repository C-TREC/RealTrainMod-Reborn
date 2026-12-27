package tw.com.c_trec.rtmr.train.weather;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.train.CarsByChunk;
import tw.com.c_trec.rtmr.train.standing.CarPose;

import java.util.ArrayList;
import java.util.List;

/**
 * Takes the quads of rain and snow on their way to the buffer and leaves out what is below the roofs of cars. A buffer
 * itself, as that is what the game draws its weather with; it never holds anything, all goes on to the one it stands for.
 * The quads are parallelograms of one colour and light, seen from the camera, as those of the game and of Particle Rain are.
 */
@Environment(EnvType.CLIENT)
public final class ShelteredQuads extends BufferBuilder {
    /** a quad is cut in strips this wide; a very wide one in so many */
    private static final double STRIP = 0.125D;
    private static final int MOST_STRIPS = 48;
    /** of a strip: cuts that differ by less are one, and no smaller piece is drawn */
    private static final double SMALLEST = 1.0E-4D;
    private static final ShelteredQuads INSTANCE = new ShelteredQuads();

    /** a roof and the quad as its car sees it: a corner, the way to the next one and the way to the last one */
    private record Below(TrainShelter.Car car, CarRoof roof, Vec3 corner, Vec3 toNext, Vec3 toLast) {
        boolean isPossible() {
            return this.lowest(this.corner.y, this.toNext.y, this.toLast.y) < this.roof.top()
                    && this.isWithin(this.corner.x, this.toNext.x, this.toLast.x, this.roof.halfWidth())
                    && this.isWithin(this.corner.z, this.toNext.z, this.toLast.z, this.roof.halfLength());
        }

        private double lowest(double start, double a, double b) {
            return start + Math.min(0.0D, a) + Math.min(0.0D, b);
        }

        private boolean isWithin(double start, double a, double b, double half) {
            return this.lowest(start, a, b) < half && start + Math.max(0.0D, a) + Math.max(0.0D, b) > -half;
        }
    }

    private BufferBuilder builder;
    private VertexConsumer target;
    private CarsByChunk<TrainShelter.Car> cars;
    private boolean isWider;
    private double eyeX, eyeY, eyeZ;

    private final double[] x = new double[4], y = new double[4], z = new double[4];
    private final float[] u = new float[4], v = new float[4];
    private int corners, red, green, blue, alpha, blockLight, skyLight;
    private final List<Below> below = new ArrayList<>();
    private final DryStretches[] lines = new DryStretches[MOST_STRIPS + 1];
    private DryStretches strip = new DryStretches(), next = new DryStretches();

    private ShelteredQuads() {
        super(1);
        for (int i = 0; i < this.lines.length; ++i) this.lines[i] = new DryStretches();
    }

    /** the buffer for the rain and snow of the game, seen from {@code eye}: this one when cars are near, else {@code builder} */
    public static BufferBuilder weather(BufferBuilder builder, double eyeX, double eyeY, double eyeZ, float partialTick) {
        CarsByChunk<TrainShelter.Car> cars = TrainShelter.cars(partialTick);
        if (cars.isEmpty()) return builder;
        INSTANCE.builder = builder;
        INSTANCE.stand(builder, cars, eyeX, eyeY, eyeZ);
        // shader packs let the rain wave, by up to a block at the height of a ceiling, and that is seen from inside
        INSTANCE.isWider = IrisCompat.isShaderPackInUse() && TrainShelter.isDry(eyeX, eyeY, eyeZ, partialTick);
        return INSTANCE;
    }

    /** as {@link #weather} for a particle, which shader packs do not move */
    public static VertexConsumer particle(VertexConsumer target, Vec3 eye, float partialTick) {
        CarsByChunk<TrainShelter.Car> cars = TrainShelter.cars(partialTick);
        if (cars.isEmpty()) return target;
        INSTANCE.stand(target, cars, eye.x, eye.y, eye.z);
        INSTANCE.isWider = false;
        return INSTANCE;
    }

    private void stand(VertexConsumer target, CarsByChunk<TrainShelter.Car> cars, double eyeX, double eyeY, double eyeZ) {
        this.target = target;
        this.cars = cars;
        this.eyeX = eyeX;
        this.eyeY = eyeY;
        this.eyeZ = eyeZ;
        this.corners = 0;
    }

    // ---- as a buffer ----

    @Override
    public void begin(VertexFormat.Mode mode, VertexFormat format) {
        this.builder.begin(mode, format);
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        this.x[this.corners] = x;
        this.y[this.corners] = y;
        this.z[this.corners] = z;
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        this.u[this.corners] = u;
        this.v[this.corners] = v;
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.alpha = alpha;
        return this;
    }

    @Override
    public VertexConsumer uv2(int blockLight, int skyLight) {
        this.blockLight = blockLight;
        this.skyLight = skyLight;
        return this;
    }

    @Override
    public void endVertex() {
        if (++this.corners < 4) return;
        this.corners = 0;
        this.findRoofs();
        if (this.below.isEmpty()) this.writeWhole();
        else this.cut();
    }

    private void write(double x, double y, double z, float u, float v) {
        this.target.vertex(x, y, z).uv(u, v).color(this.red, this.green, this.blue, this.alpha).uv2(this.blockLight, this.skyLight).endVertex();
    }

    private void writeWhole() {
        for (int i = 0; i < 4; ++i) this.write(this.x[i], this.y[i], this.z[i], this.u[i], this.v[i]);
    }

    /** a part of the quad: {@code a} from the first corner to the next, {@code b} from the first to the last */
    private void writePart(double a, double b) {
        float toNext = (float) a, toLast = (float) b;
        this.write(this.x[0] + a * (this.x[1] - this.x[0]) + b * (this.x[3] - this.x[0]), this.y[0] + a * (this.y[1] - this.y[0]) + b * (this.y[3] - this.y[0]),
                this.z[0] + a * (this.z[1] - this.z[0]) + b * (this.z[3] - this.z[0]),
                this.u[0] + toNext * (this.u[1] - this.u[0]) + toLast * (this.u[3] - this.u[0]), this.v[0] + toNext * (this.v[1] - this.v[0]) + toLast * (this.v[3] - this.v[0]));
    }

    // ---- the cut ----

    /** the roofs the quad may be under; the game's quad in the column of the camera has no numbers for corners and is under none */
    private void findRoofs() {
        this.below.clear();
        double x0 = Math.min(Math.min(this.x[0], this.x[1]), Math.min(this.x[2], this.x[3])) + this.eyeX, x1 = Math.max(Math.max(this.x[0], this.x[1]), Math.max(this.x[2], this.x[3])) + this.eyeX;
        double z0 = Math.min(Math.min(this.z[0], this.z[1]), Math.min(this.z[2], this.z[3])) + this.eyeZ, z1 = Math.max(Math.max(this.z[0], this.z[1]), Math.max(this.z[2], this.z[3])) + this.eyeZ;
        if (Double.isNaN(x0 + z0)) return;
        int firstZ = Mth.floor(z0) >> 4, lastX = Mth.floor(x1) >> 4, lastZ = Mth.floor(z1) >> 4;
        for (int cx = Mth.floor(x0) >> 4; cx <= lastX; ++cx) {
            for (int cz = firstZ; cz <= lastZ; ++cz) {
                for (TrainShelter.Car car : this.cars.ofChunk(cx, cz)) this.findRoof(car);
            }
        }
    }

    private void findRoof(TrainShelter.Car car) {
        for (Below known : this.below) {
            // a car is listed in several chunks
            if (known.car == car) return;
        }
        CarPose pose = car.pose();
        Below below = new Below(car, this.isWider ? car.roof().wider() : car.roof(), pose.toLocal(this.x[0] + this.eyeX, this.y[0] + this.eyeY, this.z[0] + this.eyeZ),
                pose.dirToLocal(this.x[1] - this.x[0], this.y[1] - this.y[0], this.z[1] - this.z[0]),
                pose.dirToLocal(this.x[3] - this.x[0], this.y[3] - this.y[0], this.z[3] - this.z[0]));
        if (below.isPossible()) this.below.add(below);
    }

    /** strips go up and down, so the edge of a roof cuts them at one place */
    private void cut() {
        boolean isUpToLast = Math.abs(this.y[3] - this.y[0]) >= Math.abs(this.y[1] - this.y[0]);
        int side = isUpToLast ? 1 : 3;
        int strips = Mth.clamp((int) Math.ceil(Math.sqrt(Mth.square(this.x[side] - this.x[0]) + Mth.square(this.y[side] - this.y[0]) + Mth.square(this.z[side] - this.z[0])) / STRIP - SMALLEST), 1, MOST_STRIPS);
        boolean isDry = false;
        for (int i = 0; i <= strips; ++i) {
            DryStretches line = this.lines[i];
            line.clear();
            for (Below below : this.below) {
                Vec3 aside = isUpToLast ? below.toNext : below.toLast, along = isUpToLast ? below.toLast : below.toNext;
                double part = (double) i / strips;
                below.roof.addDry(below.corner.x + part * aside.x, below.corner.y + part * aside.y, below.corner.z + part * aside.z, along.x, along.y, along.z, line);
            }
            isDry |= line.count() > 0;
        }
        if (!isDry) {
            this.writeWhole();
            return;
        }
        int first = 0;
        this.takeStrip(0, this.strip);
        for (int i = 1; i <= strips; ++i) {
            if (i < strips) {
                this.takeStrip(i, this.next);
                if (this.next.isLike(this.strip, SMALLEST)) continue;
            }
            this.writeWet((double) first / strips, (double) i / strips, isUpToLast);
            first = i;
            DryStretches done = this.strip;
            this.strip = this.next;
            this.next = done;
        }
    }

    /** a strip is dry where one of its sides is, so nothing but a sliver at a corner of a car reaches in between */
    private void takeStrip(int i, DryStretches strip) {
        strip.clear();
        strip.addAll(this.lines[i]);
        strip.addAll(this.lines[i + 1]);
    }

    /** what the roofs leave of the strips between {@code from} and {@code to} */
    private void writeWet(double from, double to, boolean isUpToLast) {
        double start = 0.0D;
        for (int i = 0; i <= this.strip.count(); ++i) {
            double end = i < this.strip.count() ? this.strip.from(i) : 1.0D;
            if (end - start > SMALLEST) {
                // the corners in the order of the quad
                if (isUpToLast) {
                    this.writePart(from, start);
                    this.writePart(to, start);
                    this.writePart(to, end);
                    this.writePart(from, end);
                } else {
                    this.writePart(start, from);
                    this.writePart(end, from);
                    this.writePart(end, to);
                    this.writePart(start, to);
                }
            }
            if (i < this.strip.count()) start = this.strip.to(i);
        }
    }
}
