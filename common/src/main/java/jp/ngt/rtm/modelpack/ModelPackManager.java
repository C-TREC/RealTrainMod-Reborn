/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.modelpack;

import com.anatawa12.fixRtm.DummyModelPackManager;
import com.anatawa12.fixRtm.UtilsKt;
import com.anatawa12.fixRtm.asm.config.MainConfig;
import com.anatawa12.fixRtm.rtm.modelpack.init.UnconstructSetsQueue;
import jp.ngt.ngtlib.io.*;
import tw.com.c_trec.rtmr.ngtlib.io.*;
import jp.ngt.ngtlib.renderer.model.*;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.*;
import tw.com.c_trec.rtmr.modelpack.LazyConstruct;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.block.tt.TimeTableManager;
import jp.ngt.rtm.modelpack.cfg.ModelConfig;
import jp.ngt.rtm.modelpack.cfg.RRSConfig;
import jp.ngt.rtm.modelpack.cfg.ResourceConfig;
import jp.ngt.rtm.modelpack.init.ModelPackLoadThread;
import jp.ngt.rtm.modelpack.init.ProgressStateHolder;
import jp.ngt.rtm.modelpack.init.ProgressStateHolder.ProgressState;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.io.File;
import java.io.IOException;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Constructor;
import java.util.*;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ModelPackManager {
    public static final ModelPackManager INSTANCE = new ModelPackManager();

    private static final Pattern SC_INCLUDE = Pattern.compile("//include <(.+)>");
    private static final String[] ENCODING = {"UTF-8", "SJIS"};

    private final Map<String, ResourceType> typeMap = new HashMap<>(32);
    public final Map<ResourceType, Map<String, ResourceSet>> allModelSetMap = new HashMap<>(256);
    public final Map<ResourceType, Map<String, ResourceSet>> smpModelSetMap = new HashMap<>(256);
    public final Map<String, ResourceSet> dummyMap = new HashMap<>(32);
    public final ReadWriteLock modelSetMapLock = new ReentrantReadWriteLock();
    public final UnconstructSetsQueue unconstructSets = new UnconstructSetsQueue();

    // these were HashMaps in 1.12.2, but fixRTM constructs the model sets on a thread pool. A get() that runs
    // while another thread resizes the map can miss an entry that containsKey() just saw: getResource then returned
    // null and constructOnServer died with an NPE in FIXFileLoader.getInputStream (a start-up hang).
    private final Map<String, IModelNGT> modelCache = new ConcurrentHashMap<>(128);
    private final Map<String, Map<String, ResourceLocation>> resourceCache = new ConcurrentHashMap<>(256);
    private final Map<String, String> scriptCache = new ConcurrentHashMap<>(64);
    public final List<File> fileCache = new ArrayList<>(1024);

    public boolean modelLoaded;
    public volatile boolean modelConstructed;

    // ---- staged pack reload (tw.com.c_trec.rtmr.compat.pack.RtmPackManager) ----
    /**
     * Generation of the model sets in {@link #allModelSetMap}; incremented by {@link #commitStaging()}. A
     * {@link jp.ngt.rtm.modelpack.state.ResourceState} looks its set up again when the generation changed. Stays 0
     * without a pack reload.
     */
    public volatile int generation;
    /** where json registration / failed-set removal write: null = {@link #allModelSetMap} (start-up load) */
    private volatile Map<ResourceType, Map<String, ResourceSet>> loadTarget;
    private volatile int targetGeneration;
    /** model set names a multiplayer server sent ({@link #addModelSetName}), to rebuild {@link #smpModelSetMap} after a reload */
    private final Map<ResourceType, Set<String>> smpNames = new HashMap<>();

    private Map<ResourceType, Map<String, ResourceSet>> target() {
        Map<ResourceType, Map<String, ResourceSet>> t = this.loadTarget;
        return t != null ? t : this.allModelSetMap;
    }

    /** the generation the sets registered now get */
    public int getTargetGeneration() {
        return this.loadTarget != null ? this.targetGeneration : this.generation;
    }

    public boolean isStaging() {
        return this.loadTarget != null;
    }

    /**
     * Starts a staged load: registrations go to new, empty maps while {@link #allModelSetMap} keeps serving the current
     * sets. The caches of the previous load are dropped (the current sets do not use them any more after
     * construction).
     */
    public void beginStaging() {
        this.stagingFaces.set(0L);
        Map<ResourceType, Map<String, ResourceSet>> staging = new HashMap<>();
        for (ResourceType type : this.allModelSetMap.keySet()) {
            staging.put(type, new HashMap<>());
        }
        this.targetGeneration = this.generation + 1;
        this.unconstructSets.resetForReload();
        this.clearCache();
        this.loadTarget = staging;
    }

    /**
     * Title-screen reload (nothing uses the sets): empties the current maps so that the old sets can be collected
     * while the new ones are built; modelConstructed is false until the commit (a world does not open meanwhile).
     */
    public void dropCurrentSets() {
        this.modelSetMapLock.writeLock().lock();
        try {
            for (ResourceType type : new ArrayList<>(this.allModelSetMap.keySet())) {
                this.allModelSetMap.put(type, new HashMap<>());
                this.smpModelSetMap.put(type, new HashMap<>());
            }
            this.modelConstructed = false;
        } finally {
            this.modelSetMapLock.writeLock().unlock();
        }
    }

    /** drops a staged load (failed): the current sets stay */
    public void abortStaging() {
        this.loadTarget = null;
        this.unconstructSets.resetForReload();
        this.clearCache();
    }

    /**
     * Makes the staged sets the current ones in one step. Must run where no other thread reads the maps: on the server
     * thread with the client thread waiting (integrated server), on the client thread without an integrated server,
     * or on the dedicated server thread (see RtmPackManager).
     *
     * @return the generation that was replaced
     */
    public int commitStaging() {
        Map<ResourceType, Map<String, ResourceSet>> staging = this.loadTarget;
        if (staging == null) throw new IllegalStateException("no staged load");
        int old = this.generation;
        this.modelSetMapLock.writeLock().lock();
        try {
            for (Map.Entry<ResourceType, Map<String, ResourceSet>> e : staging.entrySet()) {
                // replaces the value of an existing key: no structural change of the outer map
                this.allModelSetMap.put(e.getKey(), e.getValue());
            }
            this.loadTarget = null;
            this.generation = this.targetGeneration;
            this.liveFaces.set(this.stagingFaces.get());
            this.countedModels.clear();
            ++this.resolveEpoch;
        } finally {
            this.modelSetMapLock.writeLock().unlock();
        }
        return old;
    }

    /**
     * Client connected to a multiplayer server: the server's model names ({@link #addModelSetName}) mapped to the
     * current sets again (after a reload). Names whose set is no longer installed are left out (the objects use the
     * dummy set) and come back when the pack is enabled again.
     */
    public void rebuildSmpMaps() {
        synchronized (this.smpNames) {
            for (Map.Entry<ResourceType, Map<String, ResourceSet>> e : this.smpModelSetMap.entrySet()) {
                Map<String, ResourceSet> rebuilt = new HashMap<>();
                Set<String> names = this.smpNames.get(e.getKey());
                Map<String, ResourceSet> all = this.allModelSetMap.get(e.getKey());
                if (names != null && all != null) {
                    for (String name : names) {
                        ResourceSet set = all.get(name);
                        if (set != null) rebuilt.put(name, set);
                    }
                }
                this.smpModelSetMap.put(e.getKey(), rebuilt);
            }
        }
    }

    private ModelPackManager() {
    }

    public void load(ModelPackLoadThread par1) {
        tw.com.c_trec.rtmr.serverpack.ServerPacks.beginCoverCheck(); // RTMR: server pack models a local pack replaces
        List<File> fileListTemp = NGTFileLoader.findFile((file) -> {
            String path = file.getAbsolutePath();
            String name = file.getName();
            return !path.contains("block") && !path.contains("item") && !name.endsWith(".json");
        });
        this.fileCache.addAll(fileListTemp);

        NGTLog.debug("[ModelPack] Start searching json");
        par1.setBarValue(ProgressStateHolder.BAR_MAIN, ProgressState.SEARCHING_MODEL);
        par1.setBarMaxValue(ProgressStateHolder.BAR_SUB, 0, "Searching...");

        // KaizPatchX picks the json by file name only (ModelPackLoadThread, "Model.*\\.json"); the 1.12 "path contains
        // block / item" exclusion dropped packs whose model names or folders say block
        // (ModelMachine_music_block_sx17.json, hi03Soundblock, blockwall, blockSignalATS-D). Only json named after a
        // registered type are listed (the same check as below), not every json of the scanned jars
        List<File> fileList = NGTFileLoader.findFile((file) -> {
            String name = file.getName();
            int us = name.indexOf('_');
            return us > 0 && name.endsWith(".json") && this.typeMap.containsKey(name.substring(0, us));
        });
        NGTLog.debug("[ModelPack] Find %d json", fileList.size());

        NGTLog.debug("[ModelPack] Start registering json");
        par1.setBarValue(ProgressStateHolder.BAR_MAIN, ProgressState.LOADING_MODEL);
        par1.setBarMaxValue(ProgressStateHolder.BAR_SUB, fileList.size(), "");
        NGTFileLoader.beginArchiveIndex(); // each archive opened once while reading the json (see NGTFileLoader)
        try {
        int count = 0;
        for (File file : fileList) {
            if (!file.getName().contains("_")) {
                continue;
            }
            String typeName = file.getName().split("_")[0];

            par1.setBarValue(ProgressStateHolder.BAR_SUB, count + 1, file.getName());

            if (!this.typeMap.containsKey(typeName)) {
                continue;
            }
            ResourceType type = this.typeMap.get(typeName);

            try {
                this.registerResourceSet(type, file);
            } catch (ModelPackException e) {
                throw e;
            } catch (Throwable e) {
                throw new ModelPackException("Can't load model", file.getAbsolutePath(), e);
            }
            ++count;
        }
        NGTLog.debug("[ModelPack] Register %d json", count);

        par1.setBarValue(ProgressStateHolder.BAR_MAIN, ProgressState.SEARCHING_RRS);
        par1.setBarMaxValue(ProgressStateHolder.BAR_SUB, 0, "Loading...");
        List<File> fileList2 = NGTFileLoader.findFile((file) -> {
            return file.getName().startsWith("rrs_") && file.getName().endsWith(".png");
        });

        par1.setBarValue(ProgressStateHolder.BAR_MAIN, ProgressState.LOADING_RRS);
        par1.setBarMaxValue(ProgressStateHolder.BAR_SUB, fileList2.size(), "");
        count = 0;
        for (File file2 : fileList2) {
            ++count;
            String s1 = file2.getName();
            par1.setBarValue(1, count, s1);
            RRSConfig rrsconfig = new RRSConfig(s1);
            rrsconfig.file = file2;
            this.registerResourceSet(RTMResource.RRS, rrsconfig, "dummy_str");
        }

        TimeTableManager.INSTANCE.load();
        } finally {
            NGTFileLoader.endArchiveIndex();
        }

        par1.loadFinished = true;
        this.modelLoaded = true;
    }

    /** every registered type (incl. sub types), for the stand-in sets */
    public final List<ResourceType> registeredTypes = new java.util.concurrent.CopyOnWriteArrayList<>();

    public void registerType(ResourceType type) {
        this.registeredTypes.add(type);
        boolean isSubType = (type.hasSubType && type.subType != null);
        if (isSubType) {
            ResourceSet dummy = this.getNewModelSet(type, new Class[]{});
            this.dummyMap.put(type.subType, dummy);
            this.unconstructSets.add(dummy);
        } else {
            this.typeMap.put(type.name, type);
            this.allModelSetMap.put(type, new HashMap<String, ResourceSet>());
            this.smpModelSetMap.put(type, new HashMap<String, ResourceSet>());

            ResourceSet dummy = this.getNewModelSet(type, new Class[]{});
            this.dummyMap.put(type.name, dummy);
        }
    }

    public ResourceType getType(String name) {
        return this.typeMap.get(name);
    }

    public String registerResourceSet(ResourceType type, File file) throws IOException {
        List<String> json = NGTText.readText(file, null);
        ResourceConfig resourceconfig = (ResourceConfig) NGTJson.getObjectFromJson(UtilsKt.joinLinesForJsonReading(json), type.cfgClass);
        resourceconfig.file = file;
        return this.registerResourceSet(type, resourceconfig, NGTText.append(json, false));
    }

    public String registerResourceSet(ResourceType type, ResourceConfig cfg, String origJson) {
        cfg.init();
        ResourceSet resourceset = this.getNewModelSet(type, new Class[]{type.cfgClass}, cfg);
        if (resourceset != null) {
            if (!MainConfig.reduceConstructModelLog) {
                NGTLog.debug("Registr resource : %s (%s)", cfg.getName(), type.name);
            } else {
                NGTLog.trace("Registr resource : %s (%s)", cfg.getName(), type.name);
            }
            resourceset.packGeneration = this.getTargetGeneration();
            modelSetMapLock.writeLock().lock();
            try {
                ResourceSet previous = this.target().get(type).put(cfg.getName(), resourceset);
                if (previous != null && previous.getConfig() != null) {
                    tw.com.c_trec.rtmr.serverpack.ServerPacks.noteReplaced(previous.getConfig().file, cfg.file, type.name, cfg.getName());
                }
            } finally {
                modelSetMapLock.writeLock().unlock();
            }
            this.unconstructSets.add(resourceset);
            resourceset.md5 = EncryptedModel.getMD5(EncryptedModel.formatJson(origJson));
            return cfg.getName();
        } else {
            throw new ModelPackException("Failed to create ResourceSet", cfg.getName());
        }
    }

    /**
     * bumped when the sets a ResourceState may resolve to changed: a committed reload, and on a
     * multiplayer client each complete model list from the server (SentAllModels). States resolve again once.
     */
    public volatile int resolveEpoch;

    /** polygon faces of the loaded models (heap estimate before an in-game reload) */
    public final java.util.concurrent.atomic.AtomicLong liveFaces = new java.util.concurrent.atomic.AtomicLong();
    /** models already in {@link #liveFaces}: one that is unloaded and built again counts once */
    private final Set<String> countedModels = ConcurrentHashMap.newKeySet();
    private final java.util.concurrent.atomic.AtomicLong stagingFaces = new java.util.concurrent.atomic.AtomicLong();

    /** rough bytes of the current model data: ~340 bytes per face resident */
    public long estimateModelDataBytes() {
        return this.liveFaces.get() * 340L;
    }

    /** multiplayer client: model names the server uses that are not installed here, "type: name" */
    public List<String> missingSmpNames() {
        List<String> missing = new ArrayList<>();
        synchronized (this.smpNames) {
            for (Map.Entry<ResourceType, Set<String>> e : this.smpNames.entrySet()) {
                Map<String, ResourceSet> all = this.allModelSetMap.get(e.getKey());
                for (String name : e.getValue()) {
                    if (all == null || !all.containsKey(name)) missing.add(e.getKey().name + ": " + name);
                }
            }
        }
        return missing;
    }

    public void sendModelSetsToClient(ServerPlayer player) {
        int i = 0;
        for (Map.Entry<ResourceType, Map<String, ResourceSet>> entry : this.allModelSetMap.entrySet()) {
            for (ResourceSet resourceset : entry.getValue().values()) {
                ResourceConfig resourceconfig = resourceset.getConfig();
                jp.ngt.rtm.RTMCore.NETWORK_WRAPPER.sendTo(new jp.ngt.rtm.network.PacketModelSet(i, (entry.getKey()).name, resourceconfig.getName()), player);
                NGTLog.trace("[RTM] Send model to client : " + resourceconfig.getName());
                ++i;
            }
        }
        com.anatawa12.fixRtm.network.NetworkHandler.sendPacketEPM(new com.anatawa12.fixRtm.network.SentAllModels(), player);
    }

    /**
     * one broken pack must never stop the rest, unlike 1.12: a model set that fails to construct is logged (/rtm packs)
     * and dropped, so lookups get the dummy set as for a model that is not installed. 1.12 handed the exception to a
     * crash report and never finished model loading.
     */
    public void discardFailedSet(ResourceSet set, Throwable t) {
        if (t instanceof VirtualMachineError vme && !(t instanceof StackOverflowError)) {
            // out of memory etc. is not a broken pack: crash as 1.12 did instead of skipping every remaining model; a
            // stack overflow is a pack script calling itself without end, so only that model is skipped
            throw vme;
        }
        String name = set.getConfig() == null ? "?" : set.getConfig().getName();
        File file = set.getConfig() == null ? null : set.getConfig().file;
        tw.com.c_trec.rtmr.compat.pack.PackLoadReport.error("Constructing model " + name
                + (file == null ? "" : " (source file: " + file + ")") + "; the model is skipped", t);
        String typeName = "?";
        modelSetMapLock.writeLock().lock();
        try {
            for (Map.Entry<ResourceType, Map<String, ResourceSet>> e : this.target().entrySet()) {
                if (e.getValue().remove(name, set)) {
                    typeName = e.getKey().name;
                }
            }
        } finally {
            modelSetMapLock.writeLock().unlock();
        }
        // listed by pack in the log when loading finishes, and noticed once on the first world join (RTMClient)
        tw.com.c_trec.rtmr.compat.pack.PackLoadReport.failedModel(name, typeName, file, t);
    }

    public void addModelSetName(int count, String typeName, String name) {
        assert NGTUtil.isSMP() && !NGTUtil.isServer();
        if (count == 0) {
            for (Map<String, ResourceSet> map : this.smpModelSetMap.values()) {
                map.clear();
            }
        }

        ResourceType type = this.typeMap.get(typeName);
        // the names are kept to map them to the new sets after a pack reload (rebuildSmpMaps)
        synchronized (this.smpNames) {
            if (count == 0) {
                this.smpNames.clear();
            }
            if (type != null) {
                this.smpNames.computeIfAbsent(type, k -> new LinkedHashSet<>()).add(name);
            }
        }
        ResourceSet modelSet = this.allModelSetMap.get(type).get(name);
        if (modelSet != null) {
            this.smpModelSetMap.get(type).put(name, modelSet);
            NGTLog.debug("[RTM] Add model to SMP map : " + name);

            if (modelSet instanceof ModelSetBase) {
                // 1.12: CollisionHelper.INSTANCE.syncCollisionObj(type, (ModelSetBase) modelSet); inlined here because
                // the GetCollisionBoxesEvent side of CollisionHelper is mixin.CollisionPartsMixin
                final ModelSetBase set = (ModelSetBase) modelSet;
                if (set.lazyState != 0) {
                    // the set is not constructed yet. Its collision faces (the groups listed in collisionParts) are
                    // sent as they would have been at load: constructed for it on a background thread first. Without
                    // collisionParts a constructed set sends no face.
                    String[] parts = ((jp.ngt.rtm.modelpack.cfg.ModelConfig) set.getConfig()).collisionParts;
                    if (parts != null && parts.length > 0) {
                        Thread thread = new Thread() {
                            @Override
                            public void run() {
                                if (tw.com.c_trec.rtmr.modelpack.LazyConstruct.ensure(set) && set.getCollisionObj() != null) {
                                    set.getCollisionObj().syncCollisionObj(type, set, this);
                                }
                            }
                        };
                        tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.lower(thread);
                        thread.start();
                    }
                } else if (set.getCollisionObj() != null) {
                    Thread thread = new Thread() {
                        @Override
                        public void run() {
                            set.getCollisionObj().syncCollisionObj(type, set, this);
                        }
                    };
                    // below normal, like the other pack-loading threads
                    tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.lower(thread);
                    thread.start();
                }
            }
        }
    }

    private ResourceSet getNewModelSet(ResourceType type, Class[] parameterTypes, Object... parameters) {
        try {
            Constructor cons0 = type.setClass.getConstructor(parameterTypes);
            return (ResourceSet) cons0.newInstance(parameters);
        } catch (ReflectiveOperationException e) {
            String name = "";
            if (parameters.length > 0) {
                name = ((ResourceConfig) parameters[0]).getName();
            }
            throw new ModelPackException("On construct ModelSet", name, e);
        }
    }

    public <T extends ResourceSet> T getResourceSet(ResourceType type, String name) {
        return this.getResourceSet(type, name, false, null);
    }

    /**
     * {@link #getResourceSet} for a {@link jp.ngt.rtm.modelpack.state.ResourceState}:
     * on the client main thread a set that is not constructed yet is queued for the background thread and the dummy
     * type's stand-in set is returned meanwhile (drawn as nothing, LazyConstruct#STAND_IN_NAME) instead of constructing it now.
     * {@code owner} is the entity / block entity the state belongs to (null: an item or a screen); the sets of the
     * objects nearest to the player are constructed first.
     */
    public <T extends ResourceSet> T getResourceSetNoWait(ResourceType type, String name, @org.jetbrains.annotations.Nullable Object owner) {
        return this.getResourceSet(type, name, true, owner);
    }

    /**
     * the registered set even if it is not constructed yet, for reading its config only; null when there is none (or it
     * failed to construct)
     */
    public @org.jetbrains.annotations.Nullable ResourceSet getResourceSetUnconstructed(ResourceType type, String name) {
        ResourceType resourcetype = type.parent != null ? type.parent : type;
        boolean flag = NGTUtil.isSMP() && !NGTUtil.isServer();
        Map<ResourceType, Map<String, ResourceSet>> map = flag ? this.smpModelSetMap : this.allModelSetMap;
        ResourceSet t = map.get(resourcetype).get(name);
        return t == null || t.lazyState == tw.com.c_trec.rtmr.modelpack.LazyConstruct.FAILED ? null : t;
    }

    private <T extends ResourceSet> T getResourceSet(ResourceType type, String name, boolean noWait, Object owner) {
        ResourceType resourcetype = type;
        if (type.parent != null) {
            resourcetype = type.parent;
        }

        boolean flag = NGTUtil.isSMP() && !NGTUtil.isServer();
        Map<ResourceType, Map<String, ResourceSet>> map = flag ? this.smpModelSetMap : this.allModelSetMap;
        T t = (T) map.get(resourcetype).get(name);
        if (t == null) {
            if (flag && tw.com.c_trec.rtmr.serverpack.ServerPacks.isDownloading()) {
                // RTMR server packs: the set may come with the packs still being downloaded; drawn as nothing until
                // then (states resolve again after the pack reload)
                return (T) DummyModelPackManager.getSet(type, tw.com.c_trec.rtmr.modelpack.LazyConstruct.STAND_IN_NAME);
            }
            return (T) DummyModelPackManager.getSet(type, name);
        }
        // constructed on first use; one that fails is dropped like at load
        if (t.lazyState != 0 && !(noWait ? tw.com.c_trec.rtmr.modelpack.LazyConstruct.readyOrRequest(t, owner)
                : tw.com.c_trec.rtmr.modelpack.LazyConstruct.ensure(t))) {
            if (t.lazyState != tw.com.c_trec.rtmr.modelpack.LazyConstruct.FAILED) {
                // still being built in the background: the type's stand-in (a fixRTM dummy that draws nothing, made
                // once per type by the background thread), not a "missing model" box made for this name on this thread
                return (T) DummyModelPackManager.getSet(type, tw.com.c_trec.rtmr.modelpack.LazyConstruct.STAND_IN_NAME);
            }
            return (T) DummyModelPackManager.getSet(type, name);
        }
        if (t instanceof ModelSetBase<?> model) model.use.asked();
        return t;
    }

    /**
     * client thread: the registered set {@code idle} is replaced by a new one of its config that is constructed on its
     * next use ({@link tw.com.c_trec.rtmr.modelpack.IdleModelUnload}). False when it is not registered any more.
     */
    public boolean replaceIdleSet(ModelSetBase<?> idle) {
        String name = idle.getConfig().getName();
        this.modelSetMapLock.writeLock().lock();
        try {
            for (Map.Entry<ResourceType, Map<String, ResourceSet>> e : this.allModelSetMap.entrySet()) {
                if (e.getValue().get(name) != idle) continue;
                ResourceType type = e.getKey();
                ModelSetBase<?> waiting = (ModelSetBase<?>) this.getNewModelSet(type, new Class[]{type.cfgClass}, idle.getConfig());
                waiting.packGeneration = idle.packGeneration;
                waiting.md5 = idle.md5;
                waiting.serverSE = idle.serverSE;
                LazyConstruct.await(waiting, idle);
                // the maps are read without the lock: the set is complete before another thread can find it there.
                // Both puts replace the value of an existing key, the maps keep their structure
                VarHandle.releaseFence();
                e.getValue().put(name, waiting);
                Map<String, ResourceSet> smp = this.smpModelSetMap.get(type);
                if (smp != null && smp.get(name) == idle) smp.put(name, waiting);
                return true;
            }
            return false;
        } finally {
            this.modelSetMapLock.writeLock().unlock();
        }
    }

    public List<ResourceSet> getModelList(ResourceType type) {
        List<ResourceSet> list = this.getModelListUnconstructed(type);
        // every set of the list constructed (callers may read anything);
        // sets that fail are dropped as at load
        list.removeIf(set -> set.lazyState != 0 && !tw.com.c_trec.rtmr.modelpack.LazyConstruct.ensure(set));
        return list;
    }

    /**
     * {@link #getModelList} without constructing the sets; for callers that only read the configs or construct what
     * they draw (LazyConstruct#ensure). Without the option the same list.
     */
    public List<ResourceSet> getModelListUnconstructed(ResourceType type) {
        if (type.parent != null) {
            type = type.parent;
        }

        List<ResourceSet> list = new ArrayList<>();
        Map<ResourceType, Map<String, ResourceSet>> map = NGTUtil.isSMP() ? this.smpModelSetMap : this.allModelSetMap;
        list.addAll(map.get(type).values());
        Collections.sort(list, (o1, o2) -> {
            return o1.getConfig().getName().compareTo(o2.getConfig().getName());
        });
        return list;
    }

    /**
     * model files being loaded for the shared model cache. Model sets that use the same file (car variants of a pack)
     * are constructed side by side on the fixRTM pool, so they would all miss the cache and each parse the file again,
     * every set but the last keeping a private copy. Instead the later ones wait for the first load and get that model,
     * which is what any set that finds the file in the cache gets (the 1.12 result when the loads do not overlap). If
     * that load fails, each waiting set loads the file itself as before, so it gets its own exception.
     */
    private final Map<String, java.util.concurrent.FutureTask<IModelNGT>> modelsLoading = new ConcurrentHashMap<>();

    /**
     * models of sets constructed on first use after the load (the load's {@link #modelCache} is gone by then), shared
     * between those sets as the load shares them; weak, so a model lives as long as a set uses it. Keyed by the
     * generation of the set and the model name.
     */
    private final Map<String, java.lang.ref.WeakReference<IModelNGT>> lazyModelCache = new ConcurrentHashMap<>();

    /** the model cache key: the name, or generation + name while a set is constructed on first use */
    private static String modelKey(String modelName) {
        int gen = tw.com.c_trec.rtmr.modelpack.LazyConstruct.constructingGeneration();
        return gen < 0 ? modelName : gen + ":" + modelName;
    }

    private IModelNGT cachedModel(String key) {
        if (tw.com.c_trec.rtmr.modelpack.LazyConstruct.constructingGeneration() < 0) {
            return this.modelCache.get(key);
        }
        java.lang.ref.WeakReference<IModelNGT> ref = this.lazyModelCache.get(key);
        return ref == null ? null : ref.get();
    }

    private void cacheModel(String key, IModelNGT model) {
        if (tw.com.c_trec.rtmr.modelpack.LazyConstruct.constructingGeneration() < 0) {
            this.modelCache.put(key, model);
        } else {
            this.lazyModelCache.values().removeIf(r -> r.get() == null);
            this.lazyModelCache.put(key, new java.lang.ref.WeakReference<>(model));
        }
    }

    @Environment(EnvType.CLIENT)
    public IModelNGT loadModel(String modelName, int drawMode, boolean addModelMap, ModelConfig cfg, byte[] md5) {
        if (addModelMap) {
            String key = modelKey(modelName);
            IModelNGT cached = this.cachedModel(key);
            if (cached != null) {
                return cached;
            }
            java.util.concurrent.FutureTask<IModelNGT> task = new java.util.concurrent.FutureTask<>(
                    () -> this.loadModel0(modelName, drawMode, true, cfg, md5));
            java.util.concurrent.FutureTask<IModelNGT> running = this.modelsLoading.putIfAbsent(key, task);
            if (running == null) {
                try {
                    task.run();
                } finally {
                    this.modelsLoading.remove(key, task);
                }
                try {
                    return task.get();
                } catch (java.util.concurrent.ExecutionException e) {
                    Throwable t = e.getCause();
                    if (t instanceof RuntimeException) throw (RuntimeException) t;
                    if (t instanceof Error) throw (Error) t;
                    throw new RuntimeException(t); // loadModel0 throws no checked exception
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e); // the task already ran on this thread: get() cannot block
                }
            }
            try {
                return running.get();
            } catch (java.util.concurrent.ExecutionException e) {
                // the first load failed: load it here as the original code did, with this set's own exception
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ModelPackException("Interrupted while waiting for the model", modelName);
            }
        }
        return this.loadModel0(modelName, drawMode, addModelMap, cfg, md5);
    }

    @Environment(EnvType.CLIENT)
    private IModelNGT loadModel0(String modelName, int drawMode, boolean addModelMap, ModelConfig cfg, byte[] md5) {
        if (addModelMap) {
            IModelNGT cached = this.cachedModel(modelKey(modelName));
            if (cached != null) {
                return cached;
            }
        }

        VecAccuracy accuracy = (cfg.accuracy == null || cfg.accuracy.equals(VecAccuracy.MEDIUM.toString())) ? VecAccuracy.MEDIUM : VecAccuracy.LOW;
        // a .bbmodel loaded with the json bbmodelRotation carries it in its key (BBModel#loadKey)
        // (the model is cached under the whole key: the same file with another rotation is another model)
        float[] bbRotation = null;
        String modelFile = modelName;
        int rotAt = modelName.indexOf(tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModel.ROTATION_KEY);
        if (rotAt >= 0) {
            bbRotation = tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModel.parseRotation(
                    modelName.substring(rotAt + tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModel.ROTATION_KEY.length()));
            modelFile = modelName.substring(0, rotAt);
        }
        String resource = "models/" + modelFile;
        IModelNGT model = null;

        try {
            if (FileType.BBMODEL.match(modelFile)) {
                model = ModelLoader.loadModel(resource, accuracy, new Object[]{drawMode, md5, bbRotation});
            } else if (FileType.CLASS.match(modelName)) {
                model = jp.ngt.rtm.modelpack.model.RTMClassModels.getModel(modelName);
            } else if (FileType.NGTO.match(modelName)) {
                model = new jp.ngt.ngtlib.renderer.model.NGTOModel(new ResourceLocationCustom("minecraft", resource), cfg.scale);
            } else if (FileType.NGTZ.match(modelName)) {
                model = new jp.ngt.ngtlib.renderer.model.NGTZModel(new ResourceLocationCustom("minecraft", resource), cfg.scale);
            } else {
                model = ModelLoader.loadModel(resource, accuracy, new Object[]{drawMode, md5});
            }
        } catch (ModelFormatException e) {
            throw new ModelFormatException("Can't load model : " + modelName, e);
        }

        if (model == null) {
            throw new ModelPackException("Can't find model file", cfg.getName());
        }

        // display lists of the model are deleted when a reload replaced this load (PackGLTracker)
        if (model instanceof jp.ngt.ngtlib.renderer.model.NGTOModel ngto) {
            ngto.packGeneration = this.modelGeneration();
        } else if (model instanceof jp.ngt.ngtlib.renderer.model.NGTZModel ngtz) {
            ngtz.packGeneration = this.modelGeneration();
        }

        if (model instanceof PolygonModel poly) {
            // face count for the heap estimate (before packing; same list sizes after)
            long faces = 0L;
            for (GroupObject g : poly.groupObjects) {
                if (g != null && g.faces != null) faces += g.faces.size();
            }
            boolean firstUse = LazyConstruct.constructingGeneration() >= 0;
            if (!firstUse || this.countedModels.add(modelKey(modelName))) {
                (this.loadTarget != null && !firstUse ? this.stagingFaces : this.liveFaces).addAndGet(faces);
            }
        }
        if (model instanceof MqoModel || model instanceof com.anatawa12.fixRtm.ngtlib.renderer.model.CachedPolygonModel.CachedModel
                || model instanceof tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModel) {
            // geometry kept in arrays until something other than rendering reads it (PackedGeometry);
            // also models read from the fixRTM model cache (MQO or OBJ files) and Blockbench models
            PackedGeometry.pack((PolygonModel) model);
        }

        if (addModelMap) {
            this.cacheModel(modelKey(modelName), model);
        }

        return model;
    }

    /** generation of the sets the model being loaded is for (a set constructed on first use: its own) */
    private int modelGeneration() {
        int gen = tw.com.c_trec.rtmr.modelpack.LazyConstruct.constructingGeneration();
        return gen >= 0 ? gen : this.getTargetGeneration();
    }

    private static final String DEFAULT_DOMAIN = "minecraft";

    public ResourceLocation getResource(String path) {
        String domain = DEFAULT_DOMAIN;
        if (path.contains(":")) {
            String[] sa = path.split(":");
            domain = sa[0];
            path = sa[1];
        }
        return this.getResource(domain, path);
    }

    public ResourceLocation getResource(String domain, String path) {
        return this.resourceCache.computeIfAbsent(domain, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(path, p -> new ResourceLocationCustom(domain, p));
    }

    public String getScript(String fileName) {
        try {
            return this.loadScript(fileName);
        } catch (IOException e) {
            throw new ModelPackException("Failed to load script", fileName, e);
        }
    }

    private String loadScript(String fileName) throws IOException {
        // not computeIfAbsent: the includes below call loadScript recursively
        String cached = this.scriptCache.get(fileName);
        if (cached != null) {
            return cached;
        }

        String rawScript = NGTText.append(NGTText.readText(this.getResource(fileName)), true);
        while (true) {
            Matcher matcher = SC_INCLUDE.matcher(rawScript);
            if (matcher.find()) {
                String path = matcher.group(1);
                String rep = this.loadScript(path);
                rawScript = matcher.replaceFirst(Matcher.quoteReplacement(rep));
            } else {
                break;
            }
        }

        this.scriptCache.put(fileName, rawScript);
        return rawScript;
    }

    public void clearCache() {
        this.modelCache.clear();
        this.resourceCache.clear();
        this.scriptCache.clear();
        this.fileCache.clear();
        tw.com.c_trec.rtmr.compat.script.PackPersona.clearPackCache();
        jp.apple.appleextended.script.api.gif.ScriptGifRenderer.clearCache();
    }
}