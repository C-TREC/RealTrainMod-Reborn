package tw.com.c_trec.rtmr.rail;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.util.FaceHeight;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The floor of a rail model that is closed but lies in steps, a concrete deck with raised slabs and troughs, as strips
 * across the track that are the same all along it. The height of a strip is the one most of its length has, so what
 * stands on the floor here and there (sleepers, pads, fastenings) and the rails are no part of it. The strips end where
 * the faces of the model do. Heights are above the bottom of the rail block, x is to the left of the track.
 */
@Environment(EnvType.CLIENT)
record RailDeck(List<Strip> strips) {
    /** a floor between these heights carries snow: deeper is a girder, higher leaves no room below the top of the rail foot */
    private static final float LOWEST = -0.45F;
    private static final float HIGHEST = 0.115F;
    /** something higher than the floor that covers it over more than this width (a cable duct, a walkway) is the surface there */
    private static final float WIDEST_RAIL = 0.5F;
    /** sleepers and what holds the rails end nearer to the centre than this: beside it such a surface carries snow too */
    private static final float BESIDE_TRACK = 1.3F;
    /** a floor without anything below this is no deck but a bed */
    private static final float TROUGH = -0.1F;
    /** faces steeper than this (y of the normal) are sides, chamfers are not */
    static final float UPWARD = 0.5F;
    /** faces within this height are one step: chamfers, and the tilt that keeps overlapping segments from flickering */
    static final float SAME_STEP = 0.03F;
    private static final float NARROWEST = 0.002F;
    /** where two faces of the model do not quite meet */
    private static final float WIDEST_GAP = 0.05F;
    private static final float INSET = 0.0025F;
    /** the sides of the snow go into the floor by this */
    private static final float SUNK = 0.01F;
    private static final double CLOSED_SHARE = 0.95D;

    /** {@code y}: the highest of the floor, {@code foot}: where a side of the snow on it ends; open where the floor goes on lower or not at all */
    record Strip(float x0, float x1, float y, float foot, boolean openAt0, boolean openAt1) {
    }

    private record Step(float low, float high) {
        Step with(Step other) {
            return new Step(Math.min(this.low, other.low), Math.max(this.high, other.high));
        }

        boolean isLevel() {
            return this.high - this.low <= SAME_STEP;
        }
    }

    /** {@code covered}: under something higher along most of the length */
    private record Column(float x0, float x1, Step step, boolean covered) {
    }

    /** the face (its three corners) can be part of a deck's floor or of what lies on it */
    static boolean isPart(float ax, float ay, float bx, float by, float cx, float cy) {
        return Math.max(ay, Math.max(by, cy)) >= LOWEST && Math.min(ay, Math.min(by, cy)) <= RailBed.CEILING
                && Math.max(ax, Math.max(bx, cx)) >= -RailBed.HALF_WIDTH && Math.min(ax, Math.min(bx, cx)) <= RailBed.HALF_WIDTH;
    }

    static boolean isTrough(float[] face) {
        return Math.max(face[1], Math.max(face[4], face[7])) < TROUGH;
    }

    /**
     * the deck made of {@code segments}, the faces drawn in each ({@link #isPart}, x y z of the corners), or null when
     * they do not close it over {@code halfWidth} to either side; {@code rows}: where along a segment it is looked at
     */
    static RailDeck of(List<List<float[]>> segments, float halfWidth, float[] rows) {
        List<Column> floor = columns(segments, rows);
        double closed = 0.0D;
        for (Column c : around(steps(uncovered(floor, List.of())))) closed += Math.max(0.0F, Math.min(halfWidth, c.x1) - Math.max(-halfWidth, c.x0));
        if (closed < CLOSED_SHARE * 2.0D * halfWidth) return null;
        // what lies on the floor beside the track gets snow, but makes no deck of a floor that is none
        List<Column> columns = around(steps(uncovered(floor, raised(floor, segments, rows))));
        List<Strip> strips = new ArrayList<>();
        for (int i = 0; i < columns.size(); ++i) {
            Column c = columns.get(i);
            boolean openAt0 = i == 0 || columns.get(i - 1).step.high < c.step.high;
            boolean openAt1 = i == columns.size() - 1 || columns.get(i + 1).step.high < c.step.high;
            strips.add(new Strip(c.x0, c.x1, c.step.high, c.step.low - SUNK, openAt0, openAt1));
        }
        return new RailDeck(strips);
    }

    /** between all neighbouring corners of the faces, where there is a level floor */
    private static List<Column> columns(List<List<float[]>> segments, float[] rows) {
        float[] edges = edges(segments);
        List<Column> columns = new ArrayList<>();
        for (int i = 0; i + 1 < edges.length; ++i) {
            float x0 = edges[i], x1 = edges[i + 1], inset = Math.min(INSET, (x1 - x0) * 0.25F);
            List<List<float[]>> here = between(segments, x0, x1);
            Step step0 = step(here, rows, x0 + inset, LOWEST, HIGHEST), step1 = step0 == null ? null : step(here, rows, x1 - inset, LOWEST, HIGHEST);
            if (step1 == null) continue;
            Step step = step0.with(step1);
            if (step.isLevel()) columns.add(new Column(x0, x1, step, isCovered(here, rows, (x0 + x1) / 2.0F)));
        }
        return columns;
    }

    private static List<List<float[]>> between(List<List<float[]>> segments, float x0, float x1) {
        return segments.stream().map(faces -> faces.stream().filter(face -> minX(face) < x1 && maxX(face) > x0).toList()).toList();
    }

    /** the closed surfaces that cover the floor beside the track */
    private static List<Column> raised(List<Column> floor, List<List<float[]>> segments, float[] rows) {
        List<Column> raised = new ArrayList<>();
        for (Column c : floor) {
            if (!c.covered || c.x0 < BESIDE_TRACK && c.x1 > -BESIDE_TRACK) continue;
            Step step = step(between(segments, c.x0, c.x1), rows, (c.x0 + c.x1) / 2.0F, HIGHEST, RailBed.CEILING);
            if (step != null && step.isLevel()) raised.add(new Column(c.x0, c.x1, step, false));
        }
        return raised;
    }

    private static float[] edges(List<List<float[]>> segments) {
        float[] all = new float[3 * segments.stream().mapToInt(List::size).sum()];
        int n = 0;
        for (List<float[]> faces : segments) {
            for (float[] face : faces) {
                for (int i = 0; i < 9; i += 3) all[n++] = Math.max(-RailBed.HALF_WIDTH, Math.min(RailBed.HALF_WIDTH, face[i]));
            }
        }
        Arrays.sort(all);
        int kept = 0;
        for (float x : all) {
            if (kept == 0 || x - all[kept - 1] >= NARROWEST) all[kept++] = x;
        }
        return Arrays.copyOf(all, kept);
    }

    /** the step between the two heights that most of the length has at x, or null when there are holes */
    private static Step step(List<List<float[]>> segments, float[] rows, float x, float lowest, float highest) {
        float[] tops = new float[segments.size() * rows.length];
        int n = 0;
        for (List<float[]> faces : segments) {
            for (float z : rows) {
                float top = Float.NEGATIVE_INFINITY;
                for (float[] face : faces) {
                    float y = height(face, x, z);
                    if (y >= lowest && y <= highest && y > top) top = y;
                }
                if (top >= lowest) tops[n++] = top;
            }
        }
        if (n < CLOSED_SHARE * tops.length) return null;
        Arrays.sort(tops, 0, n);
        int best = 0, low = 0, high = 0;
        for (int i = 0, j = 0; j < n; ++j) {
            while (tops[j] - tops[i] > SAME_STEP) ++i;
            if (j - i + 1 <= best) continue;
            best = j - i + 1;
            low = i;
            high = j;
        }
        return new Step(tops[low], tops[high]);
    }

    private static boolean isCovered(List<List<float[]>> segments, float[] rows, float x) {
        int covered = 0;
        for (List<float[]> faces : segments) {
            for (float z : rows) {
                for (float[] face : faces) {
                    float y = height(face, x, z);
                    if (!(y > HIGHEST && y <= RailBed.CEILING)) continue;
                    ++covered;
                    break;
                }
            }
        }
        return covered > segments.size() * rows.length / 2;
    }

    /** the columns, those under something wide replaced by what {@code raised} has there */
    private static List<Column> uncovered(List<Column> columns, List<Column> raised) {
        List<Column> kept = new ArrayList<>();
        for (int i = 0, end; i < columns.size(); i = end) {
            end = i + 1;
            while (end < columns.size() && columns.get(end).covered == columns.get(i).covered) ++end;
            float x0 = columns.get(i).x0, x1 = columns.get(end - 1).x1;
            if (!columns.get(i).covered || x1 - x0 <= WIDEST_RAIL) kept.addAll(columns.subList(i, end));
            else raised.stream().filter(c -> c.x0 >= x0 && c.x1 <= x1).forEach(kept::add);
        }
        return kept;
    }

    private static float minX(float[] face) {
        return Math.min(face[0], Math.min(face[3], face[6]));
    }

    private static float maxX(float[] face) {
        return Math.max(face[0], Math.max(face[3], face[6]));
    }

    private static float height(float[] face, float x, float z) {
        if (x < minX(face) || x > maxX(face)) return Float.NaN;
        return FaceHeight.at(face[0], face[1], face[2], face[3], face[4], face[5], face[6], face[7], face[8], x, z);
    }

    /** neighbouring columns of one height as one */
    private static List<Column> steps(List<Column> columns) {
        List<Column> steps = new ArrayList<>();
        for (Column c : columns) {
            Column last = steps.isEmpty() ? null : steps.get(steps.size() - 1);
            Step both = last == null ? null : last.step.with(c.step);
            if (both != null && c.x0 - last.x1 <= NARROWEST && both.isLevel()) steps.set(steps.size() - 1, new Column(last.x0, c.x1, both, false));
            else steps.add(c);
        }
        return steps;
    }

    /** the columns that hang together with the one in the middle of the track: what lies beyond a gap is another structure */
    private static List<Column> around(List<Column> columns) {
        int middle = -1;
        for (int i = 0; i < columns.size(); ++i) {
            if (columns.get(i).x0 <= WIDEST_GAP && columns.get(i).x1 >= -WIDEST_GAP) middle = i;
        }
        if (middle < 0) return List.of();
        int first = middle, last = middle;
        while (first > 0 && columns.get(first).x0 - columns.get(first - 1).x1 <= WIDEST_GAP) --first;
        while (last < columns.size() - 1 && columns.get(last + 1).x0 - columns.get(last).x1 <= WIDEST_GAP) ++last;
        return columns.subList(first, last + 1);
    }
}
