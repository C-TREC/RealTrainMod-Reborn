package tw.com.c_trec.rtmr.rail;

import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailPosition;
import jp.ngt.rtm.render.RailRenderGeometry;
import jp.ngt.rtm.render.RailRenderGeometryFactory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * One track of a rail as its model is laid along it, in cells of half a segment: frame {@code i} is where cell {@code i}
 * begins, so every odd frame is the origin of a segment, and the first and the last are the ends the model goes on to.
 * Places are relative to the block of the rail core.
 */
@Environment(EnvType.CLIENT)
final class StormSnowTrack {
    /** a wheel is on this track, not on one above or below, when it is no farther from it */
    private static final double SAME_LEVEL = 1.0D;

    /** beside or on the track: how many cells along it, below 0 and above their number beyond its ends, and how far to its left */
    record Place(double cell, double side) {
    }

    final SnowStrips.Section[] frames;
    final int cells;
    /** the rail goes no further at the first or the last frame; within a rail in sections the next core goes on there */
    final boolean endsAtFirst, endsAtLast;
    /** how far one frame is from the next at most, level */
    private final double longestCell;

    private StormSnowTrack(SnowStrips.Section[] frames, boolean endsAtFirst, boolean endsAtLast) {
        this.frames = frames;
        this.cells = frames.length - 1;
        this.endsAtFirst = endsAtFirst;
        this.endsAtLast = endsAtLast;
        double longest = RailBed.HALF_SEGMENT;
        for (int i = 0; i < this.cells; ++i) longest = Math.max(longest, frames[i].origin().subtract(frames[i + 1].origin()).horizontalDistance());
        this.longestCell = longest;
    }

    /** null when nothing of the model is drawn on it */
    static StormSnowTrack of(TileEntityLargeRailCore core, RailMap map) {
        int split = core.getRailRenderMinimumSplit();
        RailRenderGeometry geometry = RailRenderGeometryFactory.createRailRenderGeometry(map, core.getBlockPos().getX(), core.getBlockPos().getZ(), split, core.getRailRenderEndOffset());
        if (!RailRenderGeometryFactory.isRailRenderGeometryValid(geometry, split) || geometry.getPositions().length == 0) return null;
        RailPosition start = core.getRailPositions()[0];
        double y = start.posY - start.blockY - RoadbedSnowLayer.RAIL_HEIGHT;
        float[][] positions = geometry.getPositions();
        int[] indices = geometry.getLogicalIndices();
        int last = positions.length - 1;
        SnowStrips.Section[] frames = new SnowStrips.Section[2 * positions.length + 1];
        for (int i = 0; i <= last; ++i) frames[2 * i + 1] = SnowStrips.Section.of(positions[i], y, indices[i]);
        for (int i = 0; i < last; ++i) frames[2 * i + 2] = between(frames[2 * i + 1], frames[2 * i + 3]);
        frames[0] = frames[1].moved(-RailBed.HALF_SEGMENT);
        frames[2 * last + 2] = frames[2 * last + 1].moved(RailBed.HALF_SEGMENT);
        return new StormSnowTrack(frames, indices[0] == 0, indices[last] == geometry.getLogicalSampleCount() - 1);
    }

    private static SnowStrips.Section between(SnowStrips.Section a, SnowStrips.Section b) {
        return new SnowStrips.Section(a.origin().lerp(b.origin(), 0.5D), a.left().lerp(b.left(), 0.5D).normalize(), a.up().lerp(b.up(), 0.5D).normalize(),
                a.ahead().lerp(b.ahead(), 0.5D).normalize(), (a.along() + b.along()) / 2.0F);
    }

    /** null when the track is more than {@code aside} away, or ends more than {@code beyond} before the place */
    Place place(double x, double y, double z, double aside, double beyond) {
        int nearest = this.nearest(x, z, aside + beyond + this.longestCell);
        if (nearest < 0) return null;
        SnowStrips.Section frame = this.frames[nearest];
        if (Math.abs(y - frame.origin().y) > SAME_LEVEL) return null;
        double side = (x - frame.origin().x) * frame.left().x + (z - frame.origin().z) * frame.left().z, cell = nearest + ahead(frame, x, z) / this.longestCell;
        if (Math.abs(side) > aside || cell < -beyond / this.longestCell || cell > this.cells + beyond / this.longestCell) return null;
        return new Place(cell, side);
    }

    /** the place seen from the frame {@code near} or one close to it, wherever it is */
    Place placeBeside(int near, double x, double z) {
        SnowStrips.Section frame = this.frames[near];
        int nearer = Mth.clamp(near + (int) Math.round(ahead(frame, x, z) / this.longestCell), 0, this.cells);
        frame = this.frames[nearer];
        return new Place(nearer + ahead(frame, x, z) / this.longestCell, (x - frame.origin().x) * frame.left().x + (z - frame.origin().z) * frame.left().z);
    }

    private static double ahead(SnowStrips.Section frame, double x, double z) {
        return ((x - frame.origin().x) * frame.ahead().x + (z - frame.origin().z) * frame.ahead().z) / frame.ahead().horizontalDistanceSqr();
    }

    /** the middle of the cell, at the bottom of the rail block */
    Vec3 middle(int cell) {
        return this.frames[cell].origin().lerp(this.frames[cell + 1].origin(), 0.5D);
    }

    /** of the cells no more than {@code reach} blocks from the place */
    int firstCell(Place place, double reach) {
        return Math.max(0, Mth.floor(place.cell() - this.cellsIn(reach)));
    }

    int lastCell(Place place, double reach) {
        return Math.min(this.cells - 1, Mth.floor(place.cell() + this.cellsIn(reach)));
    }

    /** how many cells long this is */
    double cellsIn(double blocks) {
        return blocks / this.longestCell;
    }

    /** the frame nearest to the place, or -1 when all are farther than {@code within} */
    private int nearest(double x, double z, double within) {
        int nearest = -1;
        double least = within * within;
        for (int i = 0; i < this.frames.length; ) {
            Vec3 at = this.frames[i].origin();
            double distance = Mth.square(x - at.x) + Mth.square(z - at.z);
            if (distance < least) {
                least = distance;
                nearest = i;
            }
            // the rail comes nearer by no more than it is long
            i += Math.max(1, (int) ((Math.sqrt(distance) - within) / this.longestCell));
        }
        return nearest;
    }
}
