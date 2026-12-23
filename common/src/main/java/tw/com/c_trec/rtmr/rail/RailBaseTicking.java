package tw.com.c_trec.rtmr.rail;

import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailSwitchBase;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Rail base blocks ({@link TileEntityLargeRailBase} / {@link TileEntityLargeRailSwitchBase}, not the cores) get no
 * vanilla block entity ticker; the behaviour is the same.
 * <p>
 * Their 1.12 {@code update()} does nothing on the server, and on the client only once: the first tick at which the
 * rail core is found it marks the block for a render update and sets {@code finishSetupBlockBounds}. A 1.20 ticker
 * costs every tick for every block entity whatever update() does, and rail-heavy areas have tens of thousands of
 * base blocks.
 * <p>
 * Server: no ticker (update() is empty there). Client: a base block that has not finished its setup is kept in a
 * small pending list and gets exactly the vanilla ticker's work (same conditions: not removed, in its chunk, block
 * state valid for its type) at the start of {@code Level#tickBlockEntities} (the vanilla slot of block entity ticks,
 * after the entity ticks of the same tick); it leaves the list once the setup is done, as the 1.12 update() then
 * does nothing more. {@code -Drtm.perf.railTicker=false} uses the vanilla tickers.
 * <p>
 * A base block whose own chunk is not in the client's chunk cache (left behind by a teleport until the cache slot is
 * reused) cannot tick, and one whose core's chunk is not loaded cannot find its core: both wait outside the list,
 * by that chunk, until the chunk loads. Rechecking them every tick could only fail, and thousands of them can wait
 * at once near the edge of the view distance.
 */
public final class RailBaseTicking {
    public static final boolean ENABLED = !"false".equals(System.getProperty("rtm.perf.railTicker"));

    /** waiting for their setup (render thread) */
    private static final List<TileEntityLargeRailBase> PENDING = new ArrayList<>();
    /** added since the last tick (merged at the next tickBlockEntities, like vanilla pendingBlockEntityTickers) */
    private static final List<TileEntityLargeRailBase> ADDED = new ArrayList<>();
    /** pending blocks waiting for a chunk to load, by that chunk (render thread) */
    private static final Long2ObjectOpenHashMap<List<TileEntityLargeRailBase>> WAITING = new Long2ObjectOpenHashMap<>();
    /** ticks between sweeps of the waiting blocks removed or left in an old level meanwhile */
    private static final int SWEEP_TICKS = 200;
    private static int sweepIn = SWEEP_TICKS;

    private RailBaseTicking() {
    }

    /** block entity types whose ticker is replaced (exact base classes, not cores) */
    public static boolean isBaseType(BlockEntityType<?> type) {
        return type == NGTRegHandler.getTileEntityType(TileEntityLargeRailBase.class)
                || type == NGTRegHandler.getTileEntityType(TileEntityLargeRailSwitchBase.class);
    }

    /** client: a base block entity got its level (added to a client chunk) */
    public static void onClientLevelSet(TileEntityLargeRailBase tile) {
        synchronized (ADDED) {
            ADDED.add(tile);
        }
    }

    /** client chunk loaded: the blocks waiting for it are checked again at the next tick */
    public static void onClientChunkLoad(Level level, LevelChunk chunk) {
        if (!ENABLED) {
            return;
        }
        List<TileEntityLargeRailBase> list = WAITING.remove(chunk.getPos().toLong());
        if (list != null) {
            synchronized (ADDED) {
                ADDED.addAll(list);
            }
        }
    }

    /** Level#tickBlockEntities HEAD (client levels only) */
    public static void tickClient(Level level) {
        synchronized (ADDED) {
            if (!ADDED.isEmpty()) {
                PENDING.addAll(ADDED);
                ADDED.clear();
            }
        }
        if (--sweepIn <= 0) {
            sweepIn = SWEEP_TICKS;
            sweepWaiting(level);
        }
        if (PENDING.isEmpty()) {
            return;
        }
        int w = 0;
        for (int i = 0, n = PENDING.size(); i < n; ++i) {
            TileEntityLargeRailBase tile = PENDING.get(i);
            if (tile.isRemoved() || tile.getLevel() != level || tile.isClientSetupDone()) {
                continue; // vanilla: removed tickers are dropped; other (old) client levels no longer tick
            }
            BlockPos pos = tile.getBlockPos();
            ChunkAccess chunk = level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
            if (!(chunk instanceof LevelChunk lc)) {
                waitFor(pos.getX() >> 4, pos.getZ() >> 4, tile);
                continue;
            }
            if (isTicking(level, lc, tile)) {
                tile.update();
                if (tile.isClientSetupDone()) {
                    continue;
                }
                int[] sp = tile.getStartPoint();
                if (!level.getChunkSource().hasChunk(sp[0] >> 4, sp[2] >> 4)) {
                    waitFor(sp[0] >> 4, sp[2] >> 4, tile);
                    continue;
                }
            }
            PENDING.set(w++, tile);
        }
        PENDING.subList(w, PENDING.size()).clear();
    }

    private static void waitFor(int chunkX, int chunkZ, TileEntityLargeRailBase tile) {
        WAITING.computeIfAbsent(ChunkPos.asLong(chunkX, chunkZ), k -> new ArrayList<>()).add(tile);
    }

    /** drops the waiting blocks that the pending list would drop (removed, other level), so none is kept forever */
    private static void sweepWaiting(Level level) {
        Iterator<List<TileEntityLargeRailBase>> it = WAITING.values().iterator();
        while (it.hasNext()) {
            List<TileEntityLargeRailBase> list = it.next();
            list.removeIf(tile -> tile.isRemoved() || tile.getLevel() != level);
            if (list.isEmpty()) {
                it.remove();
            }
        }
    }

    /** vanilla LevelChunk.BoundTickingBlockEntity#tick conditions for a block entity of the chunk in the client's cache */
    private static boolean isTicking(Level level, LevelChunk lc, TileEntityLargeRailBase tile) {
        BlockPos pos = tile.getBlockPos();
        if (lc.getBlockEntities().get(pos) != tile) {
            return false;
        }
        // LevelChunk#isTicking on a client level = inside the world border
        return level.getWorldBorder().isWithinBounds(pos) && tile.getType().isValid(lc.getBlockState(pos));
    }
}
