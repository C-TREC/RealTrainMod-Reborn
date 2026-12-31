package tw.com.c_trec.rtmr.rail;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;

import java.util.Map;

/** the snow on the roadbed of one rail core of the client's level ({@link RoadbedSnow}) */
public final class RoadbedSnowState {
    enum Bed {
        /** the models that tell are not there yet */
        UNKNOWN,
        CARRIES_SNOW,
        /** none by the model: the snow of a track that meets it thins out before it */
        CARRIES_NONE,
        /** none, and no border for others: the disc of a turntable, ballast that is snow itself */
        NO_ROADBED
    }

    Bed bed = Bed.UNKNOWN;
    /** what snow would lie on when the model is a deck, null when it would be a sheet; the last one known while the bed is unknown */
    RailDeck deck;
    /** the same of the snow in the compiled roadbed */
    RailDeck compiledDeck;
    /** what the bed of the model is, for snow that thins out on it; the last one known while the bed is unknown */
    RailBed.Profile profile;
    RailBed.Profile compiledProfile;
    /** what of the model lies beside the rail's blocks; the last one known while the bed is unknown */
    RailSides sides;
    RailSides compiledSides;
    /** the rail heads of the model, for the snow of storms on them ({@link StormSnow}); the last ones known while the bed is unknown */
    RailHeads rails;
    /** the rail blocks and the snow near them as they were found last */
    SnowCover.Found known = SnowCover.Found.none();
    /** the rail blocks that have snow in the compiled roadbed (BlockPos#asLong) */
    LongOpenHashSet snowy = new LongOpenHashSet();
    /** the other rails whose blocks the compiled snow meets on its way, with what their beds were then */
    final Map<TileEntityLargeRailCore, Bed> others = new Reference2ObjectOpenHashMap<>();
    /** where snow thins out in the compiled roadbed */
    SnowFade fade = SnowFade.none();
    /** the smallest box around the rail's blocks */
    int minX, minZ, maxX, maxZ;
    /** the rail's blocks */
    int blocks;
    /** what the compile that is due costs, in blocks without a fade */
    int cost;
    /** which compile of all roadbeds made the snow in the list, for what is kept of the drawn list */
    public int compile;
    // ticks of RoadbedSnow
    int drawnAt;
    /** the ground near it changed last */
    int changedAt;
    /** the compiled snow is found wrong since */
    int outdatedAt;

    boolean hasSnow() {
        return !this.snowy.isEmpty() || !this.fade.isEmpty();
    }

    public boolean isSnowy(long pos) {
        return this.snowy.contains(pos);
    }
}
