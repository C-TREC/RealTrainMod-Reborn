package tw.com.c_trec.rtmr.rail;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import tw.com.c_trec.rtmr.util.FaceHeight;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What a rail model has beside its roadbed blocks that snow lies on: how the bed goes on outwards (the shoulder of the
 * ballast and its slope, the floor of a viaduct, an embankment), and level tops that stand above the bed, as of the girders
 * of a bridge. Models are far wider than their blocks: most ballast has seven blocks, viaducts fourteen, embankments over
 * thirty. With {@code isWholeBed} the ground is all of the bed, what is on the blocks too: models are also narrower than
 * their blocks, or lie to one side of them.
 */
@Environment(EnvType.CLIENT)
record RailSides(List<Ground> ground, List<Top> tops, boolean isWholeBed) {
    static final RailSides NONE = new RailSides(List.of(), List.of(), false);
    /** half the width that is looked at */
    static final float HALF_WIDTH = 16.5F;
    private static final int COLUMNS = 660;
    private static final float COLUMN_WIDTH = 2.0F * HALF_WIDTH / COLUMNS;
    /** the blocks of a roadbed that is not along an axis of the world end up to this far inside its width */
    private static final float JAGGED = 0.8F;
    /** nearer to the centre are the rails, which are no ground */
    private static final float BESIDE_RAILS = 1.3F;
    /** a ground that falls by more than this from one column to the next ends there */
    private static final float DEEPEST_STEP = 0.5F;
    /** the straight pieces of the ground are this near to it; less than the snow is thick */
    private static final float EXACT = 0.008F;
    /** the lowest face that counts, below the foot of the highest embankment */
    private static final float LOWEST = -8.5F;
    private static final float NARROWEST_TOP = 0.15F;
    /** in columns: the ground goes on under what stands on it (a rail) and over a joint */
    private static final int WIDEST_GAP = 6;
    /** of the places along a segment: a part that ends a little before the segment does, where the next one begins, leaves no hole */
    private static final int JOINT = 1;
    /** a bed found on less than this of the width of the blocks is not known well enough to go by */
    private static final float BED_SHARE = 0.6F;

    /** a piece of the bed, straight across the track from {@code x0} (height {@code y0}) to {@code x1}, to the left where x is positive */
    record Ground(float x0, float x1, float y0, float y1) {
    }

    record Top(float x0, float x1, float y) {
    }

    /** heights across the track by column, NaN where there is nothing along the whole stretch; null for a stretch without any */
    private static final class Heights {
        private float[] own;
        /** what goes on into the segments before and after: the half of each that is nearer */
        private float[] before;
        private float[] after;

        void add(Heights other) {
            this.own = higher(this.own, other.own);
            this.before = higher(this.before, other.before);
            this.after = higher(this.after, other.after);
        }

        private static float[] higher(float[] a, float[] b) {
            if (a == null || b == null) return a != null ? a : b;
            float[] higher = a.clone();
            for (int i = 0; i < higher.length; ++i) {
                if (!(higher[i] >= b[i]) && !Float.isNaN(b[i])) higher[i] = b[i];
            }
            return higher;
        }

        boolean isEmpty() {
            return this.own == null && this.before == null && this.after == null;
        }

        /** in every one of the segments, which repeat: what stands in some only (the stiffeners of a girder) does not count */
        static float[] inAll(List<Heights> segments) {
            List<float[]> all = new ArrayList<>();
            for (int i = 0, n = segments.size(); i < n; ++i) {
                // long parts are drawn in every second segment only and reach over the one between
                float[] reaching = lowest(Arrays.asList(segments.get((i + n - 1) % n).after, segments.get((i + 1) % n).before));
                all.add(higher(segments.get(i).own, reaching));
            }
            return lowest(all);
        }

        /** NaN where one of them has nothing */
        private static float[] lowest(List<float[]> all) {
            if (all.contains(null)) return null;
            float[] lowest = all.get(0).clone();
            for (float[] heights : all) {
                // Math.min keeps NaN
                for (int col = 0; col < COLUMNS; ++col) lowest[col] = Math.min(lowest[col], heights[col]);
            }
            return lowest;
        }
    }

    /** what one segment has */
    static final class Columns {
        private final Heights ground = new Heights();
        private final Heights tops = new Heights();

        /** what is drawn together with this in one segment */
        void add(Columns other) {
            this.ground.add(other.ground);
            this.tops.add(other.tops);
        }

        boolean isEmpty() {
            return this.ground.isEmpty() && this.tops.isEmpty();
        }
    }

    /** collects the faces of one group that are seen from above */
    static final class Reader {
        /** where along the track it is looked at: in the segment itself, then in the halves of the ones before and after */
        private final float[] rows;
        private final int own;
        private final float[] ground;
        private final float[] tops;

        /** {@code own}: an even number of places along a segment, in order */
        Reader(float[] own) {
            this.own = own.length;
            this.rows = Arrays.copyOf(own, 2 * own.length);
            for (int i = 0; i < own.length; ++i) {
                boolean before = i >= own.length / 2;
                this.rows[before ? i + own.length / 2 : i + 3 * own.length / 2] = own[i] + 2.0F * (before ? -RailBed.HALF_SEGMENT : RailBed.HALF_SEGMENT);
            }
            this.ground = new float[this.rows.length * COLUMNS];
            this.tops = new float[this.rows.length * COLUMNS];
            Arrays.fill(this.ground, Float.NaN);
            Arrays.fill(this.tops, Float.NaN);
        }

        void add(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
            int first = Math.max(0, column(Math.min(ax, Math.min(bx, cx)))), last = Math.min(COLUMNS - 1, column(Math.max(ax, Math.max(bx, cx))) + 1);
            float z0 = Math.min(az, Math.min(bz, cz)), z1 = Math.max(az, Math.max(bz, cz));
            for (int row = 0; row < this.rows.length; ++row) {
                if (this.rows[row] < z0 || this.rows[row] > z1) continue;
                for (int col = first; col <= last; ++col) {
                    float x = centre(col), y = FaceHeight.at(ax, ay, az, bx, by, bz, cx, cy, cz, x, this.rows[row]);
                    if (!(y >= LOWEST && y < RailBed.ROOF_FROM)) continue;
                    boolean isGround = y <= (Math.abs(x) < BESIDE_RAILS ? RailBed.HIGHEST_STANDING : RailBed.CEILING);
                    if (!isGround && y <= RailBed.CEILING) continue;
                    float[] heights = isGround ? this.ground : this.tops;
                    int cell = row * COLUMNS + col;
                    if (!(heights[cell] >= y)) heights[cell] = y;
                }
            }
        }

        Columns read() {
            Columns columns = new Columns();
            this.read(this.ground, columns.ground);
            this.read(this.tops, columns.tops);
            return columns;
        }

        private void read(float[] cells, Heights heights) {
            int half = this.own / 2;
            heights.own = usual(cells, 0, this.own, JOINT);
            heights.before = usual(cells, this.own, half, 0);
            heights.after = usual(cells, this.own + half, half, 0);
        }

        private static float[] usual(float[] cells, int firstRow, int rows, int holes) {
            float[] part = Arrays.copyOfRange(cells, firstRow * COLUMNS, (firstRow + rows) * COLUMNS), usual = new float[COLUMNS];
            boolean any = false;
            for (int col = 0; col < COLUMNS; ++col) {
                usual[col] = RailBed.usual(part, col, COLUMNS, rows, holes);
                any |= !Float.isNaN(usual[col]);
            }
            return any ? usual : null;
        }
    }

    /** how far to both sides together there is ground beside blocks that go {@code halfWidth} to either side */
    float widthBeside(float halfWidth) {
        float left = halfWidth, right = halfWidth;
        for (Ground piece : this.ground) {
            left = Math.max(left, piece.x1);
            right = Math.max(right, -piece.x0);
        }
        return left + right - 2.0F * halfWidth;
    }

    private static int column(float x) {
        return Mth.floor((x + HALF_WIDTH) / COLUMN_WIDTH - 0.5F);
    }

    private static float centre(int column) {
        return (column + 0.5F) * COLUMN_WIDTH - HALF_WIDTH;
    }

    /** {@code segments}: what is drawn in each, {@code halfWidth}: of the roadbed blocks */
    static RailSides of(List<Columns> segments, float halfWidth) {
        List<Ground> ground = new ArrayList<>();
        float[] heights = Heights.inAll(segments.stream().map(columns -> columns.ground).toList());
        float start = Math.max(0.0F, halfWidth - JAGGED);
        if (heights != null) {
            addGround(heights, column(start), 1, ground);
            addGround(heights, column(-start) + 1, -1, ground);
        }
        return new RailSides(ground, tops(segments), false);
    }

    private static List<Top> tops(List<Columns> segments) {
        List<Top> tops = new ArrayList<>();
        float[] high = Heights.inAll(segments.stream().map(columns -> columns.tops).toList());
        if (high != null) addTops(high, tops);
        return tops;
    }

    /** all of a closed bed that reaches over the blocks, or null when too little of it is found */
    static RailSides ofBed(List<Columns> segments, float halfWidth) {
        float[] heights = Heights.inAll(segments.stream().map(columns -> columns.ground).toList());
        if (heights == null) return null;
        closeGaps(heights);
        int first = column(-halfWidth) + 1, end = column(halfWidth) + 1, found = 0;
        List<Ground> ground = new ArrayList<>();
        for (int from = 0, to; from < COLUMNS; from = to) {
            to = from + 1;
            while (to < COLUMNS && Math.abs(heights[to] - heights[to - 1]) <= DEEPEST_STEP) ++to;
            int onBlocks = Math.min(to, end) - Math.max(from, first);
            if (to - from < 2 || onBlocks <= 0 || highest(heights, Math.max(from, first), Math.min(to, end)) < RailBed.LOWEST_BED) continue;
            split(heights, from, to - 1, ground);
            found += onBlocks;
        }
        return found < BED_SHARE * (end - first) ? null : new RailSides(ground, tops(segments), true);
    }

    private static void closeGaps(float[] heights) {
        for (int col = 1, last = -1; col < COLUMNS; ++col) {
            if (!Float.isNaN(heights[col - 1])) last = col - 1;
            if (Float.isNaN(heights[col]) || last < 0 || last == col - 1 || col - last - 1 > WIDEST_GAP) continue;
            for (int gap = last + 1; gap < col; ++gap) heights[gap] = Mth.lerp((float) (gap - last) / (col - last), heights[last], heights[col]);
        }
    }

    private static float highest(float[] heights, int from, int to) {
        float highest = Float.NEGATIVE_INFINITY;
        for (int col = from; col < to; ++col) highest = Math.max(highest, heights[col]);
        return highest;
    }

    /** from a column outwards, as far as the bed goes on */
    private static void addGround(float[] heights, int first, int step, List<Ground> ground) {
        int end = first;
        while (end >= 0 && end < COLUMNS && !Float.isNaN(heights[end]) && (end == first || heights[end - step] - heights[end] <= DEEPEST_STEP)) end += step;
        if (Math.abs(end - first) > 1) split(heights, first, end - step, ground);
    }

    /** straight pieces between two columns, more of them until each is as near to the ground as {@link #EXACT} */
    private static void split(float[] heights, int from, int to, List<Ground> pieces) {
        int farthest = from;
        float off = EXACT;
        for (int col = Math.min(from, to) + 1; col < Math.max(from, to); ++col) {
            float straight = Mth.lerp((float) (col - from) / (to - from), heights[from], heights[to]), distance = Math.abs(heights[col] - straight);
            if (distance <= off) continue;
            off = distance;
            farthest = col;
        }
        if (farthest != from) {
            split(heights, from, farthest, pieces);
            split(heights, farthest, to, pieces);
        } else if (from < to) {
            pieces.add(new Ground(centre(from), centre(to), heights[from], heights[to]));
        } else {
            pieces.add(new Ground(centre(to), centre(from), heights[to], heights[from]));
        }
    }

    private static void addTops(float[] heights, List<Top> tops) {
        for (int first = 0, end; first < COLUMNS; first = end) {
            end = first + 1;
            if (Float.isNaN(heights[first]) || Math.abs(centre(first)) < BESIDE_RAILS) continue;
            float low = heights[first], high = low;
            while (end < COLUMNS && Math.max(high, heights[end]) - Math.min(low, heights[end]) <= RailDeck.SAME_STEP) {
                low = Math.min(low, heights[end]);
                high = Math.max(high, heights[end++]);
            }
            if (centre(end - 1) - centre(first) >= NARROWEST_TOP) tops.add(new Top(centre(first), centre(end - 1), high));
        }
    }
}
