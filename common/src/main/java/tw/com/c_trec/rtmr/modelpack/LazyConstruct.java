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
 * load is the same as before. A set is constructed on the thread that first needs it (server thread, synchronous
 * callers), except on the client main thread, which hands it to one background thread and draws nothing meanwhile
 * (0.3.6, {@link #readyOrRequest}); texture preloading (preloadTextures) only covers the sets constructed at load.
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
        startWorker(); // the stand-in sets are made while the packs load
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
                if (Thread.currentThread() == worker) BACKGROUND.incrementAndGet();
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

    // ------------------------------------------------------------------ background construction (0.3.6)
    // port (user decision 2026-12-06): the client main thread (render + client ticks) never constructs a set itself
    // through a ResourceState or a model selection button: it asks for it here and gets "not ready" (the object is
    // drawn as nothing) until one low-priority daemon thread has constructed it. The set is asked for as soon as a
    // ResourceState is read (chunk / entity load), so most sets are ready before they are first drawn. Every other
    // thread (integrated server, pack load) and every other caller (getModelList, the work bench, commands, the
    // collision upload) still constructs synchronously through ensure, so gameplay is unchanged.

    private static final java.util.concurrent.LinkedBlockingQueue<ResourceSet<?>> QUEUE = new java.util.concurrent.LinkedBlockingQueue<>();
    /** sets queued or being constructed by the background thread */
    private static final java.util.Set<ResourceSet<?>> REQUESTED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /**
     * name of the stand-in set handed out for a set still being built: one fixRTM dummy per type that draws nothing
     * (DummyModelObject), made by the background thread while the packs load
     */
    public static final String STAND_IN_NAME = "rtmr_lazy_building";
    private static final AtomicInteger BACKGROUND = new AtomicInteger();
    private static volatile Thread worker;

    /**
     * Client main thread: true when the set can be used now; otherwise false without waiting (the set is queued for
     * the background thread unless it failed). Other threads: {@link #ensure}.
     */
    public static boolean readyOrRequest(ResourceSet<?> set) {
        if (set == null) return true;
        byte s = set.lazyState;
        if (s == READY) return true;
        if (s == FAILED) return false;
        if (!onClientMainThread()) return ensure(set);
        // this thread is constructing the set itself (ensure from a synchronous caller re-entered): as ensure
        if (s == CONSTRUCTING && Thread.holdsLock(set)) return true;
        request(set);
        return set.lazyState == READY;
    }

    private static boolean onClientMainThread() {
        // sets are only deferred on a client (defer), so the client classes are there
        return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
    }

    private static void request(ResourceSet<?> set) {
        if (!REQUESTED.add(set)) return;
        startWorker();
        QUEUE.add(set);
    }

    private static void done(ResourceSet<?> set) {
        REQUESTED.remove(set);
        // objects that looked the set up meanwhile hold the stand-in: a ResourceState looks it up again on every call
        // (ResourceState#lazyStandIn), and the retained renderer keys its replays by the set, so they switch to the
        // real set by themselves
    }

    private static synchronized void startWorker() {
        if (worker != null) return;
        Thread t = new Thread(LazyConstruct::workerLoop, "RTM lazy model construct");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        worker = t;
        t.start();
    }

    private static void workerLoop() {
        // the stand-ins first (else the render thread makes one the first time a type is asked for)
        for (ResourceType type : ModelPackManager.INSTANCE.registeredTypes) {
            try {
                com.anatawa12.fixRtm.DummyModelPackManager.getSet(type, STAND_IN_NAME);
            } catch (Throwable t) {
                RTMCore.LOGGER.debug("[RTM memory] stand-in set for {} not made: {}", type.name, t.toString());
            }
        }
        while (true) {
            ResourceSet<?> set;
            try {
                set = QUEUE.take();
            } catch (InterruptedException e) {
                return;
            }
            try {
                // a set dropped by a pack reload meanwhile is not constructed any more
                // (CONSTRUCTING: another thread builds it, ensure waits for that, so the dummy keeps drawing nothing)
                if (set.lazyState != READY && set.lazyState != FAILED && stillListed(set)) {
                    ensure(set);
                }
            } catch (Throwable t) {
                // ensure reports and drops a set that fails; only VM errors (out of memory) come here: the set stays
                // PENDING and is asked for again the next time it is needed
                RTMCore.LOGGER.error("[RTM memory] background model construct of {} failed", set.getConfig() == null ? "?" : set.getConfig().getName(), t);
            } finally {
                done(set);
            }
        }
    }

    private static boolean stillListed(ResourceSet<?> set) {
        String name = set.getConfig() == null ? null : set.getConfig().getName();
        if (name == null) return false;
        ModelPackManager mpm = ModelPackManager.INSTANCE;
        mpm.modelSetMapLock.readLock().lock();
        try {
            for (Map<ResourceType, Map<String, ResourceSet>> maps : java.util.List.of(mpm.allModelSetMap, mpm.smpModelSetMap)) {
                for (Map<String, ResourceSet> m : maps.values()) {
                    if (m.get(name) == set) return true;
                }
            }
            return false;
        } finally {
            mpm.modelSetMapLock.readLock().unlock();
        }
    }

    public static String summary() {
        return String.format("[RTM memory] lazy model construct %s: %d sets deferred, %d constructed on first use (%d in the background), %d failed",
                enabled() ? "on" : "off", DEFERRED.get(), CONSTRUCTED.get(), BACKGROUND.get(), FAILED_COUNT.get());
    }
}
