package tw.com.c_trec.rtmr.modelpack;

import com.anatawa12.fixRtm.rtm.modelpack.ModelState;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.fabricmc.api.EnvType;

import java.io.File;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * port (memory, user decision 2026-11-22 "B", option, default off): lazy model construction. With rtm.cfg
 * ModelPack / lazyModelConstruct=true (or -Drtm.mem.lazyConstruct=true) the client's pack load registers every model
 * set as before (json, names, configs: lists, commands, the multiplayer model list and saving are unchanged) but does
 * not construct the {@link ModelSetBase} sets (models parsed, ModelObject / renderer scripts / GUI and sound scripts
 * built, collision faces); a set is constructed the first time something needs it ({@link #ensure}):
 * <ul>
 *   <li>{@link ModelPackManager#getResourceSet} (every placed object, item, entity, script lookup; server thread of a
 *   single player world too) - a set that fails to construct then is logged and removed exactly like a set that failed
 *   at load, and the caller gets the dummy set as for a model that is not installed;</li>
 *   <li>{@link ModelPackManager#getModelList} (constructs the whole list); the model selection screen and the rail
 *   creative tab use {@link ModelPackManager#getModelListUnconstructed} and construct a button's set when it is drawn;</li>
 *   <li>a multiplayer client sends the collision faces of every set with collisionParts to the server when it receives
 *   the server's model list (as before); those sets are constructed for that.</li>
 * </ul>
 * Dedicated servers (constructOnServer) and dummy sets are not affected. With the option off nothing here runs and the
 * load is the same as before. A set is constructed on the thread that first needs it (render or server thread), so
 * the first appearance of a model takes as long as constructing it took at load (a short stall); texture preloading
 * (preloadTextures) only covers the sets constructed at that time.
 */
public final class LazyConstruct {
    /** ResourceSet#lazyState */
    public static final byte READY = 0, PENDING = 1, CONSTRUCTING = 2, FAILED = 3;

    private static final boolean FORCED = Boolean.getBoolean("rtm.mem.lazyConstruct");
    private static final AtomicInteger DEFERRED = new AtomicInteger(), CONSTRUCTED = new AtomicInteger(), FAILED_COUNT = new AtomicInteger();
    /** generation of the set being constructed lazily on this thread (ModelPackManager#loadModel), else null */
    private static final ThreadLocal<Integer> GENERATION = new ThreadLocal<>();

    private LazyConstruct() {
    }

    public static boolean enabled() {
        return FORCED || jp.ngt.rtm.RTMConfig.lazyModelConstruct;
    }

    /** construct threads: true when the set is left for its first use instead of being constructed now */
    public static boolean defer(ResourceSet<?> set, EnvType side) {
        if (side != EnvType.CLIENT || !enabled() || set.isDummy() || !(set instanceof ModelSetBase)) {
            return false;
        }
        set.lazyState = PENDING;
        DEFERRED.incrementAndGet();
        return true;
    }

    /** generation of the set this thread constructs lazily now, or -1 */
    public static int constructingGeneration() {
        Integer g = GENERATION.get();
        return g == null ? -1 : g;
    }

    /**
     * Constructs the set if it is still waiting for its first use (any thread; others wait for it). False when the
     * set failed to construct (it was removed from the model lists, as a set that fails at load).
     */
    public static boolean ensure(ResourceSet<?> set) {
        if (set == null) return true;
        byte s = set.lazyState;
        if (s == READY) return true;
        if (s == FAILED) return false;
        synchronized (set) {
            s = set.lazyState;
            // CONSTRUCTING under this lock = this thread re-entered from the set's own construction: as at load, the
            // set is already listed while it is being constructed
            if (s == READY || s == CONSTRUCTING) return true;
            if (s == FAILED) return false;
            set.lazyState = CONSTRUCTING;
            Integer prev = GENERATION.get();
            GENERATION.set(set.packGeneration);
            try {
                set.constructOnClient();
                set.finishConstruct();
                set.state = ModelState.CONSTRUCTED;
                set.lazyState = READY;
                int n = CONSTRUCTED.incrementAndGet();
                if (n <= 5 || n % 100 == 0) {
                    RTMCore.LOGGER.info("[RTM memory] constructed on first use: {} ({} so far, thread {})",
                            set.getConfig().getName(), n, Thread.currentThread().getName());
                }
                return true;
            } catch (Throwable t) {
                if (t instanceof VirtualMachineError) {
                    set.lazyState = PENDING;
                    throw (VirtualMachineError) t;
                }
                set.lazyState = FAILED;
                FAILED_COUNT.incrementAndGet();
                discard(set, t);
                return false;
            } finally {
                if (prev == null) GENERATION.remove();
                else GENERATION.set(prev);
            }
        }
    }

    /** as ModelPackManager#discardFailedSet at load: logged (/rtm packs, latest.log) and removed from the lists */
    private static void discard(ResourceSet<?> set, Throwable t) {
        String name = set.getConfig() == null ? "?" : set.getConfig().getName();
        File file = set.getConfig() == null ? null : set.getConfig().file;
        tw.com.c_trec.rtmr.compat.pack.PackLoadReport.error("Constructing model " + name
                + (file == null ? "" : " (source file: " + file + ")") + "; the model is skipped", t);
        String typeName = "?";
        ModelPackManager mpm = ModelPackManager.INSTANCE;
        mpm.modelSetMapLock.writeLock().lock();
        try {
            for (Map<ResourceType, Map<String, ResourceSet>> maps : java.util.List.of(mpm.allModelSetMap, mpm.smpModelSetMap)) {
                for (Map.Entry<ResourceType, Map<String, ResourceSet>> e : maps.entrySet()) {
                    if (e.getValue().remove(name, set)) {
                        typeName = e.getKey().name;
                    }
                }
            }
        } finally {
            mpm.modelSetMapLock.writeLock().unlock();
        }
        tw.com.c_trec.rtmr.compat.pack.PackLoadReport.failedModel(name, typeName, file, t);
        RTMCore.LOGGER.error("[ModelPack] model set {} failed to construct on first use and was skipped", name);
    }

    public static String summary() {
        return String.format("[RTM memory] lazy model construct %s: %d sets deferred, %d constructed on first use, %d failed",
                enabled() ? "on" : "off", DEFERRED.get(), CONSTRUCTED.get(), FAILED_COUNT.get());
    }
}
