package tw.com.c_trec.rtmr.rail;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where the snow of one track lies over the rails of another one, of a turnout, a crossing or a track close beside it: the
 * grooves of the other are the ones to be seen, so this snow is a little lower than they are. {@code offset} leads from the
 * core of the one to that of the other; {@code nearest}: by frame of the one the frame of the other beside it, or -1;
 * {@code first} and {@code last}: the cells of the other it is about.
 */
@Environment(EnvType.CLIENT)
record StormSnowCrossing(StormSnowBlanket other, Vec3 offset, int[] nearest, int first, int last) {
    /** a wheel that is not over the middle of the track still counts */
    private static final int MARGIN = 2;
    /** as much wider than the groove of the other: what the points of the snow miss of it, and at most for tracks that part slowly */
    private static final float WIDER = 0.04F;
    private static final float LOWER = 0.015F;
    /** less is not worth finer faces */
    private static final float LEAST = 0.002F;

    /** null when the two are apart */
    static StormSnowCrossing of(StormSnowBlanket one, StormSnowBlanket other, Vec3 offset) {
        SnowStrips.Section[] frames = one.track.frames;
        double reach = one.shape.width() + other.shape.grooves();
        int[] nearest = new int[frames.length];
        int first = Integer.MAX_VALUE, last = -1;
        for (int i = 0; i < frames.length; ++i) {
            Vec3 at = frames[i].origin().add(offset);
            StormSnowTrack.Place place = other.track.place(at.x, at.y, at.z, reach, reach);
            nearest[i] = -1;
            if (place == null) continue;
            nearest[i] = Mth.clamp((int) Math.round(place.cell()), 0, other.track.cells);
            int along = Mth.ceil(other.track.cellsIn(reach));
            first = Math.min(first, nearest[i] - along);
            last = Math.max(last, nearest[i] + along);
        }
        return last < 0 ? null : new StormSnowCrossing(other, offset, nearest, Math.max(0, first), Math.min(other.cells() - 1, last));
    }

    boolean isAbout(StormSnowBlanket blanket, int firstCell, int lastCell) {
        return blanket == this.other && lastCell >= this.first - MARGIN && firstCell <= this.last + MARGIN;
    }

    boolean hasGroove(int clock) {
        return this.other.hasGroove(this.first, this.last, clock);
    }

    /** the heights at the frame, where they need to be lower a copy of them */
    float[] lower(StormSnowBlanket one, int frame, float[] heights, int clock) {
        if (this.nearest[frame] < 0) return heights;
        SnowStrips.Section here = one.track.frames[frame];
        float[] lowered = heights;
        for (int i = 0; i < heights.length; ++i) {
            float height = this.height(here, one.shape.xs[i], this.nearest[frame], clock);
            if (Float.isNaN(height) || height > heights[i] - LEAST) continue;
            if (lowered == heights) lowered = heights.clone();
            lowered[i] = height;
        }
        return lowered;
    }

    /** a little under the snow in the groove of the other, or NaN beside it; above the one's own rail block */
    private float height(SnowStrips.Section here, float x, int near, int clock) {
        Vec3 at = here.at(x, 0.0F).add(this.offset);
        StormSnowTrack.Place place = this.other.track.placeBeside(near, at.x, at.z);
        if (place.cell() < 0.0D || place.cell() >= this.other.cells()) return Float.NaN;
        int cell = (int) place.cell();
        int risen = this.other.risen(cell, clock), filled = this.other.filled(cell, clock);
        // the groove is open up to the end of a cell and closes in the next one
        if (cell > 0) filled = Math.min(filled, this.other.filled(cell - 1, clock));
        if (cell + 1 < this.other.cells()) filled = Math.min(filled, this.other.filled(cell + 1, clock));
        if (risen == 0 || filled == StormSnowShape.FILLED) return Float.NaN;
        SnowStrips.Section before = this.other.track.frames[cell], after = this.other.track.frames[cell + 1];
        float side = (float) place.side(), apart = Math.min(Math.abs(side - x), Math.abs(side + x));
        double turned = Math.abs(here.left().dot(before.ahead()));
        float wider = Math.min(WIDER, apart) + (float) (turned * RailBed.HALF_SEGMENT / 2.0D);
        float snow = this.other.shape.inGroove(side, risen, filled, wider);
        if (Float.isNaN(snow)) return Float.NaN;
        double y = Mth.lerp(place.cell() - cell, before.at(side, snow).y, after.at(side, snow).y);
        return (float) (y - at.y) - Math.min(LOWER, wider);
    }
}
