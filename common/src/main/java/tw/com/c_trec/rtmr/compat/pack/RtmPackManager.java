package tw.com.c_trec.rtmr.compat.pack;

import tw.com.c_trec.rtmr.fixrtm.io.BuiltinModelPack;
import com.anatawa12.fixRtm.io.FIXFileLoader;
import com.anatawa12.fixRtm.io.FIXModelPack;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.init.ModelPackLoadThread;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.fabricmc.api.EnvType;
import dev.architectury.platform.Platform;
import net.minecraft.server.MinecraftServer;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * add-on pack list, enable / order, and the staged in-game pack
 * reload. The pack screen, multiplayer resend and OP commands use the public API here.
 *
 * <h2>Reload</h2>
 * <ol>
 *   <li>Background thread: {@link FIXFileLoader#rescan()} (new / removed zips are found; unchanged ones stay open),
 *       {@link ModelPackManager#beginStaging()}, then the normal json registration + parallel construction
 *       ({@link ModelPackLoadThread} in reload mode) into the staging maps. Meanwhile every object keeps rendering /
 *       ticking with the current sets.</li>
 *   <li>Commit at a safe point ({@link Platform#commit}): integrated server = on the server thread while the client
 *       thread waits for it; client without integrated server = client thread; dedicated server = server thread. One
 *       step: the maps are swapped and {@link ModelPackManager#generation} incremented.</li>
 *   <li>After the commit ({@link Platform#afterCommit}, client): multiplayer name map rebuilt, display lists of the
 *       replaced sets deleted, textures of removed packs released, resource reload (new textures / sounds; stops
 *       sounds streaming from the old packs), then the packs that are no longer used are closed (the files can be
 *       deleted / renamed). The resource reload is skipped when the changed pack files are only textures and files
 *       that Minecraft's reload does not read (RTMPackResources#changesSince): the registered changed textures are
 *       loaded again instead. A full reload ({@code full}: pack manager button,
 *       {@code /rtm packs reload full}) always runs the resource reload.</li>
 * </ol>
 * A failed reload keeps the current sets. Requests during a reload are merged into one more reload after it (a full
 * one when any of them asked for it).
 *
 * <h2>Threads</h2>
 * Progress callbacks run on the reload thread; completion futures / listeners complete on the thread that finished
 * the reload (client: the client thread, server: the server thread).
 */
public final class RtmPackManager {
    private RtmPackManager() {
    }

    // ------------------------------------------------------------------ API types

    /**
     * One pack. {@code order}: position in the enabled list (0 = top = highest priority), -1 when disabled.
     * {@code modelCount} / {@code errorCount} / {@code failedModels}: from the last completed load (0 / empty for a pack
     * that did not load). Built-in content is listed first with {@code builtin = true} (always enabled).
     * {@code serverPack}: a pack received from the server this client is on (id {@code server:<name>}); {@code required}:
     * the server does not let players turn it off.
     */
    public record PackInfo(String id, File file, String displayName, boolean builtin, boolean enabled, int order,
                           boolean present, int modelCount, int errorCount, List<PackLoadReport.Failure> failedModels,
                           boolean serverPack, boolean required) {
    }

    /** progress: stage 0 = rescan, then the load thread's bars (bar 0 = stage, bar 1 = item) */
    public record Status(int bar, int value, int max, String label) {
    }

    public record Result(boolean success, int generation, long millis, int packFiles, int modelSets, int loadErrors,
                         int failedModels, String message) {
    }

    /**
     * How a reload is committed on one side. Client: {@code PackReloadClient}; server: {@link ServerPlatform}.
     */
    public interface Platform {
        EnvType side();

        /** runs {@code commit} at a safe point and returns when it ran (called on the reload thread) */
        void commit(Runnable commit) throws Exception;

        /**
         * after the commit (called on the reload thread): side specific clean-up; the future completes when the
         * replaced packs can be closed
         */
        CompletableFuture<Void> afterCommit(int replacedGeneration, Set<FIXModelPack> packsBefore, boolean fullResources);

        /** runs on the thread that should see the completion (client / server thread) */
        void execute(Runnable r);

        /**
         * true when nothing uses the current sets (client on the title screen: no world, no connection). The reload then
         * drops them before building the new ones (as the AppleExtended reload did) instead of holding both: a large pack
         * set needs about twice the memory while both exist.
         */
        default boolean canDropCurrentSets() {
            return false;
        }
    }

    /** dedicated (or integrated) server: commit on the server thread */
    public static final class ServerPlatform implements Platform {
        private final MinecraftServer server;

        public ServerPlatform(MinecraftServer server) {
            this.server = server;
        }

        @Override
        public EnvType side() {
            return dev.architectury.platform.Platform.getEnv();
        }

        @Override
        public void commit(Runnable commit) throws Exception {
            if (this.server.isSameThread()) {
                commit.run();
            } else {
                this.server.submit(commit).get();
            }
        }

        @Override
        public CompletableFuture<Void> afterCommit(int replacedGeneration, Set<FIXModelPack> packsBefore, boolean fullResources) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void execute(Runnable r) {
            this.server.execute(r);
        }
    }

    // ------------------------------------------------------------------ multiplayer

    /** C2S notice (PacketNotice): a joined client reloaded its packs and asks for the model list again */
    public static final String REQUEST_MODEL_SETS = "rtmRequestModelSets";
    public static final long REQUEST_INTERVAL_MS = 5000L;
    private static final Map<java.util.UUID, Long> LAST_LIST_REQUEST = new HashMap<>();

    /** server: accepts one list request per player per {@link #REQUEST_INTERVAL_MS} */
    public static synchronized boolean acceptListRequest(java.util.UUID player, long now) {
        Long last = LAST_LIST_REQUEST.get(player);
        if (last != null && now - last < REQUEST_INTERVAL_MS) return false;
        if (LAST_LIST_REQUEST.size() > 256) LAST_LIST_REQUEST.values().removeIf(t -> now - t >= REQUEST_INTERVAL_MS);
        LAST_LIST_REQUEST.put(player, now);
        return true;
    }

    /** whether this server sends model lists to its players (dedicated server or LAN-opened world), server thread */
    public static boolean sendsModelLists(MinecraftServer server) {
        return server.isDedicatedServer() || server.isPublished();
    }

    /**
     * After a successful reload of this server's packs (dedicated server, or a LAN host's integrated server): the
     * model list is sent again to every connected player except the host (clear + PacketModelSet... + SentAllModels).
     */
    public static void installServerListResend() {
        addReloadListener(result -> {
            if (!result.success()) return;
            MinecraftServer server = jp.ngt.ngtlib.util.NGTUtil.getServer();
            if (server == null) return;
            server.execute(() -> {
                if (!sendsModelLists(server)) return;
                int n = 0;
                for (net.minecraft.server.level.ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (server.isSingleplayerOwner(p.getGameProfile())) continue;
                    ModelPackManager.INSTANCE.sendModelSetsToClient(p);
                    ++n;
                }
                RTMCore.LOGGER.info("[packmgr] model list sent again to {} player(s)", n);
            });
        });
    }

    // ------------------------------------------------------------------ state

    private static volatile Platform clientPlatform;
    private static final List<Consumer<Result>> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Object LOCK = new Object();
    private static boolean running;
    /** a request that arrived during a reload: one more reload after it (futures of all such requests) */
    private static CompletableFuture<Result> queued;
    private static Platform queuedPlatform;
    private static Consumer<Status> queuedProgress;
    private static boolean queuedFull;
    private static volatile Result lastResult;
    /** last progress of the running reload (any caller), for progress screens polling on the render thread */
    private static volatile Status currentStatus;

    public static Status currentStatus() {
        return currentStatus;
    }
    /** per pack file path: model count / failures of the last completed load */
    private static volatile Map<String, int[]> modelCounts = Map.of();

    /** client initialisation installs the client side ({@code PackReloadClient}) */
    public static void setClientPlatform(Platform platform) {
        clientPlatform = platform;
    }

    public static PackLoadMode mode() {
        return PackLoadMode.current();
    }

    public static boolean isReloading() {
        synchronized (LOCK) {
            return running;
        }
    }

    public static Result lastResult() {
        return lastResult;
    }

    /** called after every completed reload (success or failure); phase 2: resend model lists to players */
    public static void addReloadListener(Consumer<Result> listener) {
        LISTENERS.add(listener);
    }

    // ------------------------------------------------------------------ pack list

    /**
     * The packs of the current mode. RESOURCEPACKS: built-in content, then the enabled packs (top first, including
     * enabled ids whose file is missing: present = false), then the other packs in the folder (disabled,
     * alphabetical). MODS: built-in content and the packs found in mods/ (all enabled, not reorderable). Lists files
     * only; no pack is opened.
     */
    public static List<PackInfo> listPacks() {
        List<PackInfo> list = new ArrayList<>();
        Map<String, int[]> counts = modelCounts;
        if (counts.isEmpty() && ModelPackManager.INSTANCE.modelConstructed && !isReloading()) {
            updateModelCounts(); // the start-up load
            counts = modelCounts;
        }
        Map<String, List<PackLoadReport.Failure>> failures = failuresByPack();
        // RTM's own built-in content, then the add-ons' (mod jars with their own rtm_builtin/ content)
        for (FIXModelPack p : FIXFileLoader.INSTANCE.getAllModelPacks()) {
            if (!(p instanceof BuiltinModelPack b)) continue;
            if (b.isRtm()) list.add(0, info("builtin", b.getFile(), "RTM built-in", true, true, -1, true, counts, failures));
            else list.add(info("builtin:" + b.getFile().getName(), b.getFile(), displayName(b.getFile()) + " (built-in)", true, true, -1, true, counts, failures));
        }
        // RTMR server packs: the packs of the server this client is on (all of them, turned off or not)
        for (tw.com.c_trec.rtmr.serverpack.VirtualServerPack p : tw.com.c_trec.rtmr.serverpack.ServerPacks.received()) {
            boolean on = tw.com.c_trec.rtmr.serverpack.ServerPacks.active().contains(p);
            PackInfo i = info(tw.com.c_trec.rtmr.serverpack.ServerPackSettings.SERVER + p.name(), p.getFile(), p.name().replaceFirst("(?i)\\.(zip|jar)$", ""),
                    false, on, -1, true, counts, failures);
            list.add(new PackInfo(i.id(), i.file(), i.displayName(), false, on, -1, true, i.modelCount(), i.errorCount(), i.failedModels(),
                    true, tw.com.c_trec.rtmr.serverpack.ServerPacks.isRequired(p.name())));
        }
        if (PackLoadMode.current() == PackLoadMode.RESOURCEPACKS) {
            File dir = PackSelection.packDir();
            List<String> enabled = PackSelection.enabled();
            for (int i = 0; i < enabled.size(); ++i) {
                File f = new File(dir, enabled.get(i));
                list.add(info(enabled.get(i), f, displayName(f), false, true, i, PackSelection.isPackFile(f), counts, failures));
            }
            for (String id : PackSelection.folderPacks()) {
                if (enabled.contains(id)) continue;
                File f = new File(dir, id);
                list.add(info(id, f, displayName(f), false, false, -1, true, counts, failures));
            }
        } else {
            List<File> files = new ArrayList<>();
            for (FIXModelPack p : FIXFileLoader.INSTANCE.getAllModelPacks()) {
                if (!(p instanceof BuiltinModelPack)) files.add(p.getFile());
            }
            files.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (File f : files) {
                list.add(info(f.getName(), f, displayName(f), false, true, -1, f.exists(), counts, failures));
            }
        }
        return list;
    }

    private static PackInfo info(String id, File file, String name, boolean builtin, boolean enabled, int order,
                                 boolean present, Map<String, int[]> counts, Map<String, List<PackLoadReport.Failure>> failures) {
        int[] c = counts.get(file.getAbsolutePath());
        List<PackLoadReport.Failure> f = failures.getOrDefault(file.getName(), List.of());
        return new PackInfo(id, file, name, builtin, enabled, order, present, c == null ? 0 : c[0], f.size(), f, false, false);
    }

    private static Map<String, List<PackLoadReport.Failure>> failuresByPack() {
        Map<String, List<PackLoadReport.Failure>> map = new HashMap<>();
        for (PackLoadReport.Failure f : PackLoadReport.getFailedModels()) {
            String pack = f.pack();
            int slash = Math.max(pack.lastIndexOf('/'), pack.lastIndexOf('\\'));
            map.computeIfAbsent(pack.substring(slash + 1), k -> new ArrayList<>()).add(f);
        }
        return map;
    }

    public static String displayName(File f) {
        return f.isFile() ? PackFileNames.stripArchiveExtension(f.getName()) : f.getName();
    }

    /** enabled packs, top (highest priority) first; RESOURCEPACKS mode. Not saved or applied until {@link #apply}. */
    public static void setEnabledPacks(List<String> idsTopFirst) {
        PackSelection.setEnabled(idsTopFirst);
    }

    /** saves rtm_modelpacks.json and reloads the packs of this side (client, or the running server) */
    public static CompletableFuture<Result> apply(Consumer<Status> progress) {
        return apply(progress, false);
    }

    /** {@code full}: Minecraft's resource reload runs whatever changed (pack manager "full reload" button) */
    public static CompletableFuture<Result> apply(Consumer<Status> progress, boolean full) {
        PackSelection.save();
        return reload(progress, full);
    }

    /** reloads the packs of this side: the client (with its integrated server) on a client, else the running server */
    public static CompletableFuture<Result> reload(Consumer<Status> progress) {
        return reload(progress, false);
    }

    /** {@code full}: Minecraft's resource reload runs whatever changed ({@code /rtm packs reload full}) */
    public static CompletableFuture<Result> reload(Consumer<Status> progress, boolean full) {
        Platform platform = clientPlatform;
        if (platform == null) {
            MinecraftServer server = jp.ngt.ngtlib.util.NGTUtil.getServer();
            if (server == null) {
                return CompletableFuture.completedFuture(new Result(false, ModelPackManager.INSTANCE.generation, 0, 0, 0, 0, 0, "no client or server to reload"));
            }
            platform = new ServerPlatform(server);
        }
        return start(platform, progress, false, full);
    }

    /** server-side entry (dedicated server; phase 2 OP command): reload the server's packs */
    public static CompletableFuture<Result> reloadServer(MinecraftServer server, Consumer<Status> progress) {
        return reloadServer(server, progress, false);
    }

    public static CompletableFuture<Result> reloadServer(MinecraftServer server, Consumer<Status> progress, boolean full) {
        return start(new ServerPlatform(server), progress, false, full);
    }

    /** AppleExtended title-screen "ReLoad Packs": same reload, with the 1.12 Swing progress window */
    public static CompletableFuture<Result> reloadWithWindow() {
        Platform platform = clientPlatform;
        return platform == null ? reload(null) : start(platform, null, true, false);
    }

    /**
     * {@code ModelPack/packLoadMode} changed (RTMConfig#syncConfig): the folder is created for RESOURCEPACKS, and the
     * packs are reloaded at once (after the start-up load if that is still running).
     */
    public static void onModeChanged(PackLoadMode old, PackLoadMode now) {
        RTMCore.LOGGER.info("[packmgr] pack load mode {} -> {}", old.configValue, now.configValue);
        if (now == PackLoadMode.RESOURCEPACKS) {
            PackSelection.ensureDir();
            PackSelection.reloadFromDisk();
        }
        if (ModelPackManager.INSTANCE.modelConstructed) {
            reload(null);
        } else {
            Thread t = new Thread(() -> {
                try {
                    while (!ModelPackManager.INSTANCE.modelConstructed) {
                        Thread.sleep(500L);
                    }
                    reload(null);
                } catch (InterruptedException ignored) {
                    // RTM never interrupts this thread; an interrupt drops the deferred reload
                }
            }, "RTM pack reload (after start-up)");
            tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.lower(t); // below normal
            t.setDaemon(true);
            t.start();
        }
    }

    // ------------------------------------------------------------------ reload

    private static CompletableFuture<Result> start(Platform platform, Consumer<Status> progress, boolean window, boolean full) {
        CompletableFuture<Result> future;
        synchronized (LOCK) {
            if (running) {
                if (queued == null) queued = new CompletableFuture<>();
                queuedPlatform = platform;
                queuedProgress = progress;
                queuedFull |= full; // merged requests: full when any of them asked for it
                return queued;
            }
            running = true;
            future = new CompletableFuture<>();
        }
        Thread t = new Thread(() -> run(platform, progress, window, full, future), "RTM pack reload");
        tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.lower(t);
        t.setDaemon(true);
        t.start();
        return future;
    }

    private static void run(Platform platform, Consumer<Status> progress, boolean window, boolean full, CompletableFuture<Result> future) {
        long start = System.currentTimeMillis();
        Result result;
        ModelPackManager mpm = ModelPackManager.INSTANCE;
        try {
            status(progress, 0, 0, 0, "rtm.packmgr.stage.scan");
            Set<FIXModelPack> before = Collections.newSetFromMap(new IdentityHashMap<>());
            before.addAll(FIXFileLoader.INSTANCE.getAllModelPacks());
            FIXFileLoader.rescan();
            PackLoadReport.resetForReload();
            mpm.beginStaging();
            boolean dropped = platform.canDropCurrentSets();
            if (dropped) {
                mpm.dropCurrentSets();
                RTMCore.LOGGER.info("[packmgr] no world in use: the current model sets are dropped before loading");
            }
            ModelPackLoadThread load = new ModelPackLoadThread(platform.side(), window,
                    (bar, value, max, label) -> status(progress, bar, value, max, label));
            load.start();
            load.join();
            if (load.isReloadFailed() || !mpm.isStaging()) {
                mpm.abortStaging();
                mpm.modelConstructed = true;
                result = new Result(false, mpm.generation, System.currentTimeMillis() - start, FIXFileLoader.INSTANCE.getAllModelPacks().size(),
                        count(), PackLoadReport.getErrors().size(), PackLoadReport.getFailedModels().size(),
                        "reload failed; the previous model sets stay (see the log)");
                RTMCore.LOGGER.error("[packmgr] {}", result.message());
            } else {
                status(progress, 0, 0, 0, "rtm.packmgr.stage.apply");
                int[] replaced = new int[1];
                platform.commit(() -> replaced[0] = mpm.commitStaging());
                mpm.modelConstructed = true;
                updateModelCounts();
                status(progress, 0, 0, 0, "rtm.packmgr.stage.resources");
                platform.afterCommit(replaced[0], before, full).get();
                int closed = FIXFileLoader.closeRetired();
                result = new Result(true, mpm.generation, System.currentTimeMillis() - start, FIXFileLoader.INSTANCE.getAllModelPacks().size(),
                        count(), PackLoadReport.getErrors().size(), PackLoadReport.getFailedModels().size(), "ok");
                RTMCore.LOGGER.info("[packmgr] reload done in {} ms: mode {}, {} pack files, {} model sets, generation {}, closed {} pack(s)",
                        result.millis(), FIXFileLoader.getLoadedMode().configValue, result.packFiles(), result.modelSets(),
                        result.generation(), closed);
                PackLoadReport.logSummary();
            }
        } catch (Throwable t) {
            // a reload runs pack scripts; whatever fails, the previous sets stay and the request is answered
            if (mpm.isStaging()) mpm.abortStaging();
            mpm.modelConstructed = true;
            NGTLog.debug("[packmgr] reload failed: " + t);
            RTMCore.LOGGER.error("[packmgr] reload failed", t);
            result = new Result(false, mpm.generation, System.currentTimeMillis() - start, 0, count(), 0, 0, String.valueOf(t));
            if (t instanceof VirtualMachineError vme) {
                finish(platform, future, result);
                throw vme;
            }
        }
        finish(platform, future, result);
    }

    private static void finish(Platform platform, CompletableFuture<Result> future, Result result) {
        lastResult = result;
        CompletableFuture<Result> next;
        Platform nextPlatform;
        Consumer<Status> nextProgress;
        boolean nextFull;
        synchronized (LOCK) {
            next = queued;
            nextPlatform = queuedPlatform;
            nextProgress = queuedProgress;
            nextFull = queuedFull;
            queued = null;
            queuedPlatform = null;
            queuedProgress = null;
            queuedFull = false;
            if (next != null) {
                // stays running: the queued request starts right away
                Thread t = new Thread(() -> run(nextPlatform, nextProgress, false, nextFull, next), "RTM pack reload");
                tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.lower(t);
                t.setDaemon(true);
                t.start();
            } else {
                running = false;
            }
        }
        platform.execute(() -> {
            for (Consumer<Result> l : LISTENERS) {
                try {
                    l.accept(result);
                } catch (Throwable t) {
                    // the future below must complete for everyone waiting on the reload
                    RTMCore.LOGGER.error("[packmgr] reload listener", t);
                }
            }
            future.complete(result);
        });
    }

    private static void status(Consumer<Status> progress, int bar, int value, int max, String label) {
        currentStatus = new Status(bar, value, max, label);
        if (progress == null) return;
        try {
            progress.accept(new Status(bar, value, max, label));
        } catch (RuntimeException e) {
            RTMCore.LOGGER.error("[packmgr] progress callback", e);
        }
    }

    private static int count() {
        int n = 0;
        for (Map<String, ResourceSet> m : ModelPackManager.INSTANCE.allModelSetMap.values()) n += m.size();
        return n;
    }

    /** model sets per pack file of the current sets (config file path under the pack path) */
    public static void updateModelCounts() {
        List<File> roots = new ArrayList<>();
        for (FIXModelPack p : FIXFileLoader.INSTANCE.getAllModelPacks()) roots.add(p.getFile().getAbsoluteFile());
        Map<String, int[]> counts = new HashMap<>();
        for (Map.Entry<ResourceType, Map<String, ResourceSet>> e : ModelPackManager.INSTANCE.allModelSetMap.entrySet()) {
            for (ResourceSet set : e.getValue().values()) {
                File src = set.getConfig() == null ? null : set.getConfig().file;
                if (src == null) continue;
                String path = src.getAbsolutePath();
                for (File root : roots) {
                    String r = root.getPath();
                    if (path.startsWith(r) && path.length() > r.length()
                            && (path.charAt(r.length()) == File.separatorChar || path.charAt(r.length()) == '/')) {
                        counts.computeIfAbsent(r, k -> new int[1])[0]++;
                        break;
                    }
                }
            }
        }
        modelCounts = counts;
    }
}
