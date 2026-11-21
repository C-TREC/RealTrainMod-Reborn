package tw.com.c_trec.rtmr.rail;

import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailSwitchBase;

import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;

/**
 * port (perf, same behaviour): rail base blocks ({@link TileEntityLargeRailBase} / {@link TileEntityLargeRailSwitchBase},
 * not the cores) get no vanilla block entity ticker.
 * <p>
 * Their 1.12 {@code update()} does nothing on the server, and on the client only once: the first tick at which the
 * rail core is found it marks the block for a render update and sets {@code finishSetupBlockBounds}. A 1.20 ticker
 * costs every tick for every block entity whatever update() does (ticker list walk, chunk / block state checks);
 * rail-heavy areas have tens of thousands of base blocks (RenderBench switch_depot: 28k, about 40 % of the render
 * thread in the client tick, the same again on the integrated server thread).
 * <p>
 * Server: no ticker (update() is empty there). Client: a base block that has not finished its setup is kept in a
 * small pending list and gets exactly the vanilla ticker's work (same conditions: not removed, in its chunk, block
 * state valid for its type) at the start of {@code Level#tickBlockEntities} (the vanilla slot of block entity ticks,
 * after the entity ticks of the same tick); it leaves the list once the setup is done, as the 1.12 update() then
 * does nothing more. {@code -Drtm.perf.railTicker=false}: vanilla tickers as before.
 */
public final class RailBaseTicking {
    public static final boolean ENABLED = !"false".equals(System.getProperty("rtm.perf.railTicker"));

    /** waiting for their setup (render thread) */
    private static final List<TileEntityLargeRailBase> PENDING = new ArrayList<>();
    /** added since the last tick (merged at the next tickBlockEntities, like vanilla pendingBlockEntityTickers) */
    private static final List<TileEntityLargeRailBase> ADDED = new ArrayList<>();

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

    /** Level#tickBlockEntities HEAD (client levels only) */
    public static void tickClient(Level level) {
        synchronized (ADDED) {
            if (!ADDED.isEmpty()) {
                PENDING.addAll(ADDED);
                ADDED.clear();
            }
        }
        {
            if (PENDING.isEmpty()) {
                return;
            }
            int w = 0;
            for (int i = 0, n = PENDING.size(); i < n; ++i) {
                TileEntityLargeRailBase tile = PENDING.get(i);
                if (tile.isRemoved() || tile.getLevel() != level || tile.isClientSetupDone()) {
                    continue; // vanilla: removed tickers are dropped; other (old) client levels no longer tick
                }
                if (isTicking(level, tile)) {
                    tile.update();
                    if (tile.isClientSetupDone()) {
                        continue;
                    }
                }
                PENDING.set(w++, tile);
            }
            PENDING.subList(w, PENDING.size()).clear();
        }
    }

    /** vanilla LevelChunk.BoundTickingBlockEntity#tick conditions for a block entity held by its chunk */
    private static boolean isTicking(Level level, TileEntityLargeRailBase tile) {
        BlockPos pos = tile.getBlockPos();
        ChunkAccess chunk = level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
        if (!(chunk instanceof LevelChunk lc) || lc.getBlockEntities().get(pos) != tile) {
            return false;
        }
        // LevelChunk#isTicking on a client level = inside the world border
        return level.getWorldBorder().isWithinBounds(pos) && tile.getType().isValid(lc.getBlockState(pos));
    }

    /** dev tests */
    public static int pendingCount() {
        synchronized (ADDED) {
            return PENDING.size() + ADDED.size();
        }
    }
}
