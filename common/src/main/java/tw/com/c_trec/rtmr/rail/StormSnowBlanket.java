package tw.com.c_trec.rtmr.rail;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * The snow a storm lays over one track: for each cell of the track ({@link StormSnowTrack}) since when it rises there and
 * when wheels cut their grooves into it last. Times are of {@link StormSnow#clock}, which stands still between storms.
 */
@Environment(EnvType.CLIENT)
final class StormSnowBlanket {
    enum Look {
        /** no snow of the storm */
        NONE,
        /** no train passed, the snow is still rising */
        RISING,
        /** smooth and as deep as it gets */
        DEEP,
        /** the rails are bare in their grooves */
        BARE,
        /** the grooves fill up */
        FILLING
    }

    /** in place of a light: the roadbed has no snow there, or none falls */
    static final int NO_SNOW = -1;
    /** in ticks of storm: about two minutes until the snow is deep, and until grooves are gone */
    private static final int RISE_STEP = 220, FILL_STEP = 330;
    /** snow does not lie evenly: patches of a block are behind others by up to three times this, less than a step */
    private static final int RISE_LATE = 55, FILL_LATE = 100;
    private static final int LATEST = 3;
    /** so long ago that nobody can tell */
    static final int LONG_AGO = Integer.MIN_VALUE / 2;
    /** a wheel that stands still takes the snow away again after this time */
    private static final int AGAIN = 20;

    final StormSnowTrack track;
    final StormSnowShape shape;
    /** by cell; ahead of the clock where the snow is still to come */
    private final int[] risesFrom;
    private final int[] passedAt;
    /** 0 to {@link #LATEST}, the same at the same place, so that rails that join have the same snow there */
    private final int[] lateness;
    /** by cell: the light of the snow there, or {@link #NO_SNOW} */
    private int[] light;
    /** by frame and point of the shape: how much of the snow lies there beside a bare roadbed, 0 to 1; null for a frame that has all of it */
    private float[][] cover;

    /** {@code at}: the rail core */
    StormSnowBlanket(StormSnowTrack track, StormSnowShape shape, BlockPos at) {
        this.track = track;
        this.shape = shape;
        this.risesFrom = new int[track.cells];
        this.passedAt = new int[track.cells];
        this.lateness = new int[track.cells];
        this.light = new int[track.cells];
        this.cover = new float[track.cells + 1][];
        Arrays.fill(this.passedAt, LONG_AGO);
        Arrays.fill(this.light, NO_SNOW);
        for (int cell = 0; cell < track.cells; ++cell) {
            Vec3 middle = track.middle(cell);
            this.lateness[cell] = (int) (Mth.getSeed(at.getX() + Mth.floor(middle.x), 0, at.getZ() + Mth.floor(middle.z)) >> 8) & LATEST;
        }
    }

    int cells() {
        return this.light.length;
    }

    boolean hasSnow(int cell) {
        return this.light[cell] != NO_SNOW;
    }

    int light(int cell) {
        return this.light[cell];
    }

    /** null when nothing beside the frame is bare */
    float[] cover(int frame) {
        return this.cover[frame];
    }

    /** the roadbed as it is now; {@code risesFrom}: on cells that had no snow before */
    void setRoadbed(int[] light, float[][] cover, int risesFrom) {
        for (int cell = 0; cell < light.length; ++cell) {
            if (light[cell] != NO_SNOW && !this.hasSnow(cell)) this.risesFrom[cell] = risesFrom;
        }
        this.light = light;
        this.cover = cover;
    }

    /** keeps what the same track had before its roadbed was read anew */
    void goOnFrom(StormSnowBlanket before) {
        this.light = before.light;
        System.arraycopy(before.risesFrom, 0, this.risesFrom, 0, this.risesFrom.length);
        System.arraycopy(before.passedAt, 0, this.passedAt, 0, this.passedAt.length);
    }

    // ---- wheels ----

    /** wheels are on the cell; true when its list shows more snow than there is now */
    boolean pass(int cell, int clock) {
        if (clock - this.passedAt[cell] < AGAIN) return false;
        boolean isNew = this.risen(cell, clock) > 0 && this.filled(cell, clock) > 0;
        this.passedAt[cell] = clock;
        return isNew;
    }

    /** a car stands over the cell: bare rails get no more snow, but no wheel took away what they have */
    void shelter(int cell, int clock) {
        if (this.filled(cell, clock) == 0) this.passedAt[cell] = clock;
    }

    // ---- how much there is ----

    /** 0 to {@link StormSnowShape#RISEN} */
    int risen(int cell, int clock) {
        if (!this.hasSnow(cell)) return 0;
        return Mth.clamp(Math.floorDiv(clock - this.risesFrom[cell] - this.lateness[cell] * RISE_LATE, RISE_STEP), 0, StormSnowShape.RISEN);
    }

    /** 0 to {@link StormSnowShape#FILLED} */
    int filled(int cell, int clock) {
        return Mth.clamp((clock - this.passedAt[cell] - this.lateness[cell] * FILL_LATE) / FILL_STEP, 0, StormSnowShape.FILLED);
    }

    Look look(int cell, int clock) {
        int risen = this.risen(cell, clock), filled = this.filled(cell, clock);
        if (risen == 0) return Look.NONE;
        if (filled == 0) return Look.BARE;
        if (filled < StormSnowShape.FILLED) return Look.FILLING;
        return risen < StormSnowShape.RISEN ? Look.RISING : Look.DEEP;
    }

    /** the time from which on one of the cells from {@code first} to {@code last} has more snow */
    int nextChange(int first, int last, int clock) {
        int next = Integer.MAX_VALUE;
        for (int cell = first; cell <= last; ++cell) {
            if (!this.hasSnow(cell)) continue;
            int risen = this.risen(cell, clock), filled = this.filled(cell, clock);
            if (risen < StormSnowShape.RISEN) next = Math.min(next, this.risesFrom[cell] + this.lateness[cell] * RISE_LATE + (risen + 1) * RISE_STEP);
            if (filled < StormSnowShape.FILLED) next = Math.min(next, this.passedAt[cell] + this.lateness[cell] * FILL_LATE + (filled + 1) * FILL_STEP);
        }
        return next;
    }

    /** a groove is open in one of the cells */
    boolean hasGroove(int first, int last, int clock) {
        for (int cell = first; cell <= last; ++cell) {
            if (this.risen(cell, clock) > 0 && this.filled(cell, clock) < StormSnowShape.FILLED) return true;
        }
        return false;
    }
}
