package tw.com.c_trec.rtmr.rail;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.stream.LongStream;

/**
 * Which cells of one block of the world have snow where snow thins out, and how thick it is there. A cell is as large as
 * two texture pixels. Each has a rank, fixed by its place in the world, and is white while its rank is below the share
 * of snow there: with less snow or a smaller distance cells only go.
 */
@Environment(EnvType.CLIENT)
final class SnowPattern {
    /** along one side of a block */
    static final int CELLS = 8;
    static final byte BARE = -1;
    /** sloping from the full snow down to the first level */
    static final byte RAMP = 0;
    /** the ramp ends after this part of the distance, and in this many blocks at most */
    private static final double RAMP_PART = 1.0D / 3.0D;
    private static final double LONGEST_RAMP = 1.0D;
    /** how thick the snow lies, from the border to the end */
    static final float[] LEVELS = {0.02F, 0.015F, 0.01F, 0.006F};

    /** the ranks repeat after this many cells */
    private static final int SIZE = 128;
    private static final float[] RANKS = ranks();

    /** {@link #BARE}, {@link #RAMP} or 1 and up for the levels, by x + z * CELLS */
    private final byte[] kinds = new byte[CELLS * CELLS];
    /** at the corners of the cells, by x + z * (CELLS + 1): 0 in the full snow, 1 at the end of the ramp */
    private final float[] ramp = new float[(CELLS + 1) * (CELLS + 1)];
    private boolean empty = true;

    /** how white the ground is at a place under open sky, NaN where something shelters it */
    interface Open {
        double at(float x, float z);
    }

    /** {@code away}: from the snow, {@code part}: of the way from full snow to none */
    record Place(double away, double part) {
    }

    /** the places of a block, in it beside its own corner; asked for at the middles and corners of the cells only */
    interface Places {
        Place at(float x, float z);
    }

    /** the places of the column x, z; {@code near} is what of a fade can count there */
    static final class Near implements Places {
        private static final int STEPS = 2 * CELLS;

        private final double[] sources;
        private final double[] partly;
        private final int[] whiteness;
        private final double[] bare;
        private final int distance;
        private final Open open;
        private final Place[] known = new Place[(STEPS + 1) * (STEPS + 1)];

        Near(int x, int z, SnowFade near, int distance, Open open) {
            this.sources = corners(near.sources(), x, z);
            this.partly = corners(near.partly().keySet(), x, z);
            this.whiteness = near.partly().keySet().longStream().mapToInt(near.partly()::get).toArray();
            this.bare = corners(near.bare(), x, z);
            this.distance = distance;
            this.open = open;
        }

        @Override
        public Place at(float x, float z) {
            int index = Math.round(x * STEPS) + Math.round(z * STEPS) * (STEPS + 1);
            if (this.known[index] == null) this.known[index] = this.find(x, z);
            return this.known[index];
        }

        private Place find(float x, float z) {
            double away = away(x, z, this.sources), share = this.open.at(x, z);
            if (Double.isNaN(share)) share = Math.max(1.0D - away / this.distance, reaching(x, z, this.partly, this.whiteness, this.distance));
            return new Place(away, 1.0D - share * Math.min(1.0D, away(x, z, this.bare) / this.distance));
        }
    }

    /** the column x, z */
    SnowPattern(int x, int z, int distance, Places places) {
        double rampEnd = Math.min(LONGEST_RAMP, distance * RAMP_PART);
        for (int j = 0; j < CELLS; ++j) {
            for (int i = 0; i < CELLS; ++i) {
                Place place = places.at((i + 0.5F) / CELLS, (j + 0.5F) / CELLS);
                boolean white = RANKS[(x * CELLS + i & SIZE - 1) + (z * CELLS + j & SIZE - 1) * SIZE] < 1.0D - place.part;
                this.kinds[i + j * CELLS] = !white ? BARE : place.away < rampEnd ? RAMP : (byte) (1 + (int) (place.part * LEVELS.length));
                this.empty &= !white;
            }
        }
        for (int j = 0; j <= CELLS && !this.empty; ++j) {
            for (int i = 0; i <= CELLS; ++i) {
                this.ramp[i + j * (CELLS + 1)] = (float) Math.min(1.0D, places.at((float) i / CELLS, (float) j / CELLS).away / rampEnd);
            }
        }
    }

    private static double[] corners(LongSet blocks, int x, int z) {
        return blocks.longStream().flatMap(block -> LongStream.of(BlockPos.getX(block) - x, BlockPos.getZ(block) - z)).asDoubleStream().toArray();
    }

    /** the largest share that is left of the snow on blocks that are partly white themselves */
    private static double reaching(float x, float z, double[] corners, int[] whiteness, int distance) {
        double share = 0.0D;
        for (int i = 0; i < whiteness.length; ++i) {
            double partX = Mth.clamp(x - corners[2 * i], 0.0D, 1.0D), partZ = Mth.clamp(z - corners[2 * i + 1], 0.0D, 1.0D);
            double left = 1.0D - Math.sqrt(Mth.lengthSquared(x - corners[2 * i] - partX, z - corners[2 * i + 1] - partZ)) / distance;
            if (left > share) share = Math.max(share, left * SnowCover.whiteness(whiteness[i], partX, partZ));
        }
        return share;
    }

    /** from the nearest of the blocks at {@code corners} (x and z of each) */
    private static double away(float x, float z, double[] corners) {
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < corners.length; i += 2) {
            double dx = x - Mth.clamp(x, corners[i], corners[i] + 1.0D), dz = z - Mth.clamp(z, corners[i + 1], corners[i + 1] + 1.0D);
            nearest = Math.min(nearest, dx * dx + dz * dz);
        }
        return Math.sqrt(nearest);
    }

    boolean isEmpty() {
        return this.empty;
    }

    byte kind(int i, int j) {
        return this.kinds[i + j * CELLS];
    }

    float ramp(int i, int j) {
        return this.ramp[i + j * (CELLS + 1)];
    }

    // ---- the ranks ----

    /** blotches of about a block, half a block and a quarter of one, roughened; as many cells of each rank */
    private static float[] ranks() {
        SplittableRandom random = new SplittableRandom(7L);
        double[] sum = new double[SIZE * SIZE];
        addBlotches(sum, CELLS, 0.4D, random);
        addBlotches(sum, CELLS / 2, 0.8D, random);
        addBlotches(sum, CELLS / 4, 0.8D, random);
        for (int i = 0; i < sum.length; ++i) sum[i] += 0.35D * random.nextDouble();
        double[] sorted = sum.clone();
        Arrays.sort(sorted);
        float[] ranks = new float[sum.length];
        for (int i = 0; i < ranks.length; ++i) ranks[i] = (float) Arrays.binarySearch(sorted, sum[i]) / ranks.length;
        return ranks;
    }

    private static void addBlotches(double[] sum, int period, double weight, SplittableRandom random) {
        int n = SIZE / period;
        double[] grid = random.doubles((long) n * n).toArray();
        for (int z = 0; z < SIZE; ++z) {
            for (int x = 0; x < SIZE; ++x) {
                int i = x / period, j = z / period, i1 = (i + 1) % n, j1 = (j + 1) % n;
                double partX = Mth.smoothstep((double) (x % period) / period), partZ = Mth.smoothstep((double) (z % period) / period);
                sum[x + z * SIZE] += weight * Mth.lerp2(partX, partZ, grid[i + j * n], grid[i1 + j * n], grid[i + j1 * n], grid[i1 + j1 * n]);
            }
        }
    }
}
