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

package jp.apple.appleextended.reloader;

import com.anatawa12.fixRtm.rtm.modelpack.init.UnconstructSetsQueue;
import jp.ngt.ngtlib.io.NGTLog;
import tw.com.c_trec.rtmr.compat.pack.PackLoadReport;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.init.ModelPackLoadThread;
import jp.ngt.rtm.modelpack.init.ProgressStateHolder.ProgressState;
import net.fabricmc.api.EnvType;
import dev.architectury.platform.Platform;

import java.util.Map;

/**
 * Reloads every model pack (AppleExtended "ReLoad Packs" on the title screen, {@link ReloadGuiHandler}): the model
 * set maps and caches are emptied and the model pack load runs again, as at game start.
 * <p>
 * port: differences to 1.12.2 AppleExtended, all in how the reload is driven, not in what is loaded:
 * <ul>
 * <li>1.12.2 started the new {@link ModelPackLoadThread} at the same time as the reset below, and in addition
 * registered every json once more itself while that thread was registering them (executeReloadLogic). The two
 * registrations raced with the reset (cleared maps / file cache) and constructed every model set twice. Now the reset
 * runs first and then the normal load alone, which is exactly the load done at game start (the second pass differed
 * only in also taking json files under a path containing "block" or "item", which the normal load skips).</li>
 * <li>1.12.2 gave up waiting after 120 s and marked the models constructed while the construct threads could still be
 * running (a world opened then would use half-constructed model sets). Now it waits for the load thread; the flags are
 * forced afterwards as in 1.12.2.</li>
 * <li>{@link PackLoadReport} (port diagnostics) starts over, so /rtm packs and the skipped-model list describe the
 * reloaded packs.</li>
 * </ul>
 * Failed model sets are skipped and reported as at game start (the same construct threads do the work); an
 * out-of-memory error is rethrown by them as there.
 */
public class PackReloader {
    private static volatile boolean isReloading = false;

    public static boolean isSystemBusy() {
        ModelPackManager m = ModelPackManager.INSTANCE;


        if (isReloading) return true;
        // port (pack manager): the staged reload (RtmPackManager)
        if (tw.com.c_trec.rtmr.compat.pack.RtmPackManager.isReloading()) return true;


        if (!m.modelLoaded || !m.modelConstructed) return true;


        // 1.12.2: UnconstructSetsQueue.backed read by reflection
        return m.unconstructSets.pendingCount() != 0;
    }

    public static void startReload() {
        if (isSystemBusy()) {
            NGTLog.debug("[AppleLib] System is busy. Ignoring reload request.");
            return;
        }
        // port (pack manager): the button runs the staged pack reload of RtmPackManager (rescans the pack files, builds
        // the new sets beside the current ones, swaps them in one step, reloads resources, closes removed packs) with
        // the 1.12 progress window. The reset-and-load below is no longer used: it emptied the maps that a world in
        // play reads, and kept the pack list fixed at start-up.
        if (Boolean.parseBoolean(System.getProperty("rtm.legacyPackReload", "false"))) {
            startLegacyReload();
            return;
        }
        tw.com.c_trec.rtmr.compat.pack.RtmPackManager.reloadWithWindow();
    }

    /** the AppleExtended reset-and-load (-Drtm.legacyPackReload=true, kept for comparison) */
    private static void startLegacyReload() {

        EnvType side = Platform.getEnv();
        // port: set before the thread starts (1.12.2 set it on the new thread; a second request in between passed
        // isSystemBusy and started a second reload)
        isReloading = true;
        ModelPackLoadThread loadThread;
        try {
            loadThread = new ModelPackLoadThread(side);
        } catch (RuntimeException | Error e) {
            isReloading = false;
            throw e;
        }

        Thread reloader = new Thread(() -> {
            isReloading = true;
            try {
                NGTLog.debug("[AppleLib] Start ModelPack Reloading...");
                resetModelPackSystem();
                // port: 1.12.2 started loadThread on the calling thread right after this thread, and registered the
                // json files here as well (executeReloadLogic, see the class comment)
                loadThread.start();
                waitForCompletion(loadThread);
            } catch (Exception e) {
                NGTLog.debug("[AppleLib] Reload Failed: " + e.getMessage());
                e.printStackTrace();
            } finally {
                isReloading = false;
                loadThread.finish();
                System.gc();
                NGTLog.debug("[AppleLib] Reload process finished.");
            }
        }, "AppleReloader-Main");
        tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.lower(reloader); // port (user decision 2026-11-13): pack-loading threads below normal
        reloader.start();
    }

    private static void resetModelPackSystem() {
        ModelPackManager manager = ModelPackManager.INSTANCE;
        UnconstructSetsQueue queueWrapper = manager.unconstructSets;

        // 1.12.2: count.set(0) and backed.clear() by reflection
        queueWrapper.resetForReload();

        manager.modelSetMapLock.writeLock().lock();
        try {
            manager.allModelSetMap.values().forEach(Map::clear);
            manager.smpModelSetMap.values().forEach(Map::clear);
            manager.clearCache();
            manager.modelLoaded = false;
            manager.modelConstructed = false;
        } finally {
            manager.modelSetMapLock.writeLock().unlock();
        }
        PackLoadReport.resetForReload(); // port
    }

    private static void waitForCompletion(ModelPackLoadThread loadThread) throws InterruptedException {
        ModelPackManager manager = ModelPackManager.INSTANCE;
        boolean constructing = false;

        // port: until the load thread ends (1.12.2: until modelConstructed, at most 600 x 200 ms)
        while (loadThread.isAlive()) {
            // 1.12.2 updated the progress window from here as well; port: only once the json files are registered,
            // so these lines do not overwrite the loading phase shown by the load thread
            if (loadThread.loadFinished && !manager.modelConstructed) {
                if (!constructing) {
                    loadThread.setBarValue(0, ProgressState.CONSTRUCTING_MODEL);
                    constructing = true;
                }
                int actualRemaining = manager.unconstructSets.pendingCount();
                loadThread.setBarMaxValue(1, actualRemaining + 1, "Constructing...");
                loadThread.setBarValue(1, 1, "Queue remaining: " + actualRemaining);
            }

            Thread.sleep(200);
        }


        manager.modelConstructed = true;
        manager.modelLoaded = true;
    }
}
