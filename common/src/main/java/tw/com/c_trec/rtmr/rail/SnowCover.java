package tw.com.c_trec.rtmr.rail;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import jp.ngt.rtm.rail.RenderRailBlock;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;

/**
 * Which blocks of a rail have snow, told by the snow that lies on the ground around it. Ground columns are read at their
 * own surface, so an embankment or a viaduct finds the snow below it, and are counted in 4 x 4 block cells of the world,
 * so neighbouring rails agree. A rail block looks at rings of cells around its own until enough ground has been seen; the
 * share of it that is white decides how much of the roadbed is: while the ground fills up, the roadbed only turns
 * whiter. With a distance over which snow thins out that is told for the corners of the blocks, to be shown as patches,
 * without one block by block in an order fixed by the position.
 */
@Environment(EnvType.CLIENT)
final class SnowCover {
    private static final int CELL_BITS = 2;
    private static final int CELL = 1 << CELL_BITS;
    private static final int CELLS_PER_CHUNK = 16 >> CELL_BITS;
    /** how far ground is looked for, in cells */
    private static final int RINGS = 8;
    /** {@link #RINGS} in chunks */
    static final int REACH_CHUNKS = RINGS / CELLS_PER_CHUNK;
    /** ground columns that decide */
    private static final int ENOUGH_COLUMNS = 8;
    /** ground higher than this above the rail (a hilltop, a tower, a high roof) says nothing about the rail */
    private static final int MAX_RISE = 16;
    /** snow layers melt at a brighter block light, and form only below the other */
    private static final int MELTING_LIGHT = 11;
    private static final int FORMING_LIGHT = 10;
    /** white share of the ground from which the roadbed gets snow, and over which it fills up */
    private static final double FIRST_SHARE = 0.1D;
    private static final double FILL_SHARE = 0.5D;

    /** the top of snow beside a roadbed that is about as high as the bed: at most this above the bottom of the rail block, */
    private static final double HIGHEST_BESIDE = 0.5D;
    /** or at least this above the bottom of the block below */
    private static final double LOWEST_BESIDE = 0.75D;

    /** answers of {@link #share} besides a share */
    private static final double NO_GROUND = -1.0D;
    private static final double NOT_LOADED = -2.0D;

    /** the ground columns of one chunk, by cell */
    private static final class Cells {
        final byte[] snow = new byte[CELLS_PER_CHUNK * CELLS_PER_CHUNK];
        final byte[] bare = new byte[CELLS_PER_CHUNK * CELLS_PER_CHUNK];
        final int[] lowestSnow = new int[CELLS_PER_CHUNK * CELLS_PER_CHUNK];
        final int[] lowestBare = new int[CELLS_PER_CHUNK * CELLS_PER_CHUNK];
    }

    /**
     * The blocks of a rail. {@code snowy}: covered. With a distance over which snow thins out also {@code partly}, open
     * ones with less snow, and {@code sheltered}, under something or in bright light; {@code ground}: snow on the ground
     * directly beside a sheltered one; {@code bare}: blocks the rail meets at its ends whose model never has snow.
     * The numbers are how white the ground is at the corners of the block ({@link #whiteness(int, double, double)}).
     */
    record Found(LongOpenHashSet snowy, Long2IntOpenHashMap partly, LongOpenHashSet sheltered, Long2IntOpenHashMap ground, LongOpenHashSet bare) {
        static Found none() {
            return new Found(new LongOpenHashSet(), new Long2IntOpenHashMap(), new LongOpenHashSet(), new Long2IntOpenHashMap(), new LongOpenHashSet());
        }
    }

    /** white at all four corners of a block */
    static final int ALL_WHITE = -1;

    private static final Long2ObjectOpenHashMap<Cells> CELLS = new Long2ObjectOpenHashMap<>();

    private SnowCover() {
    }

    static boolean isSnow(BlockState state) {
        return state.is(BlockTags.SNOW) || state.getBlock() instanceof SnowLayerBlock;
    }

    /** the ground of the chunk changed */
    static void forget(long chunk) {
        CELLS.remove(chunk);
    }

    static void forgetAll() {
        CELLS.clear();
    }

    /** the chunk, or null when the client does not have it; never waits */
    static LevelChunk chunk(ClientLevel level, int chunkX, int chunkZ) {
        return level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
    }

    /** the blocks of {@code core}, only the snowy ones when {@code distance} is 0; where the client cannot tell, what {@code before} says */
    static Found blocks(ClientLevel level, TileEntityLargeRailCore core, Found before, int distance) {
        Found blocks = Found.none();
        LongArrayList open = new LongArrayList();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (RailMap map : core.getAllRailMaps()) {
            for (int[] p : map.getExistingRailBlockList(core.getResourceState(), false)) {
                pos.set(p[0], p[1], p[2]);
                long key = pos.asLong();
                LevelChunk chunk = chunk(level, p[0] >> 4, p[2] >> 4);
                if (chunk == null) {
                    if (distance > 0 && before.sheltered.contains(key)) blocks.sheltered.add(key);
                    else keep(key, before, blocks);
                } else if (isBlockOf(level, chunk, core, pos)) {
                    if (isUnderOpenSky(level, chunk, pos)) open.add(key);
                    else if (distance > 0) blocks.sheltered.add(key);
                }
            }
        }
        Long2DoubleOpenHashMap shares = new Long2DoubleOpenHashMap();
        if (distance == 0) {
            whiten(level, open, shares, before.snowy, blocks.snowy);
            return blocks;
        }
        blocks.bare.addAll(SnowFade.bareAhead(level, core, before.bare, distance));
        readShares(level, open, shares);
        for (int i = 0; i < open.size(); ++i) {
            long key = open.getLong(i);
            if (!isTold(shares, key)) keep(key, before, blocks);
            else addOpen(key, corners(shares, key), blocks, distance);
        }
        // after the open ones, whose share must not depend on the sheltered ones
        addGround(level, shares, before, blocks);
        return blocks;
    }

    private static void keep(long key, Found before, Found blocks) {
        if (before.snowy.contains(key)) blocks.snowy.add(key);
        else if (before.partly.containsKey(key)) blocks.partly.put(key, before.partly.get(key));
    }

    private static void addOpen(long key, int corners, Found blocks, int distance) {
        boolean covered = corners == ALL_WHITE;
        for (LongIterator it = blocks.bare.iterator(); covered && it.hasNext(); ) covered = !SnowFade.reaches(it.nextLong(), key, distance);
        if (covered) blocks.snowy.add(key);
        else if (corners != 0) blocks.partly.put(key, corners);
    }

    /** adds those of the blocks to {@code white} that are white with the ground around them as it is, each wholly or not at all */
    private static void whiten(ClientLevel level, LongArrayList blocks, Long2DoubleOpenHashMap shares, LongOpenHashSet before, LongOpenHashSet white) {
        LongArrayList told = new LongArrayList();
        for (int i = 0; i < blocks.size(); ++i) {
            long key = blocks.getLong(i);
            if (shares.computeIfAbsent(cellKey(key), cell -> share(level, cell)) != NOT_LOADED) told.add(key);
            else if (before.contains(key)) white.add(key);
        }
        fillFromAlongTheRail(shares);
        for (int i = 0; i < told.size(); ++i) {
            long key = told.getLong(i);
            if (order(key) < whiteness(shares.get(cellKey(key)))) white.add(key);
        }
    }

    // ---- snow on the ground beside sheltered blocks ----

    private static void addGround(ClientLevel level, Long2DoubleOpenHashMap shares, Found before, Found blocks) {
        LongArrayList snow = new LongArrayList();
        for (LongIterator it = blocks.sheltered.iterator(); it.hasNext(); ) {
            BlockPos pos = BlockPos.of(it.nextLong());
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos beside = pos.relative(side);
                LevelChunk chunk = chunk(level, beside.getX() >> 4, beside.getZ() >> 4);
                if (chunk == null) {
                    if (before.ground.containsKey(beside.asLong())) blocks.ground.put(beside.asLong(), before.ground.get(beside.asLong()));
                } else if (hasSnowAt(chunk, beside)) snow.add(beside.asLong());
            }
        }
        readShares(level, snow, shares);
        for (int i = 0; i < snow.size(); ++i) {
            long key = snow.getLong(i);
            int corners = isTold(shares, key) ? corners(shares, key) : before.ground.get(key);
            if (corners != 0) blocks.ground.put(key, corners);
        }
    }

    /** snow whose top is about as high as a bed on the bottom of the block */
    private static boolean hasSnowAt(LevelChunk chunk, BlockPos pos) {
        BlockState state = chunk.getBlockState(pos);
        if (isSnow(state)) return depth(state) <= HIGHEST_BESIDE;
        return state.isAir() && isSnow(state = chunk.getBlockState(pos.below())) && depth(state) >= LOWEST_BESIDE;
    }

    private static double depth(BlockState snow) {
        return snow.hasProperty(SnowLayerBlock.LAYERS) ? snow.getValue(SnowLayerBlock.LAYERS) / (double) SnowLayerBlock.MAX_HEIGHT : 1.0D;
    }

    static boolean isBlockOf(ClientLevel level, LevelChunk chunk, TileEntityLargeRailCore core, BlockPos pos) {
        return chunk.getBlockEntity(pos) instanceof TileEntityLargeRailBase tile
                && RenderRailBlock.owner(core, tile, level) == RenderRailBlock.BlockOwner.OWN;
    }

    // ---- can snow lie on the rail block ----

    /**
     * open to snowfall as the ground is (the same height map), not under another track (rail blocks are not in that
     * map), and not so bright that snow melts
     */
    private static boolean isUnderOpenSky(ClientLevel level, LevelChunk chunk, BlockPos pos) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1 > y) return false;
        if (level.getBrightness(LightLayer.BLOCK, pos) > MELTING_LIGHT) return false;
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        for (int h = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z); h > y; --h) {
            if (chunk.getBlockState(above.set(x, h, z)).getBlock() instanceof BlockLargeRailBase) return false;
        }
        return true;
    }

    // ---- how white the ground around is ----

    /** a cell at one height, as the position of its first block */
    private static long cellKey(long pos) {
        return BlockPos.asLong(BlockPos.getX(pos) >> CELL_BITS, BlockPos.getY(pos), BlockPos.getZ(pos) >> CELL_BITS);
    }

    /** the white share of the ground around the cell, {@link #NO_GROUND} or {@link #NOT_LOADED} */
    private static double share(ClientLevel level, long cell) {
        int cellX = BlockPos.getX(cell), y = BlockPos.getY(cell), cellZ = BlockPos.getZ(cell);
        int snow = 0, bare = 0;
        boolean missing = false;
        for (int ring = 0; ring <= RINGS && snow + bare < ENOUGH_COLUMNS; ++ring) {
            for (int dx = -ring; dx <= ring; ++dx) {
                int step = Math.abs(dx) == ring ? 1 : 2 * ring;
                for (int dz = -ring; dz <= ring; dz += Math.max(1, step)) {
                    int cx = cellX + dx, cz = cellZ + dz;
                    Cells cells = cells(level, Math.floorDiv(cx, CELLS_PER_CHUNK), Math.floorDiv(cz, CELLS_PER_CHUNK));
                    if (cells == null) {
                        missing = true;
                        continue;
                    }
                    int i = Math.floorMod(cx, CELLS_PER_CHUNK) + Math.floorMod(cz, CELLS_PER_CHUNK) * CELLS_PER_CHUNK;
                    if (cells.lowestBare[i] <= y + MAX_RISE) bare += cells.bare[i];
                    if (cells.lowestSnow[i] <= y + MAX_RISE) snow += cells.snow[i];
                }
            }
        }
        if (missing && snow + bare < ENOUGH_COLUMNS) return NOT_LOADED;
        return snow + bare == 0 ? NO_GROUND : (double) snow / (snow + bare);
    }

    private static Cells cells(ClientLevel level, int chunkX, int chunkZ) {
        LevelChunk chunk = chunk(level, chunkX, chunkZ);
        return chunk == null ? null : CELLS.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), key -> readCells(level, chunk));
    }

    private static Cells readCells(ClientLevel level, LevelChunk chunk) {
        Cells cells = new Cells();
        Arrays.fill(cells.lowestSnow, Integer.MAX_VALUE);
        Arrays.fill(cells.lowestBare, Integer.MAX_VALUE);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        for (int z = 0; z < 16; ++z) {
            for (int x = 0; x < 16; ++x) {
                int i = (x >> CELL_BITS) + (z >> CELL_BITS) * CELLS_PER_CHUNK;
                int surface = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1;
                BlockState state = chunk.getBlockState(pos.set(x0 + x, surface, z0 + z));
                // ground that a lamp keeps bare is no sign of bare ground, whatever lies around
                int light = level.getBrightness(LightLayer.BLOCK, pos);
                if (light > MELTING_LIGHT) continue;
                // a layer is not in the height map, a snow block is
                if (isSnow(state) || isSnow(chunk.getBlockState(pos.setY(surface - 1)))) {
                    cells.snow[i]++;
                    cells.lowestSnow[i] = Math.min(cells.lowestSnow[i], surface);
                } else if (light < FORMING_LIGHT && state.isAir() && Blocks.SNOW.defaultBlockState().canSurvive(level, pos.setY(surface))) {
                    cells.bare[i]++;
                    cells.lowestBare[i] = Math.min(cells.lowestBare[i], surface);
                }
            }
        }
        return cells;
    }

    // ---- from the share to the blocks ----

    /** cells of the rail with no ground in reach (a long bridge) take the nearest cell of the rail that has some */
    private static void fillFromAlongTheRail(Long2DoubleOpenHashMap shares) {
        LongArrayList known = new LongArrayList();
        LongArrayList unknown = new LongArrayList();
        for (Long2DoubleOpenHashMap.Entry e : shares.long2DoubleEntrySet()) {
            if (e.getDoubleValue() == NO_GROUND) unknown.add(e.getLongKey());
            else if (e.getDoubleValue() != NOT_LOADED) known.add(e.getLongKey());
        }
        for (int i = 0; i < unknown.size(); ++i) {
            shares.put(unknown.getLong(i), nearestShare(shares, known, unknown.getLong(i)));
        }
    }

    private static double nearestShare(Long2DoubleOpenHashMap shares, LongArrayList known, long cell) {
        double share = 0.0D;
        long nearest = Long.MAX_VALUE;
        for (int i = 0; i < known.size(); ++i) {
            long other = known.getLong(i);
            long dx = BlockPos.getX(other) - BlockPos.getX(cell), dz = BlockPos.getZ(other) - BlockPos.getZ(cell);
            long distance = dx * dx + dz * dz;
            if (distance < nearest) {
                nearest = distance;
                share = shares.get(other);
            }
        }
        return share;
    }

    private static double whiteness(double share) {
        return Mth.clamp((share - FIRST_SHARE) / FILL_SHARE, 0.0D, 1.0D);
    }

    /** the shares of all cells whose middles are around one of the blocks */
    private static void readShares(ClientLevel level, LongArrayList blocks, Long2DoubleOpenHashMap shares) {
        for (int i = 0; i < blocks.size(); ++i) {
            for (int part = 0; part < 4; ++part) shares.computeIfAbsent(cellAround(blocks.getLong(i), part), cell -> share(level, cell));
        }
        fillFromAlongTheRail(shares);
    }

    private static boolean isTold(Long2DoubleOpenHashMap shares, long block) {
        for (int part = 0; part < 4; ++part) {
            if (shares.get(cellAround(block, part)) == NOT_LOADED) return false;
        }
        return true;
    }

    /** of the four cells with their middles around the block: the one nearest to its corner {@code part} (x0 z0, x1 z0, x0 z1, x1 z1) */
    private static long cellAround(long block, int part) {
        return BlockPos.asLong((BlockPos.getX(block) - CELL / 2 >> CELL_BITS) + (part & 1), BlockPos.getY(block), (BlockPos.getZ(block) - CELL / 2 >> CELL_BITS) + (part >> 1));
    }

    /** the whiteness at the corners of the block, a byte each, evenly from the middle of one cell of the ground to the next */
    private static int corners(Long2DoubleOpenHashMap shares, long block) {
        double[] around = new double[4];
        for (int part = 0; part < 4; ++part) around[part] = whiteness(shares.get(cellAround(block, part)));
        int x = BlockPos.getX(block) - CELL / 2 & CELL - 1, z = BlockPos.getZ(block) - CELL / 2 & CELL - 1, corners = 0;
        for (int corner = 0; corner < 4; ++corner) {
            double white = Mth.lerp2((double) (x + (corner & 1)) / CELL, (double) (z + (corner >> 1)) / CELL, around[0], around[1], around[2], around[3]);
            corners |= (int) Math.round(white * 255.0D) << 8 * corner;
        }
        return corners;
    }

    /** 0 to 1 at a place of the block, 0 to 1 along x and z, from the whiteness at its corners */
    static double whiteness(int corners, double partX, double partZ) {
        return Mth.lerp2(partX, partZ, corners & 255, corners >> 8 & 255, corners >> 16 & 255, corners >>> 24) / 255.0D;
    }

    /** when the block turns white while the ground does, 0 (first) to below 1 (last) */
    private static double order(long pos) {
        long h = BlockPos.getX(pos) * 0x9E3779B97F4A7C15L ^ BlockPos.getZ(pos) * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ (h >>> 32)) * 0xD6E8FEB86659FD93L;
        h ^= h >>> 32;
        return (h >>> 11) * 0x1.0p-53D;
    }
}
