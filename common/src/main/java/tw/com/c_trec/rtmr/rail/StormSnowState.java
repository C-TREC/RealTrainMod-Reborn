package tw.com.c_trec.rtmr.rail;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.GLObject;
import jp.ngt.ngtlib.renderer.IRenderer;
import jp.ngt.rtm.rail.RenderRailBlock;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/** the snow of storms on the roadbed of one rail core of the client's level ({@link StormSnow}), with the display list it is drawn from */
public final class StormSnowState {
    /** rails of cores that lie over each other have their snow apart by this, in so many layers */
    private static final float APART = 0.001F;
    private static final int LAYERS = 7;
    /** wheels and the snow itself reach over the end of a chunk by less than this */
    private static final int REACH = 4;
    /** towards a bare roadbed the snow gets lower over this length, and is gone so far before it */
    private static final float BARE_SLOPE = 1.6F, BESIDE_BARE = 0.5F;
    /** what of the bare roadbed can be so near, in blocks */
    private static final int NEAR_BARE = 3;
    /** so far beyond the end of a track is the rail that goes on there */
    private static final double BEYOND = 0.3D;
    /** wheels run on a track that is turned from their way by less than about 45 degrees, others they only cross */
    private static final double SAME_WAY = 0.7D;

    /** whether snow of another rail goes on at the ends of a track */
    record Ends(boolean goesOnAtFirst, boolean goesOnAtLast) {
    }

    /** wheels at a place in the level, {@code reach} blocks ahead and back of it; {@code way}: which way they roll, or its opposite */
    record Wheels(Vec3 at, Vec3 way, double reach) {
    }

    final TileEntityLargeRailCore core;
    /** its roadbed gets snow within a while from here on: what lay there before it was first seen, no new snow */
    private final int newUntil;
    /** by track */
    List<StormSnowBlanket> blankets = List.of();
    /** the same for the snow in the list */
    private List<Ends> ends = List.of();
    /** by track; null until asked for */
    private List<List<StormSnowCrossing>> crossings;
    /** the chunks a wheel on the rail can be in */
    LongSet chunks = LongSet.of();
    /** the roadbed was compiled since it was read last */
    boolean isOutdated = true;
    /** to be compiled when it is drawn next */
    boolean isDue;
    /** the last compile had something to draw */
    private boolean isEmpty = true;
    GLObject list;
    /** which compile of all is in the list, for what is kept of the drawn list */
    int compile;
    /** the storm clock at which the list shows too little snow */
    int nextChange = Integer.MAX_VALUE;
    // ticks of StormSnow
    int compiledAt;
    int drawnAt;

    StormSnowState(TileEntityLargeRailCore core, int newUntil) {
        this.core = core;
        this.newUntil = newUntil;
    }

    int cells() {
        return this.blankets.stream().mapToInt(StormSnowBlanket::cells).sum();
    }

    boolean isEmpty() {
        return this.isEmpty;
    }

    /** the core goes, or its lists do; what is known of its snow stays */
    public void freeList() {
        GLHelper.deleteGLList(this.list);
        this.list = null;
    }

    // ---- the roadbed ----

    /** reads the rails and where the roadbed has snow */
    void read(ClientLevel level, int clock, boolean isStorm, boolean terrainLight) {
        this.isOutdated = false;
        List<StormSnowBlanket> before = this.blankets;
        this.blankets = this.readTracks();
        boolean sameTracks = before.size() == this.blankets.size();
        for (int i = 0; sameTracks && i < before.size(); ++i) sameTracks = before.get(i).cells() == this.blankets.get(i).cells();
        for (int i = 0; sameTracks && i < before.size(); ++i) this.blankets.get(i).goOnFrom(before.get(i));
        Long2IntOpenHashMap lights = this.lights(level, terrainLight ? LegacyGL.TERRAIN_LIGHT : 0);
        LongSet bare = new LongOpenHashSet();
        for (Long2IntMap.Entry entry : lights.long2IntEntrySet()) {
            if (entry.getIntValue() == StormSnowBlanket.NO_SNOW) bare.add(entry.getLongKey());
        }
        int risesFrom = isStorm && clock < this.newUntil ? StormSnowBlanket.LONG_AGO : clock;
        for (StormSnowBlanket blanket : this.blankets) blanket.setRoadbed(this.lightAlong(blanket, lights), this.coverAlong(blanket, bare), risesFrom);
        this.chunks = this.readChunks();
        this.forgetCrossings();
    }

    private List<StormSnowBlanket> readTracks() {
        RoadbedSnowState roadbed = this.core.roadbedSnow;
        RailMap[] maps = this.core.getAllRailMaps();
        List<StormSnowBlanket> blankets = new ArrayList<>();
        if (roadbed == null || roadbed.snowy.isEmpty() || roadbed.rails == null || roadbed.rails.heads().isEmpty() || maps == null) return blankets;
        float halfWidth = this.core.getResourceState().getConfigSet().getConfig().ballastWidth * 0.5F;
        StormSnowShape shape = roadbed.deck != null ? StormSnowShape.onDeck(roadbed.rails, roadbed.deck)
                : StormSnowShape.onSheet(roadbed.rails, roadbed.sides, halfWidth, RoadbedSnowSheet.top(this.core.getResourceState()));
        for (RailMap map : maps) {
            StormSnowTrack track = StormSnowTrack.of(this.core, map);
            if (track != null) blankets.add(new StormSnowBlanket(track, shape, this.core.getBlockPos()));
        }
        return blankets;
    }

    /** the light of the rail's own blocks that have snow and get more in a storm, {@link StormSnowBlanket#NO_SNOW} for its others, by column */
    private Long2IntOpenHashMap lights(ClientLevel level, int flag) {
        Long2IntOpenHashMap lights = new Long2IntOpenHashMap();
        if (this.blankets.isEmpty()) return lights;
        for (RailMap map : this.core.getAllRailMaps()) {
            for (int[] p : map.getExistingRailBlockList(this.core.getResourceState(), false)) {
                BlockPos pos = new BlockPos(p[0], p[1], p[2]);
                if (!(level.getBlockEntity(pos) instanceof TileEntityLargeRailBase tile) || RenderRailBlock.owner(this.core, tile, level) != RenderRailBlock.BlockOwner.OWN) continue;
                boolean isSnowy = this.core.roadbedSnow.isSnowy(pos.asLong()) && level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.SNOW;
                lights.put(ChunkPos.asLong(p[0], p[2]), isSnowy ? LevelRenderer.getLightColor(level, pos) | flag : StormSnowBlanket.NO_SNOW);
            }
        }
        return lights;
    }

    /** by cell; where the track lies on blocks of another core it is as on its own block before */
    private int[] lightAlong(StormSnowBlanket blanket, Long2IntOpenHashMap lights) {
        int[] light = new int[blanket.cells()];
        int first = -1;
        for (int cell = 0; cell < light.length; ++cell) {
            SnowStrips.Section frame = blanket.track.frames[cell];
            long column = this.column(blanket.track.middle(cell));
            boolean isOwn = lights.containsKey(column);
            if (first < 0 && isOwn) first = cell;
            light[cell] = isOwn ? lights.get(column) : cell == 0 ? StormSnowBlanket.NO_SNOW : light[cell - 1];
            // under the edge of a roof one side can have snow
            for (int side = -1; side <= 1 && isOwn && light[cell] == StormSnowBlanket.NO_SNOW; side += 2) {
                light[cell] = lights.getOrDefault(this.column(frame.at(side, 0.0F)), StormSnowBlanket.NO_SNOW);
            }
        }
        if (first > 0) Arrays.fill(light, 0, first, light[first]);
        return light;
    }

    private long column(Vec3 at) {
        return ChunkPos.asLong(Mth.floor(at.x) + this.core.getBlockPos().getX(), Mth.floor(at.z) + this.core.getBlockPos().getZ());
    }

    /** by frame and point how much of the snow lies there next to the bare columns of the roadbed, null for frames away from them */
    private float[][] coverAlong(StormSnowBlanket blanket, LongSet bare) {
        float[][] cover = new float[blanket.track.frames.length][];
        if (bare.isEmpty()) return cover;
        float[] xs = blanket.shape.xs;
        for (int frame = 0; frame < cover.length; ++frame) {
            float[] here = new float[xs.length];
            boolean isWhole = true;
            for (int i = 0; i < xs.length; ++i) {
                here[i] = StormSnowShape.smooth((this.toBare(blanket.track.frames[frame].at(xs[i], 0.0F), bare) - BESIDE_BARE) / BARE_SLOPE);
                isWhole &= here[i] == 1.0F;
            }
            if (!isWhole) cover[frame] = here;
        }
        return cover;
    }

    /** how far the place is from the nearest of the columns, {@link #NEAR_BARE} when none is near */
    private float toBare(Vec3 at, LongSet bare) {
        double x = at.x + this.core.getBlockPos().getX(), z = at.z + this.core.getBlockPos().getZ(), least = NEAR_BARE * NEAR_BARE;
        for (int dx = -NEAR_BARE; dx <= NEAR_BARE; ++dx) {
            for (int dz = -NEAR_BARE; dz <= NEAR_BARE; ++dz) {
                int blockX = Mth.floor(x) + dx, blockZ = Mth.floor(z) + dz;
                if (!bare.contains(ChunkPos.asLong(blockX, blockZ))) continue;
                least = Math.min(least, Mth.square(x - Mth.clamp(x, blockX, blockX + 1.0D)) + Mth.square(z - Mth.clamp(z, blockZ, blockZ + 1.0D)));
            }
        }
        return (float) Math.sqrt(least);
    }

    private LongSet readChunks() {
        LongSet chunks = new LongOpenHashSet();
        for (StormSnowBlanket blanket : this.blankets) {
            for (SnowStrips.Section frame : blanket.track.frames) {
                int x = this.core.getBlockPos().getX() + Mth.floor(frame.origin().x), z = this.core.getBlockPos().getZ() + Mth.floor(frame.origin().z);
                for (int dx = -REACH; dx <= REACH; dx += 2 * REACH) {
                    for (int dz = -REACH; dz <= REACH; dz += 2 * REACH) chunks.add(ChunkPos.asLong(x + dx >> 4, z + dz >> 4));
                }
            }
        }
        return chunks;
    }

    // ---- other tracks ----

    /** another rail near this one came, went or was read anew */
    void forgetCrossings() {
        this.crossings = null;
    }

    boolean hasCrossings() {
        return this.crossings != null && this.crossings.stream().anyMatch(list -> !list.isEmpty());
    }

    /** by track the others whose rails its snow lies over, of this core and of {@code near} */
    private List<List<StormSnowCrossing>> crossings(Collection<StormSnowState> near) {
        if (this.crossings != null) return this.crossings;
        this.crossings = new ArrayList<>();
        for (StormSnowBlanket blanket : this.blankets) {
            List<StormSnowCrossing> found = new ArrayList<>();
            for (StormSnowState state : near) {
                BlockPos from = this.core.getBlockPos(), to = state.core.getBlockPos();
                Vec3 offset = new Vec3(from.getX() - to.getX(), from.getY() - to.getY(), from.getZ() - to.getZ());
                for (StormSnowBlanket other : state.blankets) {
                    StormSnowCrossing crossing = other == blanket ? null : StormSnowCrossing.of(blanket, other, offset);
                    if (crossing != null) found.add(crossing);
                }
            }
            this.crossings.add(found);
        }
        return this.crossings;
    }

    private List<Ends> readEnds() {
        return this.blankets.stream().map(blanket -> new Ends(!blanket.track.endsAtFirst || this.goesOn(blanket.track, 0, -BEYOND),
                !blanket.track.endsAtLast || this.goesOn(blanket.track, blanket.track.cells, BEYOND))).toList();
    }

    /** {@code ahead} of the frame lies the snow of another rail */
    private boolean goesOn(StormSnowTrack track, int frame, double ahead) {
        SnowStrips.Section end = track.frames[frame];
        Vec3 at = end.origin().add(end.ahead().scale(ahead)).add(Vec3.atLowerCornerOf(this.core.getBlockPos()));
        for (int dy = -1; dy <= 1; ++dy) {
            BlockPos pos = BlockPos.containing(at).above(dy);
            if (!(this.core.getLevel().getBlockEntity(pos) instanceof TileEntityLargeRailBase tile)) continue;
            TileEntityLargeRailCore other = tile.getRailCore();
            if (other != null && other != this.core && other.stormSnow != null && other.roadbedSnow.isSnowy(pos.asLong())) return true;
        }
        return false;
    }

    boolean hasOtherEnds() {
        return !this.isEmpty && !this.ends.equals(this.readEnds());
    }

    // ---- wheels ----

    /** where on the track the wheels are; null when it is more than {@code aside} beside them or runs another way */
    private StormSnowTrack.Place under(Wheels wheels, StormSnowTrack track, double aside) {
        Vec3 at = wheels.at.subtract(Vec3.atLowerCornerOf(this.core.getBlockPos()));
        StormSnowTrack.Place there = track.place(at.x, at.y, at.z, aside, wheels.reach);
        if (there == null) return null;
        Vec3 ahead = track.frames[Mth.clamp((int) Math.round(there.cell()), 0, track.cells)].ahead();
        return Math.abs(ahead.dot(wheels.way)) < SAME_WAY * wheels.way.length() ? null : there;
    }

    /** how far beside the nearest track of the core the wheels are, or {@code aside} when none is so near */
    double beside(Wheels wheels, double aside) {
        double least = aside;
        for (StormSnowBlanket blanket : this.blankets) {
            StormSnowTrack.Place there = this.under(wheels, blanket.track, least);
            if (there != null) least = Math.abs(there.side());
        }
        return least;
    }

    /**
     * The rails under the wheels and no more than {@code aside} beside them are bare. {@code near}: this state and others
     * whose rails can be near
     */
    void pass(Wheels wheels, double aside, int clock, List<StormSnowState> near) {
        for (StormSnowBlanket blanket : this.blankets) {
            StormSnowTrack.Place there = this.under(wheels, blanket.track, aside);
            if (there == null) continue;
            int first = blanket.cells(), last = -1;
            for (int cell = blanket.track.firstCell(there, wheels.reach); cell <= blanket.track.lastCell(there, wheels.reach); ++cell) {
                if (!blanket.pass(cell, clock)) continue;
                first = Math.min(first, cell);
                last = cell;
            }
            if (last < 0) continue;
            StormSnow.isWrong(this);
            for (StormSnowState state : near) {
                if (state.liesOver(blanket, first, last)) StormSnow.isWrong(state);
            }
        }
    }

    /** or can lie over it, as long as nothing is known of the other tracks */
    private boolean liesOver(StormSnowBlanket blanket, int first, int last) {
        return this.crossings == null || this.crossings.stream().anyMatch(list -> list.stream().anyMatch(crossing -> crossing.isAbout(blanket, first, last)));
    }

    /** a car is over the track as far as wheels like these would reach */
    void shelter(Wheels wheels, double aside, int clock) {
        for (StormSnowBlanket blanket : this.blankets) {
            StormSnowTrack.Place there = this.under(wheels, blanket.track, aside);
            if (there == null) continue;
            for (int cell = blanket.track.firstCell(there, wheels.reach); cell <= blanket.track.lastCell(there, wheels.reach); ++cell) blanket.shelter(cell, clock);
        }
    }

    // ---- the list ----

    /** {@code near}: this state and those whose rails can be near */
    void draw(IRenderer renderer, SnowTexture texture, int clock, Collection<StormSnowState> near) {
        int layer = this.core.getBlockPos().getX() + 2 * this.core.getBlockPos().getZ();
        for (int i = 0; i < this.blankets.size(); ++i) {
            float raised = Math.floorMod(layer + i, LAYERS) * APART;
            new StormSnowMesh(this.blankets.get(i), this.crossings(near).get(i), this.ends.get(i), clock, raised).draw(renderer, texture);
        }
    }

    /** the compile at the time {@code clock} begins; {@code near}: this state and those whose rails can be near */
    void compiled(int compile, int clock, Collection<StormSnowState> near) {
        this.isDue = false;
        this.compile = compile;
        this.isEmpty = true;
        this.nextChange = Integer.MAX_VALUE;
        this.ends = this.readEnds();
        for (StormSnowBlanket blanket : this.blankets) {
            this.nextChange = Math.min(this.nextChange, blanket.nextChange(0, blanket.cells() - 1, clock));
            for (int cell = 0; this.isEmpty && cell < blanket.cells(); ++cell) this.isEmpty = blanket.risen(cell, clock) == 0;
        }
        for (List<StormSnowCrossing> list : this.crossings(near)) {
            for (StormSnowCrossing crossing : list) {
                if (crossing.hasGroove(clock)) this.nextChange = Math.min(this.nextChange, crossing.other().nextChange(crossing.first(), crossing.last(), clock));
            }
        }
    }
}
