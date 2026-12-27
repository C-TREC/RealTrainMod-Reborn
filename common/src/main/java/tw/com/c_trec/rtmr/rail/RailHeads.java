package tw.com.c_trec.rtmr.rail;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.util.FaceHeight;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Where across the track a rail model has its rail heads, read from its faces: every gauge there is, dual gauge and guard
 * rails too. Heights are above the bottom of the rail block, x is to the left of the track.
 */
@Environment(EnvType.CLIENT)
record RailHeads(List<Head> heads) {
    /** what trains of all packs run on is a quarter of a block high; a model can be a little off */
    private static final float LOWEST = 0.18F, HIGHEST = 0.34F;
    /** no running rail is farther from the centre; a conductor rail is */
    private static final float REACH = 1.0F;
    private static final float COLUMN = 0.005F;
    private static final int COLUMNS = Math.round(2.0F * REACH / COLUMN), ROWS = 8;
    /** a rail goes all along the model; what holds it does not */
    private static final int ROWS_OF_RAIL = 6;
    /** the rounded edges of a head are lower than its middle by up to this */
    private static final float ROUNDING = 0.015F;
    private static final float NARROWEST = 0.02F, WIDEST = 0.16F;
    /** guard rails can be higher than the running rails by about this */
    private static final float SAME_HEIGHT = 0.05F;
    /** two finds closer than this are one rail, drawn by two groups */
    private static final float SAME_RAIL = 0.02F;

    record Head(float x0, float x1, float top) {
        float middle() {
            return (this.x0 + this.x1) / 2.0F;
        }

        float halfWidth() {
            return (this.x1 - this.x0) / 2.0F;
        }
    }

    /** the rails among what the groups of a model have at that height */
    static RailHeads of(List<Head> found) {
        float highest = (float) found.stream().mapToDouble(Head::top).max().orElse(0.0D);
        List<Head> heads = new ArrayList<>();
        found.stream().filter(head -> head.top >= highest - SAME_HEIGHT).sorted(Comparator.comparingDouble(Head::middle)).forEach(head -> {
            if (heads.isEmpty() || head.x0 > heads.get(heads.size() - 1).x1 - SAME_RAIL) heads.add(head);
        });
        return new RailHeads(heads);
    }

    /** looks for rails in the faces of one group */
    static final class Finder {
        /** the highest face over each cell of a fine grid across the track, null while nothing reaches it */
        private float[] tops;

        /** {@code a}, {@code b}, {@code c}: the corners of a face that is seen from above */
        void add(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
            float x0 = Math.min(ax, Math.min(bx, cx)), x1 = Math.max(ax, Math.max(bx, cx));
            if (Math.max(ay, Math.max(by, cy)) < LOWEST || Math.min(ay, Math.min(by, cy)) > HIGHEST || x0 > REACH || x1 < -REACH) return;
            if (this.tops == null) {
                this.tops = new float[ROWS * COLUMNS];
                Arrays.fill(this.tops, Float.NaN);
            }
            int first = Math.max(0, (int) ((x0 + REACH) / COLUMN) - 1), last = Math.min(COLUMNS - 1, (int) ((x1 + REACH) / COLUMN) + 1);
            for (int row = 0; row < ROWS; ++row) {
                float z = ((row + 0.5F) / ROWS * 2.0F - 1.0F) * RailBed.HALF_SEGMENT;
                for (int column = first; column <= last; ++column) {
                    float y = FaceHeight.at(ax, ay, az, bx, by, bz, cx, cy, cz, x(column) + COLUMN / 2.0F, z);
                    int cell = row * COLUMNS + column;
                    if (y >= LOWEST && y <= HIGHEST && !(this.tops[cell] >= y)) this.tops[cell] = y;
                }
            }
        }

        List<Head> heads() {
            List<Head> heads = new ArrayList<>();
            if (this.tops == null) return heads;
            for (int column = 0, end; column < COLUMNS; column = end) {
                end = column + 1;
                if (Float.isNaN(this.height(column))) continue;
                while (end < COLUMNS && !Float.isNaN(this.height(end))) ++end;
                Head head = this.head(column, end);
                if (head.x1 - head.x0 >= NARROWEST && head.x1 - head.x0 <= WIDEST) heads.add(head);
            }
            return heads;
        }

        /** the upper part of the columns from {@code first} to before {@code end} */
        private Head head(int first, int end) {
            float top = LOWEST;
            for (int column = first; column < end; ++column) top = Math.max(top, this.height(column));
            while (this.height(first) < top - ROUNDING) ++first;
            while (this.height(end - 1) < top - ROUNDING) --end;
            return new Head(x(first), x(end), top);
        }

        /** NaN where nothing goes all along */
        private float height(int column) {
            float top = Float.NaN;
            int rows = 0;
            for (int row = 0; row < ROWS; ++row) {
                float y = this.tops[row * COLUMNS + column];
                if (Float.isNaN(y)) continue;
                ++rows;
                if (!(top >= y)) top = y;
            }
            return rows >= ROWS_OF_RAIL ? top : Float.NaN;
        }

        private static float x(int column) {
            return column * COLUMN - REACH;
        }
    }
}
