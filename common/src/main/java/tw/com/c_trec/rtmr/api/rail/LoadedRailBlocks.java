package tw.com.c_trec.rtmr.api.rail;

import jp.ngt.rtm.electric.TileEntitySignal;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import tw.com.c_trec.rtmr.mixin.ChunkMapChunksInvoker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Add-on API: the rail cores (switch cores included) and signals of the loaded (FULL) chunks of a server
 * level. These are the block entities that a walk over every block entity of the loaded chunks finds, as with 1.12
 * {@code World#loadedTileEntityList} filtered by class, but without that walk. Rail-heavy worlds have tens of thousands
 * of rail base blocks in the loaded chunks, and add-ons such as WebCTC walked all of them every half second to refresh
 * their caches.
 * <p>
 * The block entities are recorded as they join the level ({@code clearRemoved}: chunk loaded, block placed) and leave it
 * ({@code setRemoved}: chunk unloaded, block removed). A chunk that falls out of the loaded area stays in memory, with
 * its block entities still in the level, until it is unloaded for good. That can happen much later, so the lists only
 * give the block entities whose chunk is FULL now. Server thread only.
 */
public final class LoadedRailBlocks {
    private LoadedRailBlocks() {
    }

    private static final Map<Level, Map<BlockPos, TileEntityLargeRailCore>> CORES = new WeakHashMap<>();
    private static final Map<Level, Map<BlockPos, TileEntitySignal>> SIGNALS = new WeakHashMap<>();

    /** the rail cores of the loaded chunks (switch cores included), in the order they joined the level; a new list */
    public static List<TileEntityLargeRailCore> railCores(ServerLevel level) {
        return inLoadedChunks(level, CORES.get(level));
    }

    /** the rail core at {@code pos} if its chunk is loaded */
    @Nullable
    public static TileEntityLargeRailCore railCoreAt(ServerLevel level, BlockPos pos) {
        Map<BlockPos, TileEntityLargeRailCore> m = CORES.get(level);
        TileEntityLargeRailCore core = m == null ? null : m.get(pos);
        return core != null && loaded(chunkMap(level), pos) ? core : null;
    }

    /** the signals of the loaded chunks, in the order they joined the level; a new list */
    public static List<TileEntitySignal> signals(ServerLevel level) {
        return inLoadedChunks(level, SIGNALS.get(level));
    }

    private static <T extends BlockEntity> List<T> inLoadedChunks(ServerLevel level, @Nullable Map<BlockPos, T> m) {
        if (m == null || m.isEmpty()) return new ArrayList<>(0);
        ChunkMapChunksInvoker chunks = chunkMap(level);
        List<T> out = new ArrayList<>(m.size());
        for (T be : m.values()) {
            if (loaded(chunks, be.getBlockPos())) out.add(be);
        }
        return out;
    }

    private static ChunkMapChunksInvoker chunkMap(ServerLevel level) {
        return (ChunkMapChunksInvoker) level.getChunkSource().chunkMap;
    }

    /** the test of the walk over the loaded chunks: a listed holder with its full chunk */
    private static boolean loaded(ChunkMapChunksInvoker chunks, BlockPos p) {
        ChunkHolder h = chunks.rtmr$getVisibleChunk(ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4));
        return h != null && h.getFullChunk() != null;
    }

    // ---- called by the block entities and RTMCore (server levels only)

    public static void joined(BlockEntity be) {
        Level level = be.getLevel();
        if (level == null || level.isClientSide) return;
        if (be instanceof TileEntityLargeRailCore core) {
            CORES.computeIfAbsent(level, l -> new LinkedHashMap<>()).put(be.getBlockPos().immutable(), core);
        } else if (be instanceof TileEntitySignal signal) {
            SIGNALS.computeIfAbsent(level, l -> new LinkedHashMap<>()).put(be.getBlockPos().immutable(), signal);
        }
    }

    public static void left(BlockEntity be) {
        Level level = be.getLevel();
        if (level == null || level.isClientSide) return;
        Map<BlockPos, ? extends BlockEntity> m = be instanceof TileEntityLargeRailCore ? CORES.get(level)
                : be instanceof TileEntitySignal ? SIGNALS.get(level) : null;
        // only this block entity: a new one at the same position may have joined already
        if (m != null) m.remove(be.getBlockPos(), be);
    }

    /** the block entities keep their level: without this the weak keys would never be released */
    public static void levelUnloaded(Level level) {
        CORES.remove(level);
        SIGNALS.remove(level);
    }
}
