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

package jp.ngt.rtm.modelpack.init;

import com.anatawa12.fixRtm.rtm.modelpack.ModelState;
import jp.ngt.ngtlib.io.NGTLog;
import tw.com.c_trec.rtmr.client.LoadThreadClientAccess;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.init.ProgressStateHolder.ProgressState;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.minecraft.CrashReport;
import net.fabricmc.api.EnvType;

public class ModelPackConstructThread extends Thread {
    private final EnvType threadSide;
    private final ModelPackLoadThread parent;
    private volatile boolean loading; // volatile, stopConstruct comes from the load thread
    private int index;

    private boolean barStateChanged;

    public ModelPackConstructThread(EnvType par1, ModelPackLoadThread par2) {
        super("RTM ModelPack Construct");
        this.setPriority(tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.PRIORITY);
        this.threadSide = par1;
        this.parent = par2;
        this.loading = true;
    }

    @Override
    public void run() {
        try {
            this.runThread();
        } catch (Throwable e) {
            if (this.threadSide == EnvType.CLIENT) {
                CrashReport crashReport = CrashReport.forThrowable(e, "Constructing RTM ModelPack");
                crashReport.addCategory("Initialization");
                // NGTUtilClient.getMinecraft().addGraphicsAndWorldToCrashReport + displayCrashReport
                LoadThreadClientAccess.displayCrashReport(crashReport);
            } else {
                e.printStackTrace();
            }
        }
    }

    private void runThread() throws InterruptedException {
        while (this.loading) {
            while (this.loading) { // 1.12: while (true); a stopped construct takes no more sets
                ResourceSet set = ModelPackManager.INSTANCE.unconstructSets.poll();
                if (set == null) break;
                boolean deferred = false;
                try {
                    if (this.threadSide == EnvType.SERVER) {
                        set.constructOnServer();
                    } else if (!(deferred = tw.com.c_trec.rtmr.modelpack.LazyConstruct.defer(set, this.threadSide))) {
                        // with the lazy construct option a set is constructed on its first use instead
                        set.constructOnClient();
                        set.finishConstruct();
                    }
                } catch (Throwable t) {
                    // only this model is skipped (1.12 crashed the game)
                    ModelPackManager.INSTANCE.discardFailedSet(set, t);
                    ++this.index;
                    continue;
                }
                if (!deferred) {
                    set.state = ModelState.CONSTRUCTED;
                }
                NGTLog.debug("Construct Model : %s (%d / %d)", set.getConfig().getName(),
                        this.index + 1, ModelPackManager.INSTANCE.unconstructSets.size());
                ++this.index;

                if (this.parent.loadFinished) {
                    if (!this.barStateChanged) {
                        this.parent.setBarValue(ProgressStateHolder.BAR_MAIN, ProgressState.CONSTRUCTING_MODEL);
                        int size = ModelPackManager.INSTANCE.unconstructSets.size();
                        this.parent.setBarMaxValue(ProgressStateHolder.BAR_SUB, size, "");
                        this.barStateChanged = true;
                    }

                    this.parent.setBarValue(ProgressStateHolder.BAR_SUB, this.index, set.getConfig().getName());
                }
            }

            sleep(500L);
        }
    }

    /**
     * the load this thread constructs for failed (its pack files went away, e.g. the server's
     * packs when the player left): it takes no more sets. It used to go on polling the shared queue, took the sets of
     * the next load, and that load waited for them for ever (every later pack load queued behind it).
     */
    public void stopConstruct() {
        this.loading = false;
    }

    public boolean setFinish() {
        if (ModelPackManager.INSTANCE.unconstructSets.size() == this.index) {
            ModelPackManager.INSTANCE.unconstructSets.clear();
            ModelPackManager.INSTANCE.clearCache();
            this.loading = false;
            return true;
        }
        return false;
    }
}