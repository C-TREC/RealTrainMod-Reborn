package tw.com.c_trec.rtmr.rail;

import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.rtm.modelpack.modelset.ModelSetRail;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.render.ModelObject;
import jp.ngt.rtm.render.RailPartsRendererBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.util.Mth;
import tw.com.c_trec.rtmr.modelpack.LazyConstruct;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * What a rail model has where a snow sheet would lie: a closed bed of its own (ballast, a slab), a closed floor in steps
 * (a deck with troughs), nothing or gaps (rails and sleepers alone, a girder) or a surface up at the rail heads (tram
 * track, a crossing), and whether the model brings a roof (a tunnel), which no height map tells.
 * Read from the faces of each group once per model, on a grid across the track; which groups count is asked of
 * the renderer, since pack scripts draw only some of them.
 */
@Environment(EnvType.CLIENT)
public final class RailBed {
    public enum Kind {
        /** a bed a little below the snow sheet: the sheet lies on it */
        CLOSED,
        /** a floor too deep for the sheet, but closed: snow follows its steps ({@link RailDeck}) */
        DECK,
        /** open between the rails, or too deep: a sheet would float */
        OPEN,
        /** paved up to the rail heads: the sheet would be inside the paving */
        PAVED,
        /** under a roof of the model's own: snow does not get to the bed */
        ROOFED
    }

    /** half the width the grid covers: the widest roadbeds of the packs have seven blocks */
    static final float HALF_WIDTH = 3.5F;
    private static final int COLUMNS = 140;
    private static final double COLUMN_WIDTH = 2.0D * HALF_WIDTH / COLUMNS;
    /** along the track: one segment of a rail model, half a metre around its origin */
    static final float HALF_SEGMENT = 0.25F;
    private static final int ROWS = 12;
    /** segments looked at together, so parts drawn in every second or third one count by their share */
    private static final int SEGMENTS = 4;
    /** the stretch the renderer is asked about, and where in it: away from both ends, which have parts of their own */
    private static final int ASKED_LENGTH = 64;
    private static final int ASKED_FIRST = 20;
    /** faces above this are walls, roofs and wires, no part of the bed */
    static final float CEILING = 0.45F;
    /** a bed lower than this below the block's bottom does not carry the sheet */
    private static final float LOWEST_BED = -0.1F;
    /** faces steeper than this (y of the normal) are sides */
    private static final float UPWARD = 0.15F;
    /** sleepers and the like, not the feet of the rails: snow on them stays below the sheet */
    private static final float LOWEST_STANDING = 0.09F;
    static final float HIGHEST_STANDING = 0.1305F;
    private static final float STANDING_UNIT = 0.002F;
    /** coplanar with the sheet still counts as under it */
    private static final float SHEET_MARGIN = 0.0006F;
    /** what is above a train is a roof when it covers this much of the track; wires and beams cover little */
    static final float ROOF_FROM = 2.0F;
    private static final double ROOF_SHARE = 0.5D;
    private static final double PAVED_SHARE = 0.4D;
    private static final double CLOSED_SHARE = 0.75D;
    /**
     * Between the rails a bed is closed all the way. Only there do decks with walkways beside the track (much closed
     * surface, gaps between the sleepers) differ from narrow slabs (less surface, all of it closed).
     */
    private static final double CLOSED_SHARE_BETWEEN = 0.95D;
    private static final int COLUMNS_BETWEEN = halfColumns(1);
    /** the rails of every gauge are within this many columns of the centre */
    private static final int COLUMNS_RAILS = halfColumns(2);
    /** where along a segment a deck is looked at: close enough together to tell sleepers from the longer gaps between them */
    private static final float[] DECK_ROWS = new float[5 * ROWS];
    /** the rows of the grid */
    private static final float[] GRID_ROWS = new float[ROWS];

    static {
        for (int row = 0; row < DECK_ROWS.length; ++row) DECK_ROWS[row] = centre(row, HALF_SEGMENT, DECK_ROWS.length);
        for (int row = 0; row < ROWS; ++row) GRID_ROWS[row] = centre(row, HALF_SEGMENT, ROWS);
    }

    /** {@code deck} with {@link Kind#DECK} only; on ballast a deck counts as open, the snow is the ballast's. {@code profile} is null when no column has a bed */
    public record Answer(Kind kind, RailDeck deck, Profile profile, RailSides sides, RailHeads rails) {
    }

    /** the height of a closed bed across the track, and of the sleepers and what else stands on it below the snow sheet; above the bottom of the rail block */
    static final class Profile {
        private final float[] heights;
        /** by segment and grid cell, as {@link Surface#standing} */
        private final byte[][] standing;

        private Profile(float[] heights, byte[][] standing) {
            this.heights = heights;
            this.standing = standing;
        }

        /**
         * what stands on the bed in the segment of this number, {@code side} to the left of its middle and {@code ahead} of
         * it, or NaN; a high bed itself is no such thing
         */
        float standing(int segment, double side, double ahead) {
            byte[] cells = this.standing[Math.floorMod(segment - ASKED_FIRST, SEGMENTS)];
            int column = column(side);
            int row = Mth.clamp(Mth.floor((ahead + HALF_SEGMENT) / (2.0D * HALF_SEGMENT) * ROWS), 0, ROWS - 1);
            if (cells == null || column < 0 || column >= COLUMNS || cells[row * COLUMNS + column] == 0) return Float.NaN;
            float height = cells[row * COLUMNS + column] * STANDING_UNIT;
            return height <= this.heights[column] + STANDING_UNIT ? Float.NaN : height;
        }

        private static int column(double side) {
            return Mth.floor((side + HALF_WIDTH) / COLUMN_WIDTH);
        }

        /**
         * {@code side} is to the left of the centre; NaN where there is no bed the sheet could lie on. Between two columns
         * it is the higher one, so nothing laid on the shoulder of a bed is in it
         */
        float at(double side) {
            float a = this.height(column(side - COLUMN_WIDTH / 4.0D)), b = this.height(column(side + COLUMN_WIDTH / 4.0D));
            return Float.isNaN(a) || b > a ? b : a;
        }

        private float height(int column) {
            return column < 0 || column >= COLUMNS ? Float.NaN : this.heights[column];
        }
    }

    /** the grid cells of one or more segments that have a surface, those where it is above the sheet and those under a roof */
    private static final class Surface {
        final BitSet bed = new BitSet();
        final BitSet above = new BitSet();
        final BitSet roof = new BitSet();
        /** three corners each: what a deck could be made of */
        final List<float[]> floor = new ArrayList<>();
        /** the height most of the length has below the sheet, by column; NaN where it is not closed */
        final float[] heights = new float[COLUMNS];
        /** what is higher than that but below the sheet, in {@link #STANDING_UNIT}, 0 where nothing is; null when nothing is anywhere */
        byte[] standing;
        final RailSides.Columns columns;
        final List<RailHeads.Head> rails = new ArrayList<>();

        Surface() {
            this(new RailSides.Columns());
        }

        Surface(RailSides.Columns columns) {
            this.columns = columns;
            Arrays.fill(this.heights, Float.NaN);
        }

        void add(Surface other) {
            this.bed.or(other.bed);
            this.above.or(other.above);
            this.roof.or(other.roof);
            this.floor.addAll(other.floor);
            this.columns.add(other.columns);
            this.rails.addAll(other.rails);
            if (other.standing != null && this.standing == null) this.standing = other.standing.clone();
            else if (other.standing != null) {
                for (int i = 0; i < this.standing.length; ++i) this.standing[i] = (byte) Math.max(this.standing[i], other.standing[i]);
            }
            for (int col = 0; col < COLUMNS; ++col) {
                if (!(this.heights[col] >= other.heights[col])) this.heights[col] = Float.isNaN(other.heights[col]) ? this.heights[col] : other.heights[col];
            }
        }

        boolean isEmpty() {
            return this.bed.isEmpty() && this.roof.isEmpty() && this.floor.isEmpty() && this.columns.isEmpty();
        }
    }

    private record Group(String name, Surface surface) {
    }

    /** the groups with a surface on the grid */
    private final List<Group> groups = new ArrayList<>();
    /** a rail on either side: a structure to lay under another rail has none */
    private final boolean hasRails;
    /** what is drawn of them on plain track and on a turnout; null until asked */
    private Drawn plain;
    private Drawn turnout;

    private RailBed(ModelObject model) {
        BitSet above = new BitSet();
        boolean trough = false;
        for (GroupObject group : model.model.getGroupObjects()) {
            Surface surface = rasterize(group);
            if (surface.isEmpty()) continue;
            this.groups.add(new Group(group.name, surface));
            above.or(surface.above);
            trough |= surface.floor.stream().anyMatch(RailDeck::isTrough);
        }
        this.hasRails = hasRails(above);
        // the faces are kept only of the few models that can be a deck
        if (trough) return;
        this.groups.forEach(group -> group.surface.floor.clear());
        this.groups.removeIf(group -> group.surface.isEmpty());
    }

    /** something at the height of the rail heads all along, left and right */
    private static boolean hasRails(BitSet above) {
        for (int row = 0; row < ROWS; ++row) {
            int centre = row * COLUMNS + COLUMNS / 2;
            if (above.get(centre - COLUMNS_RAILS, centre).isEmpty() || above.get(centre, centre + COLUMNS_RAILS).isEmpty()) return false;
        }
        return true;
    }

    // ---- made off the render thread, kept with the model ----

    /** reads the model on this thread */
    public static void read(ModelObject model) {
        model.railBed = new RailBed(model);
    }

    /** the bed of the model, or null while it is still being read (asked for here when nobody did) */
    private static RailBed of(ModelObject model) {
        RailBed bed = model.railBed;
        if (bed == null && !model.railBedRequested) {
            model.railBedRequested = true;
            Util.backgroundExecutor().execute(() -> read(model));
        }
        return bed;
    }

    /** the bed of a rail as it is drawn, sub rails included; null while a model of it is not there or a deck not read yet */
    public static Answer of(TileEntityLargeRailCore core) {
        List<Drawn> parts = new ArrayList<>();
        for (int i = 0; i <= core.subRails.size(); ++i) {
            ResourceStateRail state = i == 0 ? core.getResourceState() : core.subRails.get(i - 1);
            ModelSetRail set = state.getResourceSet();
            if (set == null || set.isDummy() || set.modelObj == null || isStandIn(set)) return null;
            RailBed bed = of(set.modelObj);
            if (bed == null) return null;
            parts.add(bed.drawn(core, i, set.modelObj));
        }
        ResourceStateRail prop = core.getResourceState();
        Together together = parts.get(0).together.computeIfAbsent(parts, all -> new Together(all, prop.getResourceSet().getConfig().ballastWidth));
        if (!together.canBeDeck || RoadbedSnowSheet.hasBallast(prop)) return new Answer(together.kind, null, together.profile, together.sides, together.rails);
        if (!together.deck().isDone()) return null;
        RailDeck deck = together.deck().join();
        return deck == null ? new Answer(together.kind, null, together.profile, together.sides, together.rails) : new Answer(Kind.DECK, deck, null, together.sides, together.rails);
    }

    /** drawn while the model of this name is being built; its model object is empty, which would pass for an open deck */
    private static boolean isStandIn(ModelSetRail set) {
        return LazyConstruct.STAND_IN_NAME.equals(set.getConfig().getName());
    }

    /** the columns to either side of the centre that a roadbed of this many blocks covers */
    private static int halfColumns(int ballastWidth) {
        return Math.round(Math.min(HALF_WIDTH, ballastWidth * 0.5F) / HALF_WIDTH * (COLUMNS / 2));
    }

    private static Kind classify(Surface[] segments, int halfColumns) {
        Cover all = cover(segments, halfColumns);
        Cover between = cover(segments, Math.min(halfColumns, COLUMNS_BETWEEN));
        if (between.roof > ROOF_SHARE * between.cells) return Kind.ROOFED;
        if (all.above > PAVED_SHARE * all.cells) return Kind.PAVED;
        boolean closed = all.isClosed(CLOSED_SHARE) && between.isClosed(CLOSED_SHARE_BETWEEN);
        return closed ? Kind.CLOSED : Kind.OPEN;
    }

    /** grid cells: all, those with a surface, those where it is above the sheet and those under a roof */
    private record Cover(int cells, int bed, int above, int roof) {
        /** the rail heads themselves are above the sheet: the share is of the rest */
        boolean isClosed(double share) {
            return this.bed - this.above > share * (this.cells - this.above);
        }
    }

    private static Cover cover(Surface[] segments, int halfColumns) {
        int cells = 0, bed = 0, above = 0, roof = 0;
        for (Surface segment : segments) {
            for (int row = 0; row < ROWS; ++row) {
                int from = row * COLUMNS + COLUMNS / 2 - halfColumns;
                int to = from + 2 * halfColumns;
                cells += to - from;
                bed += segment.bed.get(from, to).cardinality();
                above += segment.above.get(from, to).cardinality();
                roof += segment.roof.get(from, to).cardinality();
            }
        }
        return new Cover(cells, bed, above, roof);
    }

    // ---- which groups the renderer draws ----

    private static final class Drawn {
        final Surface[] segments;
        final boolean hasRails;
        final List<RailHeads.Head> rails;
        /** what rails of this model are, by it and the models of their sub rails */
        final Map<List<Drawn>, Together> together = new HashMap<>();

        Drawn(Surface[] segments, boolean hasRails, List<RailHeads.Head> rails) {
            this.segments = segments;
            this.hasRails = hasRails;
            this.rails = rails;
        }
    }

    /** the models of one rail and its sub rails */
    private static final class Together {
        final Kind kind;
        final boolean canBeDeck;
        final Profile profile;
        final RailSides sides;
        final RailHeads rails;
        private final float halfWidth;
        /** the faces of each segment a deck is looked for in; dropped once that has begun */
        private List<List<float[]>> floor;
        private CompletableFuture<RailDeck> deck;

        Together(List<Drawn> parts, int ballastWidth) {
            Surface[] segments = new Surface[SEGMENTS];
            for (int s = 0; s < SEGMENTS; ++s) {
                segments[s] = new Surface();
                for (Drawn part : parts) segments[s].add(part.segments[s]);
            }
            this.kind = classify(segments, halfColumns(ballastWidth));
            this.profile = profile(segments);
            this.rails = RailHeads.of(parts.stream().flatMap(part -> part.rails.stream()).toList());
            this.halfWidth = Math.min(HALF_WIDTH, ballastWidth * 0.5F);
            this.sides = RailSides.of(Arrays.stream(segments).map(segment -> segment.columns).toList(), ballastWidth * 0.5F);
            this.floor = Arrays.stream(segments).map(segment -> segment.floor).toList();
            this.canBeDeck = this.kind == Kind.OPEN && parts.stream().anyMatch(part -> part.hasRails) && !this.floor.stream().allMatch(List::isEmpty);
            if (!this.canBeDeck) this.floor = null;
        }

        /** null in it: no deck. It takes some milliseconds, too long for a frame */
        CompletableFuture<RailDeck> deck() {
            if (this.deck == null) {
                List<List<float[]>> segments = this.floor;
                this.deck = CompletableFuture.supplyAsync(() -> RailDeck.of(segments, this.halfWidth, DECK_ROWS), Util.backgroundExecutor());
                this.floor = null;
            }
            return this.deck;
        }
    }

    private Drawn drawn(TileEntityLargeRailCore core, int index, ModelObject model) {
        boolean onTurnout = core.getAllRailMaps().length > 1;
        Drawn known = onTurnout ? this.turnout : this.plain;
        if (known == null) {
            Surface[] segments = this.ask(core, index, model);
            // the rails of a turnout that move are drawn apart from the parts asked about
            Stream<Surface> withRails = onTurnout ? this.groups.stream().map(Group::surface) : Arrays.stream(segments);
            known = new Drawn(segments, this.hasRails, withRails.flatMap(surface -> surface.rails.stream()).toList());
            if (onTurnout) this.turnout = known;
            else this.plain = known;
        }
        return known;
    }

    private Surface[] ask(TileEntityLargeRailCore core, int index, ModelObject model) {
        Surface[] drawn = new Surface[SEGMENTS];
        boolean any = false;
        for (int s = 0; s < SEGMENTS; ++s) {
            drawn[s] = new Surface();
            for (Group group : this.groups) {
                if (model.renderer instanceof RailPartsRendererBase renderer
                        && !renderer.drawsObject(core, index, group.name, ASKED_LENGTH, ASKED_FIRST + s)) continue;
                drawn[s].add(group.surface);
                any = true;
            }
        }
        // scripts that draw their parts themselves answer no for every group
        if (!any) {
            for (Group group : this.groups) {
                for (Surface segment : drawn) segment.add(group.surface);
            }
        }
        return drawn;
    }

    // ---- the grid ----

    private static Surface rasterize(GroupObject group) {
        RailSides.Reader sides = new RailSides.Reader(GRID_ROWS);
        group.forEachTriangle((ax, ay, az, bx, by, bz, cx, cy, cz) -> {
            if (upward(bx - ax, by - ay, bz - az, cx - ax, cy - ay, cz - az) >= UPWARD) sides.add(ax, ay, az, bx, by, bz, cx, cy, cz);
        });
        Surface surface = new Surface(sides.read());
        float[] tops = new float[ROWS * COLUMNS];
        Arrays.fill(tops, Float.NaN);
        RailHeads.Finder rails = new RailHeads.Finder();
        group.forEachTriangle((ax, ay, az, bx, by, bz, cx, cy, cz) -> {
            float up = upward(bx - ax, by - ay, bz - az, cx - ax, cy - ay, cz - az);
            if (Math.abs(up) >= UPWARD) mark(surface, tops, up > 0.0F, ax, ay, az, bx, by, bz, cx, cy, cz);
            if (up >= RailDeck.UPWARD && RailDeck.isPart(ax, ay, bx, by, cx, cy)) surface.floor.add(new float[]{ax, ay, az, bx, by, bz, cx, cy, cz});
            if (up >= UPWARD) rails.add(ax, ay, az, bx, by, bz, cx, cy, cz);
        });
        for (int col = 0; col < COLUMNS; ++col) surface.heights[col] = usual(tops, col, COLUMNS, ROWS);
        surface.standing = standing(tops);
        surface.rails.addAll(rails.heads());
        return surface;
    }

    /** y of the normal of the face spanned by a x b, whose front is where it is counterclockwise */
    private static float upward(float ax, float ay, float az, float bx, float by, float bz) {
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        return length == 0.0F ? 0.0F : ny / length;
    }

    /** the highest of the step that most of the column has, or NaN when it has holes */
    static float usual(float[] tops, int column, int columns, int rows) {
        float[] heights = new float[rows];
        for (int row = 0; row < rows; ++row) heights[row] = tops[row * columns + column];
        // NaN comes last
        Arrays.sort(heights);
        if (Float.isNaN(heights[rows - 1])) return Float.NaN;
        int best = 0;
        float usual = Float.NaN;
        for (int i = 0; i < rows; ++i) {
            int n = 1;
            while (i + n < rows && heights[i + n] - heights[i] <= RailDeck.SAME_STEP) ++n;
            if (n <= best) continue;
            best = n;
            usual = heights[i + n - 1];
        }
        return usual;
    }

    /** null when nothing reaches up from the bed */
    private static byte[] standing(float[] tops) {
        byte[] standing = new byte[tops.length];
        boolean any = false;
        for (int i = 0; i < tops.length; ++i) {
            if (!(tops[i] > LOWEST_STANDING)) continue;
            standing[i] = (byte) Math.round(tops[i] / STANDING_UNIT);
            any = true;
        }
        return any ? standing : null;
    }

    /** the bed of the model where all segments have one, and what stands on it or on ballast; null without either */
    private static Profile profile(Surface[] segments) {
        float[] heights = segments[0].heights.clone();
        boolean any = false;
        for (int col = 0; col < COLUMNS; ++col) {
            for (Surface segment : segments) heights[col] = Math.max(heights[col], segment.heights[col]);
            any |= !Float.isNaN(heights[col]);
        }
        byte[][] standing = Arrays.stream(segments).map(segment -> segment.standing).toArray(byte[][]::new);
        return any || Arrays.stream(standing).anyMatch(Objects::nonNull) ? new Profile(heights, standing) : null;
    }

    private static int cell(float value, float half, int count) {
        return (int) Math.floor((value + half) / (2.0F * half) * count - 0.5F);
    }

    private static float centre(int cell, float half, int count) {
        return (cell + 0.5F) / count * 2.0F * half - half;
    }

    /** of the face with the corners a, b and c at x, z, or NaN beside it */
    static float height(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float x, float z) {
        float d = (bz - cz) * (ax - cx) + (cx - bx) * (az - cz);
        if (Math.abs(d) < 1.0E-9F) return Float.NaN;
        float u = ((bz - cz) * (x - cx) + (cx - bx) * (z - cz)) / d;
        float w = ((cz - az) * (x - cx) + (ax - cx) * (z - cz)) / d;
        if (u < -1.0E-5F || w < -1.0E-5F || u + w > 1.00001F) return Float.NaN;
        return u * ay + w * by + (1.0F - u - w) * cy;
    }

    /** {@code up}: the face is seen from above; a roof counts from either side */
    private static void mark(Surface surface, float[] tops, boolean up, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz) {
        int col0 = Math.max(0, cell(Math.min(ax, Math.min(bx, cx)), HALF_WIDTH, COLUMNS));
        int col1 = Math.min(COLUMNS - 1, cell(Math.max(ax, Math.max(bx, cx)), HALF_WIDTH, COLUMNS) + 1);
        int row0 = Math.max(0, cell(Math.min(az, Math.min(bz, cz)), HALF_SEGMENT, ROWS));
        int row1 = Math.min(ROWS - 1, cell(Math.max(az, Math.max(bz, cz)), HALF_SEGMENT, ROWS) + 1);
        for (int row = row0; row <= row1; ++row) {
            float z = centre(row, HALF_SEGMENT, ROWS);
            for (int col = col0; col <= col1; ++col) {
                float y = height(ax, ay, az, bx, by, bz, cx, cy, cz, centre(col, HALF_WIDTH, COLUMNS), z);
                if (Float.isNaN(y)) continue;
                if (y >= ROOF_FROM) surface.roof.set(row * COLUMNS + col);
                if (!up || y < LOWEST_BED || y >= CEILING) continue;
                surface.bed.set(row * COLUMNS + col);
                int cell = row * COLUMNS + col;
                if (y <= HIGHEST_STANDING && !(tops[cell] >= y)) tops[cell] = y;
                if (y > RoadbedSnowSheet.LOWEST_TOP + SHEET_MARGIN) surface.above.set(row * COLUMNS + col);
            }
        }
    }
}
