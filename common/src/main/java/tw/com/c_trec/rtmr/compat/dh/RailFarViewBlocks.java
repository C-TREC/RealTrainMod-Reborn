package tw.com.c_trec.rtmr.compat.dh;

import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the far view (Distant Horizons LODs) shows for the rail blocks of the rail cores that joined a level: the block
 * of each rail's ballast. Kept per level by block position, read by the thread that builds the LODs.
 * <p>
 * A rail core is looked at on the tick after it joined (a placed rail gets its positions after its block): its blocks
 * are those its rails draw (RailMap#getExistingRailBlockList, as RenderRailBlock). The blocks of a core that left the
 * level (chunk unloaded or block removed) are kept for a while, because the far view is often built when a chunk is
 * saved or unloaded. Main thread only, except {@link #ballastAt}.
 */
public final class RailFarViewBlocks {
    /** how long the blocks of a core that left are kept (ms) */
    private static final long KEEP_MS = 120_000L;

    /**
     * the far view of a rail block: its rail's ballast block, and whether the ballast is thin (under half a block: the
     * far view, a block per step, shows such a rail as the colour of the ground under it, not as a raised block)
     */
    public record FarBlock(BlockState ballast, boolean thin) {
    }

    /** ballast under this height (blocks) is thin */
    private static final float THIN = 0.5F;

    private static final class LevelBlocks {
        final Map<Long, FarBlock> ballast = new ConcurrentHashMap<>();
        /**
         * client levels: the colour of each rail block from above (RailTopColors), RGB with {@link #THIN_FLAG} or 0xFF
         * in the alpha byte; kept after the rail's chunk unloads (that is when the far view shows it) and in the far
         * view cache (FarViewCache)
         */
        final Map<Long, Integer> colors = new ConcurrentHashMap<>();
        final Map<Long, long[]> blocksOfCore = new java.util.HashMap<>();
        final ArrayDeque<long[]> left = new ArrayDeque<>(); // {core pos, time}
    }

    private static final Map<Level, LevelBlocks> LEVELS = Collections.synchronizedMap(new WeakHashMap<>());
    /** the level last looked up (DH's threads ask many times in a row for the same one, without the lock) */
    private static volatile Object lastLevel;
    private static volatile LevelBlocks lastBlocks;
    /**
     * blocks used as ballast: DH lets a mod change the colour of a block only when that was asked for as the block was
     * first seen (DhFarView), so the usual ballast blocks are asked for from the start, others as rails use them
     */
    public static final java.util.Set<net.minecraft.world.level.block.Block> BALLASTS = ConcurrentHashMap.newKeySet();

    static {
        java.util.Collections.addAll(BALLASTS, Blocks.GRAVEL, Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.POLISHED_ANDESITE,
                Blocks.DIORITE, Blocks.GRANITE, Blocks.SMOOTH_STONE, Blocks.STONE_BRICKS, Blocks.TUFF, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE,
                Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.CLAY, Blocks.GRAY_CONCRETE,
                Blocks.LIGHT_GRAY_CONCRETE, Blocks.GRAY_CONCRETE_POWDER, Blocks.LIGHT_GRAY_CONCRETE_POWDER, Blocks.BLACK_CONCRETE);
    }

    @Nullable
    private static LevelBlocks levelBlocks(Object level) {
        if (level == lastLevel) return lastBlocks;
        LevelBlocks lb = LEVELS.get(level);
        lastBlocks = lb;
        lastLevel = level;
        return lb;
    }
    /** cores that joined, per side (the client and the integrated server tick on their own threads) */
    private static final List<TileEntityLargeRailCore> PENDING_CLIENT = new ArrayList<>(), PENDING_SERVER = new ArrayList<>();

    private RailFarViewBlocks() {
    }

    public static void joined(TileEntityLargeRailCore core) {
        Level level = core.getLevel();
        if (level != null) (level.isClientSide ? PENDING_CLIENT : PENDING_SERVER).add(core);
    }

    public static void left(TileEntityLargeRailCore core) {
        Level level = core.getLevel();
        LevelBlocks lb = level == null ? null : LEVELS.get(level);
        if (lb != null) lb.left.add(new long[]{core.getBlockPos().asLong(), System.currentTimeMillis()});
    }

    /** the far view of the rail block at x, y, z of {@code level}, null when no rail core told it */
    @Nullable
    public static FarBlock blockAt(Object level, int x, int y, int z) {
        LevelBlocks lb = levelBlocks(level);
        return lb == null ? null : lb.ballast.get(BlockPos.asLong(x, y, z));
    }

    /** the cores that joined on the side ticking now ({@code client}): their blocks recorded, old ones dropped */
    public static void tick(boolean client) {
        List<TileEntityLargeRailCore> pending = client ? PENDING_CLIENT : PENDING_SERVER;
        long now = System.currentTimeMillis();
        for (Iterator<TileEntityLargeRailCore> it = pending.iterator(); it.hasNext(); ) {
            TileEntityLargeRailCore core = it.next();
            it.remove();
            Level level = core.getLevel();
            if (level == null || core.isRemoved()) continue;
            record(level, core);
        }
        synchronized (LEVELS) {
            for (Map.Entry<Level, LevelBlocks> e : LEVELS.entrySet()) {
                if (e.getKey().isClientSide == client) dropOld(e.getValue(), now); // each side its own levels
            }
        }
    }

    private static void record(Level level, TileEntityLargeRailCore core) {
        RailMap[] maps;
        try {
            maps = core.getAllRailMaps();
        } catch (RuntimeException e) {
            return; // a rail the far view cannot know: its blocks keep their own look
        }
        if (maps == null) return;
        BlockState ballast = core.getResourceState().getBlockState();
        if (ballast == null || ballast.isAir()) ballast = null;
        boolean thin = core.getResourceState().blockHeight < THIN;
        LevelBlocks lb = LEVELS.computeIfAbsent(level, l -> new LevelBlocks());
        if (lastLevel == level) lastBlocks = lb;
        long corePos = core.getBlockPos().asLong();
        long[] old = lb.blocksOfCore.remove(corePos);
        if (old != null) for (long p : old) {
            lb.ballast.remove(p);
            lb.colors.remove(p);
        }
        lb.left.removeIf(e -> e[0] == corePos);
        if (ballast == null) return;
        FarBlock fb = new FarBlock(ballast, thin);
        BALLASTS.add(ballast.getBlock());
        List<Long> keys = new ArrayList<>();
        for (RailMap rm : maps) {
            for (int[] b : rm.getExistingRailBlockList(core.getResourceState(), false)) {
                long key = BlockPos.asLong(b[0], b[1], b[2]);
                lb.ballast.put(key, fb);
                keys.add(key);
            }
        }
        long[] arr = new long[keys.size()];
        for (int i = 0; i < arr.length; ++i) arr[i] = keys.get(i);
        lb.blocksOfCore.put(corePos, arr);
        if (level.isClientSide) RailTopColors.queue(core, arr); // the colours from above (client only)
        else if (level instanceof net.minecraft.server.level.ServerLevel sl) RailFarViewIndex.of(sl).put(arr, fb); // for when the core is not loaded
    }

    /** alpha byte of a colour of a rail with thin ballast */
    public static final int THIN_FLAG = 0xFE;

    /** RailTopColors: the colour of a rail block of a client level from above */
    static void setColor(Level level, long pos, int argb) {
        LevelBlocks lb = LEVELS.get(level);
        if (lb == null) return;
        FarBlock fb = lb.ballast.get(pos);
        lb.colors.put(pos, (argb & 0xFFFFFF) | (fb != null && fb.thin() ? THIN_FLAG : 0xFF) << 24);
    }

    public static boolean thin(int colour) {
        return colour >>> 24 == THIN_FLAG;
    }

    /** FarViewCache: a copy of a client level's rail colours */
    static Map<Long, Integer> colours(Level level) {
        LevelBlocks lb = LEVELS.get(level);
        return lb == null ? Map.of() : new java.util.HashMap<>(lb.colors);
    }

    /** FarViewCache: rail colours of an earlier visit (those taken since stay) */
    static void restoreColours(Level level, Map<Long, Integer> colours) {
        LevelBlocks lb = LEVELS.computeIfAbsent(level, l -> new LevelBlocks());
        if (lastLevel == level) lastBlocks = lb;
        colours.forEach(lb.colors::putIfAbsent);
    }

    /** the colour from above of the rail block at x, y, z of {@code level} (client levels), 0 when not taken */
    public static int colorAt(Object level, int x, int y, int z) {
        LevelBlocks lb = levelBlocks(level);
        if (lb == null) return 0;
        Integer c = lb.colors.get(BlockPos.asLong(x, y, z));
        return c == null ? 0 : c;
    }

    private static void dropOld(LevelBlocks lb, long now) {
        while (!lb.left.isEmpty() && now - lb.left.peekFirst()[1] > KEEP_MS) {
            long[] e = lb.left.pollFirst();
            long[] blocks = lb.blocksOfCore.remove(e[0]);
            if (blocks != null) for (long p : blocks) lb.ballast.remove(p); // the colours stay: the far view shows them
        }
    }

    /**
     * the far view of the rail block at x, y, z of {@code level} (DH's threads): as its loaded core told; else as the
     * server's index recorded it; else (client) as the far view cache coloured it; else {@link #DEFAULT}
     */
    public static FarBlock farBlock(Object level, int x, int y, int z) {
        FarBlock fb = blockAt(level, x, y, z);
        if (fb != null) return fb;
        if (level instanceof net.minecraft.server.level.ServerLevel sl) {
            RailFarViewIndex idx = RailFarViewIndex.loaded(sl);
            fb = idx == null ? null : idx.get(x, y, z);
            if (fb != null) return fb;
        } else {
            int c = colorAt(level, x, y, z);
            if (c != 0) return new FarBlock(DEFAULT.ballast(), thin(c));
        }
        return DEFAULT;
    }

    /** the far view of a rail block whose rail no core told (its core not loaded: a chunk DH builds from the save) */
    public static final FarBlock DEFAULT = new FarBlock(Blocks.GRAVEL.defaultBlockState(), true); // RTM's default rail: thin gravel
}
