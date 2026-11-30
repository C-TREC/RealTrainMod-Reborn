package tw.com.c_trec.rtmr.mcte.world.gen;

import java.util.Arrays;
import java.util.Random;

/**
 * Noise and table trigonometry of the MCTE pictorial generator, producing the same numbers as the 1.12-era generator
 * (so new chunks of converted worlds line up with the old ones).
 * <p>
 * Clean-room implementation: written only from a functional specification of the required behaviour
 * (cleanroom/MCTE_terrain_spec.md) and the public descriptions of the algorithms (Stefan Gustavson's public-domain
 * "Simplex noise demystified" for the 2D simplex function, Ken Perlin's published improved-noise construction for the
 * random-number use of the skipped octave stacks). It contains no Mojang code and was written without looking at any.
 * Every expression keeps the evaluation order and float / double precision the specification prescribes; do not
 * "simplify" the arithmetic, the outputs are compared bit for bit.
 */
public final class LegacyTerrainNoise {
    private LegacyTerrainNoise() {
    }

    // ------------------------------------------------------------------ table trigonometry

    /** 65536 / (2 pi), as a float */
    private static final float TABLE_PER_RADIAN = 10430.378F;
    /** a quarter of the table: cos(v) = sin(v + pi / 2) */
    private static final float TABLE_QUARTER = 16384.0F;
    private static final float[] SINE_TABLE = new float[65536];

    static {
        for (int n = 0; n < SINE_TABLE.length; n++) {
            double angle = (double) n * Math.PI * 2.0D / 65536.0D;
            SINE_TABLE[n] = (float) Math.sin(angle);
        }
    }

    /** sine through the 65536-entry table (index = angle * scale, truncated toward zero, low 16 bits) */
    public static float tableSin(float v) {
        float scaled = v * TABLE_PER_RADIAN;
        return SINE_TABLE[(int) scaled & 0xFFFF];
    }

    /** cosine through the same table, a quarter turn further */
    public static float tableCos(float v) {
        float scaled = v * TABLE_PER_RADIAN;
        float shifted = scaled + TABLE_QUARTER;
        return SINE_TABLE[(int) shifted & 0xFFFF];
    }

    /** floor of a double as an int, through truncation (NaN 0, saturating, the wrap below the int range kept) */
    public static int floorInt(double v) {
        int t = (int) v;
        if (v < (double) t) {
            return t - 1;
        }
        return t;
    }

    // ------------------------------------------------------------------ random use of the unused octave stacks

    /**
     * Draws what constructing one improved-noise octave takes from {@code r}: three coordinate offsets, then the
     * 256 bounded draws of the permutation shuffle (bounds 256 down to 1). The values are not needed.
     */
    public static void consumeImprovedNoise(Random r) {
        for (int axis = 0; axis < 3; axis++) {
            r.nextDouble();
        }
        for (int n = 0; n < 256; n++) {
            r.nextInt(256 - n);
        }
    }

    /** {@link #consumeImprovedNoise} {@code octaves} times */
    public static void consumeOctaveNoise(Random r, int octaves) {
        for (int n = 0; n < octaves; n++) {
            consumeImprovedNoise(r);
        }
    }

    // ------------------------------------------------------------------ 2D simplex noise

    /**
     * One level of 2D simplex noise (Gustavson's algorithm) with a permutation shuffled from a {@link Random} and a
     * random offset that only {@link #addRegion} applies. Immutable after construction.
     */
    public static final class Simplex2D {
        private static final double ROOT3 = Math.sqrt(3.0D);
        /** skew factor (sqrt(3) - 1) / 2 */
        private static final double SKEW = 0.5D * (ROOT3 - 1.0D);
        /** unskew factor (3 - sqrt(3)) / 6 */
        private static final double UNSKEW = (3.0D - ROOT3) / 6.0D;
        /** x and y parts of the twelve cube-edge gradients, in Gustavson's order */
        private static final int[] GRAD_X = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0};
        private static final int[] GRAD_Y = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1};

        private final double offsetA;
        private final double offsetB;
        @SuppressWarnings("unused")
        private final double offsetC; // drawn for the random sequence, never used
        private final int[] perm = new int[512];

        public Simplex2D(Random r) {
            this.offsetA = r.nextDouble() * 256.0D;
            this.offsetB = r.nextDouble() * 256.0D;
            this.offsetC = r.nextDouble() * 256.0D;
            for (int n = 0; n < 256; n++) {
                this.perm[n] = n;
            }
            for (int n = 0; n < 256; n++) {
                int pick = r.nextInt(256 - n) + n;
                int keep = this.perm[n];
                this.perm[n] = this.perm[pick];
                this.perm[pick] = keep;
                this.perm[n + 256] = this.perm[n];
            }
        }

        /** floor variant that is one too low for zero and the negative integers (kept on purpose) */
        private static int lowFloor(double v) {
            return v > 0.0D ? (int) v : (int) v - 1;
        }

        private static double corner(double dx, double dy, int g) {
            double falloff = 0.5D - dx * dx - dy * dy;
            if (falloff < 0.0D) {
                return 0.0D;
            }
            double sq = falloff * falloff;
            double dot = (double) GRAD_X[g] * dx + (double) GRAD_Y[g] * dy;
            return sq * sq * dot;
        }

        /** the noise value at (x, y), without the offsets */
        public double sample(double x, double y) {
            double skewed = (x + y) * SKEW;
            int ci = lowFloor(x + skewed);
            int cj = lowFloor(y + skewed);
            double unskew = (double) (ci + cj) * UNSKEW;
            double originX = (double) ci - unskew;
            double originY = (double) cj - unskew;
            double dx0 = x - originX;
            double dy0 = y - originY;

            int stepI;
            int stepJ;
            if (dx0 > dy0) {
                stepI = 1;
                stepJ = 0;
            } else {
                stepI = 0;
                stepJ = 1;
            }

            double dx1 = dx0 - (double) stepI + UNSKEW;
            double dy1 = dy0 - (double) stepJ + UNSKEW;
            double dx2 = dx0 - 1.0D + 2.0D * UNSKEW;
            double dy2 = dy0 - 1.0D + 2.0D * UNSKEW;

            int pi = ci & 255;
            int pj = cj & 255;
            int[] p = this.perm;
            int grad0 = p[pi + p[pj]] % 12;
            int grad1 = p[pi + stepI + p[pj + stepJ]] % 12;
            int grad2 = p[pi + 1 + p[pj + 1]] % 12;

            double c0 = corner(dx0, dy0, grad0);
            double c1 = corner(dx1, dy1, grad1);
            double c2 = corner(dx2, dy2, grad2);
            return 70.0D * (c0 + c1 + c2);
        }

        /**
         * Adds {@code amp} times the noise over an na x nb grid to {@code out}: element {@code j * na + i} gets
         * the point ((a0 + i) * sa + offset a, (b0 + j) * sb + offset b).
         */
        public void addRegion(double[] out, double a0, double b0, int na, int nb, double sa, double sb, double amp) {
            int at = 0;
            for (int j = 0; j < nb; j++) {
                double pb = (b0 + (double) j) * sb + this.offsetB;
                for (int i = 0; i < na; i++) {
                    double pa = (a0 + (double) i) * sa + this.offsetA;
                    double v = this.sample(pa, pb);
                    out[at] = out[at] + v * amp;
                    at++;
                }
            }
        }
    }

    // ------------------------------------------------------------------ octave sum

    /** several {@link Simplex2D} levels summed (the generator's "perlin" stack). Immutable after construction. */
    public static final class SimplexOctaves {
        private final Simplex2D[] levels;

        public SimplexOctaves(Random r, int count) {
            this.levels = new Simplex2D[count];
            for (int n = 0; n < count; n++) {
                this.levels[n] = new Simplex2D(r);
            }
        }

        /** level k sampled at (x, z) * 2^-k, divided by 2^-k, summed */
        public double sample(double x, double z) {
            double total = 0.0D;
            double freq = 1.0D;
            for (Simplex2D level : this.levels) {
                total = total + level.sample(x * freq, z * freq) / freq;
                freq = freq / 2.0D;
            }
            return total;
        }

        /** {@link #region(double[], double, double, int, int, double, double, double, double)} with persistence 0.5 */
        public double[] region(double[] out, double a0, double b0, int na, int nb, double sa, double sb, double lacunarity) {
            return this.region(out, a0, b0, na, nb, sa, sb, lacunarity, 0.5D);
        }

        /**
         * The levels over an na x nb grid (index {@code j * na + i}). {@code out} is reused (cleared over its whole
         * length) when it is long enough. Level frequencies are scaled by both running products (lacunarity and
         * persistence) and the amplitude is 0.55 divided by the persistence product, as the old generator did.
         */
        public double[] region(double[] out, double a0, double b0, int na, int nb, double sa, double sb, double lacunarity, double persistence) {
            double[] buf;
            if (out != null && out.length >= na * nb) {
                Arrays.fill(out, 0.0D);
                buf = out;
            } else {
                buf = new double[na * nb];
            }
            double pers = 1.0D;
            double lac = 1.0D;
            for (Simplex2D level : this.levels) {
                level.addRegion(buf, a0, b0, na, nb, sa * lac * pers, sb * lac * pers, 0.55D / pers);
                lac = lac * lacunarity;
                pers = pers * persistence;
            }
            return buf;
        }
    }

    /** the biome temperature variation noise: one level seeded with 1234 */
    public static final SimplexOctaves BIOME_TEMPERATURE_NOISE = new SimplexOctaves(new Random(1234L), 1);
}
