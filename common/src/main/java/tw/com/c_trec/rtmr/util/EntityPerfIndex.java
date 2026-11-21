package tw.com.c_trec.rtmr.util;

import jp.ngt.rtm.block.BlockScaffold;
import jp.ngt.rtm.block.BlockScaffoldStairs;
import jp.ngt.rtm.entity.EntityInstalledObject;
import jp.ngt.rtm.entity.npc.EntityNPC;
import jp.ngt.rtm.entity.train.parts.EntityCargoWithModel;
import jp.ngt.rtm.entity.vehicle.EntityTrolley;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.phys.AABB;

import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * port (perf, behaviour-equivalent): indexes that let the per-entity RTM hooks skip work that cannot have any effect.
 * <ul>
 * <li>collisionParts ({@code CollisionHelper#onCollison}, every player move): every Level keeps the set of its entities
 * that implement {@link IResourceSelector} (added when the entity gets a level callback = joins the level's entity
 * storage, removed when the callback is reset = removed / unloaded). The original scan only does something for such an
 * entity whose bounding box meets the search box and whose cached model set has a collision object; when no indexed
 * entity passes these tests the scan is skipped, else the scan runs over the instances of the class these entities
 * share (same sections, same order, same entities that matter).</li>
 * <li>conveyors ({@code BlockScaffold#handleConveyors}, every entity tick): every chunk section knows exactly which
 * cells hold a BlockScaffold / BlockScaffoldStairs state (mixin.LevelChunkSectionPerfMixin) and every Level keeps the
 * set of its chunks where such a state was found or written (a superset). With no such chunk in the level, no such
 * section in the entity box, or a clear cell bit, the original scan would not find a scaffold block there, so it is
 * skipped (the original then returns false without side effects).</li>
 * </ul>
 * -Drtm.entperf.legacy=true runs the original code (timing comparisons), -Drtm.perfcheck=true runs both and compares
 * them on every call (tests: "[perfcheck]" lines), -Drtm.perftime=true sums the time spent in both hooks.
 */
public final class EntityPerfIndex {
    /** the original (unindexed) code paths; switchable at run time by the perf test */
    public static volatile boolean legacy = Boolean.getBoolean("rtm.entperf.legacy");
    /** every fast path result is compared with the original full scan */
    public static final boolean CHECK = Boolean.getBoolean("rtm.perfcheck");
    /** time sums of the two hooks */
    public static final boolean TIME = Boolean.getBoolean("rtm.perftime");

    /** [0] server, [1] client */
    public static final LongAdder[] COLLISION_NS = {new LongAdder(), new LongAdder()};
    public static final LongAdder[] COLLISION_CALLS = {new LongAdder(), new LongAdder()};
    public static final LongAdder[] CONVEYOR_NS = {new LongAdder(), new LongAdder()};
    public static final LongAdder[] CONVEYOR_CALLS = {new LongAdder(), new LongAdder()};

    // perfcheck counters
    public static final AtomicLong CHECK_COLLISION = new AtomicLong();
    public static final AtomicLong CHECK_COLLISION_SKIPPED = new AtomicLong();
    public static final AtomicLong CHECK_COLLISION_BOXES = new AtomicLong();
    public static final AtomicLong CHECK_CONVEYOR = new AtomicLong();
    public static final AtomicLong CHECK_CONVEYOR_GATED = new AtomicLong();
    public static final AtomicLong CHECK_CONVEYOR_HITS = new AtomicLong();
    public static final AtomicLong CHECK_MISMATCH = new AtomicLong();

    /**
     * set when a scaffold state was written into a chunk section by another path than LevelChunk#setBlockState (proto
     * chunks, mods writing sections directly): its chunk / level is unknown, so the level-wide shortcut is off for good
     * (the per-section flag still holds)
     */
    private static volatile boolean levelGateOff;

    /** implemented by Level (mixin.LevelPerfIndexMixin) */
    public interface LevelIndex {
        Set<Entity> rtm$resourceSelectors();

        Set<LevelChunk> rtm$scaffoldChunks();
    }

    /** implemented by LevelChunkSection (mixin.LevelChunkSectionPerfMixin) */
    public interface SectionFlag {
        boolean rtm$mayHaveScaffold();

        /** local cell coordinates 0..15 */
        boolean rtm$scaffoldAt(int x, int y, int z);

        void rtm$prepareScaffold();
    }

    private EntityPerfIndex() {
    }

    public static boolean isScaffold(BlockState state) {
        Block block = state.getBlock();
        return block instanceof BlockScaffold || block instanceof BlockScaffoldStairs;
    }

    // ---------------------------------------------------------------- collisionParts

    /** Entity#setLevelCallback (all entity section managers, client and server): joins / leaves the level storage */
    public static void onLevelCallback(Entity entity, EntityInLevelCallback callback) {
        Level level = entity.level();
        if (!(level instanceof LevelIndex)) {
            return;
        }
        Set<Entity> set = ((LevelIndex) level).rtm$resourceSelectors();
        synchronized (set) {
            if (callback == EntityInLevelCallback.NULL) {
                set.remove(entity);
            } else {
                set.add(entity);
            }
        }
    }

    /**
     * null only when the original onCollison scan cannot call applyCollison with any effect: no indexed entity of the
     * level (a superset of the IResourceSelector entities Level#getEntities can return) meets the search box with a
     * collision object on its cached model set (ResourceState#applyCollison does nothing without one). Else the most
     * specific class that all such entities share (at worst Entity): only its instances need to be looked at.
     */
    public static Class<? extends Entity> collisionCandidateClass(Level level, AABB area) {
        if (!(level instanceof LevelIndex)) {
            return Entity.class;
        }
        Class<? extends Entity> common = null;
        Set<Entity> set = ((LevelIndex) level).rtm$resourceSelectors();
        synchronized (set) {
            for (Entity e : set) {
                if (!e.isRemoved() && e.getBoundingBox().intersects(area) && mayApplyCollision(e)) {
                    common = common == null ? e.getClass() : commonSuperclass(common, e.getClass());
                }
            }
        }
        return common;
    }

    @SuppressWarnings("unchecked")
    private static Class<? extends Entity> commonSuperclass(Class<? extends Entity> a, Class<? extends Entity> b) {
        Class<?> c = a;
        while (!c.isAssignableFrom(b)) {
            c = c.getSuperclass();
        }
        return (Class<? extends Entity>) c;
    }

    /**
     * whether ResourceState#applyCollison would do anything for this entity now. Only RTM classes whose
     * getResourceState() is a plain getter are looked into; any other IResourceSelector entity counts as yes.
     */
    public static boolean mayApplyCollision(Entity e) {
        if (e instanceof EntityVehicleBase || e instanceof EntityInstalledObject || e instanceof EntityNPC
                || e instanceof EntityTrolley || e instanceof EntityCargoWithModel) {
            ResourceState<?> state = ((IResourceSelector) e).getResourceState();
            return state == null || state.hasCollisionObj();
        }
        return true;
    }

    // ---------------------------------------------------------------- conveyors

    /** LevelChunk#setBlockState (HEAD) with a scaffold state: flag the section and register the chunk */
    public static void markChunk(LevelChunk chunk, int y) {
        int idx = chunk.getSectionIndex(y);
        LevelChunkSection[] sections = chunk.getSections();
        if (idx >= 0 && idx < sections.length && sections[idx] instanceof SectionFlag) {
            ((SectionFlag) sections[idx]).rtm$prepareScaffold();
        }
        Level level = chunk.getLevel();
        if (level instanceof LevelIndex) {
            Set<LevelChunk> set = ((LevelIndex) level).rtm$scaffoldChunks();
            synchronized (set) {
                set.add(chunk);
            }
        }
    }

    /** a section flag was set outside LevelChunk#setBlockState */
    public static void onSectionMarkedDirectly() {
        levelGateOff = true;
    }

    private static boolean chunkMayHaveScaffold(ChunkAccess chunk) {
        for (LevelChunkSection section : chunk.getSections()) {
            if (!(section instanceof SectionFlag) || ((SectionFlag) section).rtm$mayHaveScaffold()) {
                return true;
            }
        }
        return false;
    }

    /** chunk load events (server: full chunk; client: chunk data packet, also when an existing chunk is replaced) */
    public static void onChunkLoad(Level level, LevelChunk chunk) {
        if (chunk == null || !(level instanceof LevelIndex)) {
            return;
        }
        boolean any = chunkMayHaveScaffold(chunk);
        Set<LevelChunk> set = ((LevelIndex) level).rtm$scaffoldChunks();
        synchronized (set) {
            if (any) {
                set.add(chunk);
            } else {
                set.remove(chunk);
            }
        }
    }

    public static void onChunkUnload(Level level, LevelChunk chunk) {
        if (chunk == null || !(level instanceof LevelIndex)) {
            return;
        }
        Set<LevelChunk> set = ((LevelIndex) level).rtm$scaffoldChunks();
        synchronized (set) {
            set.remove(chunk);
        }
    }

    /** false only when no loaded chunk of the level can hold a scaffold block */
    public static boolean levelMayHaveScaffold(Level level) {
        if (levelGateOff || !(level instanceof LevelIndex)) {
            return true;
        }
        Set<LevelChunk> set = ((LevelIndex) level).rtm$scaffoldChunks();
        synchronized (set) {
            return !set.isEmpty();
        }
    }

    /**
     * false only when no block cell x0..x1-1, y0..y1-1, z0..z1-1 can hold a scaffold state (cells outside the build
     * height read as void air). The chunks must be loaded (the caller checked Level#hasChunksAt).
     */
    public static boolean sectionsMayHaveScaffold(Level level, int x0, int y0, int z0, int x1, int y1, int z1) {
        if (x1 <= x0 || y1 <= y0 || z1 <= z0) {
            return false;
        }
        int minY = Math.max(y0, level.getMinBuildHeight());
        int maxY = Math.min(y1 - 1, level.getMaxBuildHeight() - 1);
        if (maxY < minY) {
            return false;
        }
        int s0 = level.getSectionIndex(minY);
        int s1 = level.getSectionIndex(maxY);
        for (int cx = x0 >> 4; cx <= (x1 - 1) >> 4; ++cx) {
            for (int cz = z0 >> 4; cz <= (z1 - 1) >> 4; ++cz) {
                LevelChunkSection[] sections = level.getChunk(cx, cz).getSections();
                for (int s = s0; s <= s1; ++s) {
                    if (s < 0 || s >= sections.length || !(sections[s] instanceof SectionFlag) || ((SectionFlag) sections[s]).rtm$mayHaveScaffold()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static String checkSummary() {
        return String.format("collision checks %d (skipped by index %d, calls with boxes %d), conveyor checks %d (gated %d, pushing %d), mismatches %d",
                CHECK_COLLISION.get(), CHECK_COLLISION_SKIPPED.get(), CHECK_COLLISION_BOXES.get(),
                CHECK_CONVEYOR.get(), CHECK_CONVEYOR_GATED.get(), CHECK_CONVEYOR_HITS.get(), CHECK_MISMATCH.get());
    }
}
