package tw.com.c_trec.rtmr.compat.dh;

import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityMarker;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import tw.com.c_trec.rtmr.compat.dh.FarModelCapture.Box;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The RTM models (signals, poles, machines, ornaments, insulators and their wires ...) the far view shows beyond the
 * normal render distance. The block entities of each chunk the client loads are taken as boxes (FarModelCapture, one
 * capture per kind of model: same class and data) and kept per chunk after the chunk unloads, which is when they are
 * shown (DhFarModels). Rails are not here: they are part of the far view's terrain (DhFarView). Client, render thread.
 */
@Environment(EnvType.CLIENT)
public final class FarModels {
    /** time per frame for taking models (ns) */
    private static final long BUDGET_NS = 2_000_000L;
    /** a model that drew nothing (not built yet) is tried again this many times, a second apart */
    private static final int TRIES = 5;

    private record Job(BlockEntity te, int tries, long notBefore) {
    }

    /** the boxes of each kind of model */
    private static final Map<String, List<Box>> MODELS = new HashMap<>();
    /** per chunk: the models at each block of it */
    private static final Map<Long, Map<Long, String>> CHUNKS = new HashMap<>();
    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private static ClientLevel level;
    /** the far view cache of {@link #level} (FarViewCache), when it changed, when it was written */
    private static java.io.File cacheFile;
    private static boolean dirty;
    private static long savedAt;
    private static int coloursSeen;
    private static boolean errorLogged;

    private FarModels() {
    }

    /** a chunk came to the client: its RTM block entities are (taken and) recorded */
    public static void chunkLoaded(ClientLevel world, LevelChunk chunk) {
        if (!DistantHorizonsCompat.active() || !RTMConfig.distantHorizonsFarView) return;
        if (world != level) reset(world);
        java.util.Set<Long> here = new java.util.HashSet<>();
        for (BlockEntity te : chunk.getBlockEntities().values()) {
            if (!eligible(te)) continue;
            QUEUE.add(new Job(te, 0, 0L));
            here.add(te.getBlockPos().asLong());
        }
        // models known from before that are not there any more (broken while the client was away)
        long key = chunk.getPos().toLong();
        Map<Long, String> m = CHUNKS.get(key);
        if (m != null && m.keySet().removeIf(p -> !here.contains(p))) {
            if (m.isEmpty()) CHUNKS.remove(key);
            DhFarModels.chunkChanged(key, boxesOf(key));
            FarMeshes.chunkChanged(key, m.isEmpty() ? new HashMap<>() : new HashMap<>(m));
            dirty = true;
        }
    }

    private static boolean eligible(BlockEntity te) {
        return te instanceof TileEntityCustom && !(te instanceof TileEntityLargeRailBase) && !(te instanceof TileEntityMarker)
                && Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(te) != null;
    }

    private static void reset(ClientLevel world) {
        save();
        DhFarModels.clear();
        FarMeshes.clear();
        MODELS.clear();
        CHUNKS.clear();
        QUEUE.clear();
        level = world;
        cacheFile = world == null ? null : FarViewCache.file(world);
        dirty = false;
        savedAt = System.currentTimeMillis();
        if (world == null) return;
        // what an earlier visit saw: shown beyond the render distance from the start
        FarViewCache.Data d = FarViewCache.read(cacheFile);
        MODELS.putAll(d.models());
        CHUNKS.putAll(d.chunks());
        RailFarViewBlocks.restoreColours(world, d.colours());
        for (Map.Entry<String, FarMesh[]> e : d.meshes().entrySet()) FarMeshes.known(e.getKey(), e.getValue());
        for (long chunk : CHUNKS.keySet()) {
            DhFarModels.chunkChanged(chunk, boxesOf(chunk));
            FarMeshes.chunkChanged(chunk, new HashMap<>(CHUNKS.get(chunk)));
        }
        if (!CHUNKS.isEmpty() || !d.colours().isEmpty()) {
            RTMCore.LOGGER.info("[RTM] far view cache: {} chunks with models, {} kinds of model, {} rail colours", CHUNKS.size(), MODELS.size(), d.colours().size());
        }
    }

    /** the far view cache of the level written in the background (when something changed) */
    private static void save() {
        if (level == null || cacheFile == null || (!dirty && coloursSeen == RailTopColors.captured)) return;
        Map<Long, Map<Long, String>> chunks = new HashMap<>();
        CHUNKS.forEach((k, v) -> chunks.put(k, new HashMap<>(v)));
        FarViewCache.writeLater(cacheFile, new FarViewCache.Data(new HashMap<>(MODELS), chunks, RailFarViewBlocks.colours(level), new HashMap<>(FarMeshes.all())));
        dirty = false;
        coloursSeen = RailTopColors.captured;
        savedAt = System.currentTimeMillis();
    }

    /** the client left the world: the far view cache is written */
    public static void left() {
        if (DistantHorizonsCompat.active() && level != null) reset(null);
    }

    /** the kind of a model: its class and data (without its position) */
    private static String key(BlockEntity te) {
        CompoundTag tag = te.saveWithoutMetadata();
        for (String k : new String[]{"id", "x", "y", "z"}) tag.remove(k); // RTM block entities write them themselves
        return te.getClass().getName() + tag;
    }

    /** end of the level pass: takes queued models within the frame's time */
    public static void frame() {
        if (!DistantHorizonsCompat.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != level) {
            if (level != null && mc.level != level) reset(mc.level); // left, or another dimension
            return;
        }
        int before = FarMeshes.simplified;
        FarMeshes.frame();
        if (FarMeshes.simplified != before) dirty = true; // new triangles to keep
        if (QUEUE.isEmpty()) return;
        if (tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat.loaded() && tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat.isShaderPackInUse()) return;
        long start = System.nanoTime(), now = System.currentTimeMillis();
        java.util.Set<Long> changed = new java.util.HashSet<>();
        for (int n = QUEUE.size(); n > 0 && System.nanoTime() - start < BUDGET_NS; --n) {
            Job job = QUEUE.poll();
            if (job.notBefore > now) {
                QUEUE.add(job);
                continue;
            }
            BlockEntity te = job.te;
            if (te.isRemoved() || te.getLevel() != level) continue;
            String key;
            try {
                key = key(te);
            } catch (RuntimeException e) {
                continue;
            }
            List<Box> boxes = MODELS.get(key);
            if (boxes == null) {
                try {
                    boxes = FarModelCapture.capture(te);
                } catch (Throwable e) {
                    // draws the block entity through its renderer and pack scripts, which never crash the game
                    if (!errorLogged) {
                        errorLogged = true;
                        RTMCore.LOGGER.warn("[RTM] far view: a model could not be taken (reported once)", e);
                    }
                    boxes = List.of();
                }
                if (boxes.isEmpty() && job.tries + 1 < TRIES) {
                    QUEUE.add(new Job(te, job.tries + 1, now + 1000L)); // not built yet: again later
                    continue;
                }
                MODELS.put(key, boxes);
            }
            if (boxes.isEmpty()) {
                if (!FarMeshes.has(key)) FarMeshes.known(key, new FarMesh[]{FarMesh.EMPTY, FarMesh.EMPTY}); // draws nothing
            } else if (!FarMeshes.has(key)) {
                // the model's own triangles, simplified in the background (drawn into DH's view by FarMeshes)
                try {
                    FarMeshes.taken(key, FarMeshCapture.capture(te));
                } catch (Throwable e) {
                    // draws the block entity through its renderer and pack scripts, which never crash the game
                    if (!errorLogged) {
                        errorLogged = true;
                        RTMCore.LOGGER.warn("[RTM] far view: a model's triangles could not be taken (reported once)", e);
                    }
                    FarMeshes.taken(key, FarMesh.EMPTY);
                }
            }
            BlockPos pos = te.getBlockPos();
            long chunk = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
            Map<Long, String> m = CHUNKS.computeIfAbsent(chunk, c -> new HashMap<>());
            if (!key.equals(m.put(pos.asLong(), key))) changed.add(chunk);
        }
        for (long chunk : changed) {
            DhFarModels.chunkChanged(chunk, boxesOf(chunk));
            FarMeshes.chunkChanged(chunk, new HashMap<>(CHUNKS.get(chunk)));
        }
        if (!changed.isEmpty()) dirty = true;
    }

    /** the boxes of a chunk's models, relative to the chunk's corner at y 0 */
    private static List<Box> boxesOf(long chunk) {
        List<Box> out = new ArrayList<>();
        int cx = ChunkPos.getX(chunk) << 4, cz = ChunkPos.getZ(chunk) << 4;
        Map<Long, String> m = CHUNKS.get(chunk);
        if (m == null) return out;
        for (Map.Entry<Long, String> e : m.entrySet()) {
            List<Box> boxes = MODELS.get(e.getValue());
            if (boxes == null) continue;
            float ox = BlockPos.getX(e.getKey()) - cx, oy = BlockPos.getY(e.getKey()), oz = BlockPos.getZ(e.getKey()) - cz;
            for (Box b : boxes) out.add(new Box(b.x0() + ox, b.y0() + oy, b.z0() + oz, b.x1() + ox, b.y1() + oy, b.z1() + oz, b.argb()));
        }
        return out;
    }

    /** end of a client tick: which chunks' models show (those beyond the normal render distance) */
    public static void tick() {
        if (!DistantHorizonsCompat.active() || level == null) return;
        DhFarModels.tick();
        if (System.currentTimeMillis() - savedAt > 60_000L) save();
    }
}
