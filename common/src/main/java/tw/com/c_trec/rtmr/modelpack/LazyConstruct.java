package tw.com.c_trec.rtmr.modelpack;

import com.anatawa12.fixRtm.rtm.modelpack.ModelState;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.fabricmc.api.EnvType;
import net.minecraft.world.phys.Vec3;

import java.io.File;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lazy model construction, to save memory and loading time. Unless rtm.cfg ModelPack / lazyModelConstruct is false
 * (-Drtm.mem.lazyConstruct=true turns it on whatever the file says) the client's pack load registers every model set
 * (lists, commands, the multiplayer model list and saving are unchanged) but does not construct the
 * {@link ModelSetBase} sets. A set is constructed the first time something needs it ({@link #ensure}):
 * <ul>
 *   <li>{@link ModelPackManager#getResourceSet}: a set that fails to construct is logged and removed like a set that
 *   failed at load, and the caller gets the dummy set;</li>
 *   <li>{@link ModelPackManager#getModelList} constructs the whole list. The model selection screen and the rail
 *   creative tab use {@link ModelPackManager#getModelListUnconstructed} and construct a button's set when it is drawn;</li>
 *   <li>a multiplayer client constructs the sets with collisionParts to send their collision faces to the server.</li>
 * </ul>
 * Dedicated servers (constructOnServer) and dummy sets are not affected. A set is constructed on the thread that first
 * needs it, except on the client main thread, which hands it to a background thread and draws nothing meanwhile
 * ({@link #readyOrRequest}); that thread constructs first what reaches the player first. Texture preloading (preloadTextures) only covers the sets constructed at load.
 */
public final class LazyConstruct {
    /** ResourceSet#lazyState */
    public static final byte READY = 0, PENDING = 1, CONSTRUCTING = 2, FAILED = 3;

    private static final boolean FORCED = Boolean.getBoolean("rtm.mem.lazyConstruct");
    private static final AtomicInteger DEFERRED = new AtomicInteger(), CONSTRUCTED = new AtomicInteger(), FAILED_COUNT = new AtomicInteger();
    /** generation of the set being constructed lazily on this thread (ModelPackManager#loadModel), else null */
    private static final ThreadLocal<Integer> GENERATION = new ThreadLocal<>();
    private static final AtomicLong CONSTRUCT_NANOS = new AtomicLong();
    /** the set that took longest to construct; guarded by CONSTRUCT_NANOS */
    private static String slowestName = "-";
    private static long slowestNanos;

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

    /** {@code set} waits for its first use in place of {@code idle}, whose scripts and model it takes if they still exist then */
    public static void await(ModelSetBase<?> set, ModelSetBase<?> idle) {
        SetUse.replaces(set, idle);
        set.lazyState = PENDING;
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
            long start = System.nanoTime();
            try {
                if (!IdleModelUnload.takeOver(set)) {
                    set.constructOnClient();
                    set.finishConstruct();
                }
                set.state = ModelState.CONSTRUCTED;
                set.lazyState = READY;
                IdleModelUnload.built(set);
                int n = CONSTRUCTED.incrementAndGet();
                noteTime(set.getConfig().getName(), System.nanoTime() - start);
                if (Thread.currentThread() == worker) BACKGROUND.incrementAndGet();
                if (n <= 5 || n % 100 == 0) {
                    RTMCore.LOGGER.info("[RTM memory] constructed on first use: {} ({} so far, thread {})",
                            set.getConfig().getName(), n, Thread.currentThread().getName());
                }
                return true;
            } catch (Throwable t) {
                // constructing runs the set's pack scripts, which never crash the game: the set is dropped instead
                // (a stack overflow included, a script calling itself without end); out of memory etc. still crash
                if (t instanceof VirtualMachineError vme && !(t instanceof StackOverflowError)) {
                    set.lazyState = PENDING;
                    throw vme;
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

    // ------------------------------------------------------------------ background construction
    // the client main thread (render + client ticks) never constructs a set itself
    // through a ResourceState or a model selection button: it asks for it here and gets "not ready" (the object is
    // drawn as nothing) until one low-priority daemon thread has constructed it. The set is asked for as soon as a
    // ResourceState is read (chunk / entity load), which is before the object is on screen, and the thread takes the
    // set whose object reaches the player first (ModelApproach), so a set is usually ready before it is first drawn.
    // Every other thread (integrated server, pack load) and every other caller (getModelList, the work bench,
    // commands, the collision upload) still constructs synchronously through ensure, so gameplay is unchanged.

    /**
     * the sets asked for and not constructed yet (the one the background thread is working on included), each with
     * the objects that wait for it; guarded by itself
     */
    private static final Map<ResourceSet<?>, Waiting> WAITING = new HashMap<>();

    private static final class Waiting {
        final ModelApproach approach = new ModelApproach();
        /** asked for without an object of the client world: a screen or an item, which is in front of the player now */
        boolean byScreen;
    }
    /**
     * name of the stand-in set handed out for a set still being built: one fixRTM dummy per type that draws nothing
     * (DummyModelObject), made by the background thread while the packs load
     */
    public static final String STAND_IN_NAME = "rtmr_lazy_building";
    private static final AtomicInteger BACKGROUND = new AtomicInteger();

    /**
     * the stand-in set: its texture types (sign board, flag, railroad sign) have no texture of that name, their renderers
     * skip it (else each draw asks for the missing file)
     */
    public static boolean isStandIn(jp.ngt.rtm.modelpack.modelset.ResourceSet<?> set) {
        return set != null && set.isDummy() && set.getConfig() != null && STAND_IN_NAME.equals(set.getConfig().getName());
    }
    private static volatile Thread worker;

    /**
     * Client main thread: true when the set can be used now; otherwise false without waiting (the set is queued for
     * the background thread unless it failed). Other threads: {@link #ensure}.
     */
    public static boolean readyOrRequest(ResourceSet<?> set) {
        return readyOrRequest(set, null);
    }

    /** {@link #readyOrRequest(ResourceSet)} for the entity / block entity {@code owner} (null: a screen or an item) */
    public static boolean readyOrRequest(ResourceSet<?> set, Object owner) {
        if (set == null) return true;
        byte s = set.lazyState;
        if (s == READY) {
            if (set instanceof ModelSetBase<?> model) model.use.asked();
            return true;
        }
        if (s == FAILED) return false;
        if (!onClientMainThread()) return ensure(set);
        // this thread is constructing the set itself (ensure from a synchronous caller re-entered): as ensure
        if (s == CONSTRUCTING && Thread.holdsLock(set)) return true;
        request(set, owner);
        return set.lazyState == READY;
    }

    private static boolean onClientMainThread() {
        // sets are only deferred on a client (defer), so the client classes are there
        return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
    }

    private static void request(ResourceSet<?> set, Object owner) {
        synchronized (WAITING) {
            Waiting w = WAITING.get(set);
            boolean added = w == null;
            if (added) {
                w = new Waiting();
                WAITING.put(set, w);
            }
            if (owner == null || ModelApproach.isGone(owner)) w.byScreen = true;
            else w.approach.add(owner);
            if (added) {
                startWorker();
                WAITING.notifyAll();
            }
        }
    }

    /**
     * Background thread: the waiting set that is needed first, once there is one. A set asked for by objects that
     * have all left since is not constructed; it is asked for again when one of them comes back.
     */
    private static ResourceSet<?> next() throws InterruptedException {
        synchronized (WAITING) {
            while (true) {
                ResourceSet<?> first = null;
                double firstSeconds = 0.0D;
                Vec3 eye = ModelApproach.playerPosition();
                long now = System.currentTimeMillis();
                for (Iterator<Map.Entry<ResourceSet<?>, Waiting>> it = WAITING.entrySet().iterator(); it.hasNext(); ) {
                    Map.Entry<ResourceSet<?>, Waiting> entry = it.next();
                    Waiting w = entry.getValue();
                    ModelApproach.Sighting seen = w.approach.look(eye, now);
                    if (!w.byScreen && !seen.present() && !seen.waiting()) {
                        it.remove();
                        continue;
                    }
                    double seconds = w.byScreen ? 0.0D : seen.secondsAway();
                    if (first == null || seconds < firstSeconds) {
                        first = entry.getKey();
                        firstSeconds = seconds;
                    }
                }
                if (first != null) return first;
                WAITING.wait();
            }
        }
    }

    private static void done(ResourceSet<?> set) {
        synchronized (WAITING) {
            WAITING.remove(set);
        }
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

    /** a method of its own: a waiting worker does not keep the set it constructed last */
    private static void constructNext() throws InterruptedException {
        ResourceSet<?> set = next();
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

    private static void workerLoop() {
        // the stand-ins first (else the render thread makes one the first time a type is asked for)
        for (ResourceType type : ModelPackManager.INSTANCE.registeredTypes) {
            try {
                com.anatawa12.fixRtm.DummyModelPackManager.getSet(type, STAND_IN_NAME);
            } catch (RuntimeException t) {
                RTMCore.LOGGER.debug("[RTM memory] stand-in set for {} not made: {}", type.name, t.toString());
            }
        }
        while (true) {
            try {
                constructNext();
            } catch (InterruptedException e) {
                return;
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

    private static void noteTime(String name, long nanos) {
        CONSTRUCT_NANOS.addAndGet(nanos);
        synchronized (CONSTRUCT_NANOS) {
            if (nanos > slowestNanos) {
                slowestNanos = nanos;
                slowestName = name;
            }
        }
    }

    public static String summary() {
        String slowest;
        synchronized (CONSTRUCT_NANOS) {
            slowest = slowestName + " " + slowestNanos / 1_000_000L + " ms";
        }
        return String.format("[RTM memory] lazy model construct %s: %d sets deferred, %d constructed on first use (%d in the background) in %d ms (slowest: %s), %d failed",
                enabled() ? "on" : "off", DEFERRED.get(), CONSTRUCTED.get(), BACKGROUND.get(), CONSTRUCT_NANOS.get() / 1_000_000L, slowest, FAILED_COUNT.get());
    }
}
