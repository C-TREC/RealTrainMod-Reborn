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

import com.anatawa12.fixRtm.FixRtm;
import com.anatawa12.fixRtm.rtm.modelpack.init.ExModelPackConstructThread;
import jp.ngt.ngtlib.io.NGTLog;
import tw.com.c_trec.rtmr.client.LoadThreadClientAccess;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.pack.PackLoadReport;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.init.ProgressStateHolder.ProgressState;
import jp.ngt.rtm.network.PacketModelPack;
import jp.ngt.rtm.network.PacketNotice;


import net.minecraft.CrashReport;
import net.fabricmc.api.EnvType;

import javax.swing.*;
import java.awt.*;

public final class ModelPackLoadThread extends Thread {
    private final EnvType threadSide;
    private final boolean displayWindow;

    private MPLFrame mainFrame;
    private MPLAdButton adButton;
    private JProgressBar[] bars;
    private JLabel[] labels;
    private int[] maxValue;

    public boolean finished;
    public boolean loadFinished;

    /** port: true while the client waits for the server's model packs (useServerModelPack), see runThread */
    private static volatile boolean waitingForServer;

    public static boolean isWaitingForServer() {
        return waitingForServer;
    }

    private boolean debug = false;

    public ModelPackLoadThread(EnvType par1) {
        super("RTM ModelPack Load");
        // port (user decision 2026-11-13): pack loading runs below normal priority (LoadThreads.PRIORITY); the threads it
        // starts (construct thread, its pool, window updates) inherit or set it
        this.setPriority(tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.PRIORITY);
        this.threadSide = par1;
        this.reload = false;
        this.progress = null;

        this.displayWindow = (par1 == EnvType.CLIENT) && !GraphicsEnvironment.isHeadless();
        if (this.displayWindow) {
            this.initWindow();
        }
    }

    // ---- port (pack manager): staged reload (tw.com.c_trec.rtmr.compat.pack.RtmPackManager) ----
    /** progress of a reload: bar 0 = stage (value / max), bar 1 = item (value / max, label) */
    public interface Progress {
        void update(int barId, int value, int max, String label);
    }

    private final boolean reload;
    private final Progress progress;
    private final int[] progressMax = new int[2];
    private volatile boolean reloadFailed;

    /**
     * A pack reload into ModelPackManager's staging maps: no waiting for a server's packs, a failure is reported
     * instead of a crash report (except VirtualMachineError), modelConstructed and the load summary are left to the
     * caller (which commits the staged sets).
     */
    public ModelPackLoadThread(EnvType side, boolean displayWindow, Progress progress) {
        super("RTM ModelPack Reload");
        this.setPriority(tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.PRIORITY); // port (2026-11-13), see above
        this.threadSide = side;
        this.reload = true;
        this.progress = progress;
        this.displayWindow = displayWindow && side == EnvType.CLIENT && !GraphicsEnvironment.isHeadless();
        if (this.displayWindow) {
            this.initWindow();
        }
    }

    public boolean isReload() {
        return this.reload;
    }

    public boolean isReloadFailed() {
        return this.reloadFailed;
    }

    public void markReloadFailed() {
        this.reloadFailed = true;
    }

    private void initWindow() {
        int size = 2;
        this.bars = new JProgressBar[size];
        this.labels = new JLabel[size];
        this.maxValue = new int[size];

        int scWidth = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDisplayMode().getWidth();
        int scale = scWidth / 1024;
        float fontSize = 16.0F;

        this.mainFrame = new MPLFrame(scale);
        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(new BoxLayout(mainPanel, BoxLayout.Y_AXIS));
        mainPanel.setBackground(Color.BLACK);

        JPanel adPanel = new JPanel();
        adPanel.setBackground(Color.BLACK);
        adPanel.setLayout(new BoxLayout(adPanel, BoxLayout.X_AXIS));
        this.adButton = new MPLAdButton(scale);
        JButton buttonL = new MPLMoveButton(this.adButton, -1, scale);
        JButton buttonR = new MPLMoveButton(this.adButton, 1, scale);
        adPanel.add(buttonL);
        adPanel.add(this.adButton);
        adPanel.add(buttonR);
        mainPanel.add(adPanel);

        JPanel barPanel1 = new MPLBarPanel(
                this.labels[0] = new JLabel("Start Loading"),
                this.bars[0] = new JProgressBar(), scale);
        mainPanel.add(barPanel1);

        JPanel barPanel2 = new MPLBarPanel(
                this.labels[1] = new JLabel("Ready"),
                this.bars[1] = new JProgressBar(), scale);
        mainPanel.add(barPanel2);

        this.mainFrame.getContentPane().add(mainPanel);
    }

    @Override
    public void run() {
        if (this.displayWindow) {
            this.mainFrame.setVisible(true);
        }

        try {
            Thread winUpdate = new Thread() {
                private int count;

                @Override
                public void run() {
                    while (!finished) {
                        if (displayWindow) {
                            ++this.count;
                            if (this.count >= 30) {
                                adButton.changeImage(1);
                                this.count = 0;
                            }
                        }

                        try {
                            sleep(150L);
                        } catch (InterruptedException e) {
                            e.printStackTrace();
                        }
                    }
                }
            };
            winUpdate.start();

            this.runThread();
        } catch (Throwable e) {
            this.finish();
            if (this.reload && !(e instanceof VirtualMachineError)) {
                // port (pack manager): a failed reload keeps the current model sets (RtmPackManager aborts the staging)
                this.reloadFailed = true;
                PackLoadReport.error("Reloading RTM ModelPack", e);
                return;
            }
            CrashReport crashreport = CrashReport.forThrowable(e, "Loading RTM ModelPack");
            crashreport.addCategory("Initialization");
            PackLoadReport.error("Loading RTM ModelPack", e); // port: kept for /rtm packs
            if (this.threadSide == EnvType.CLIENT) {
                // port: NGTUtilClient.getMinecraft().addGraphicsAndWorldToCrashReport + displayCrashReport
                LoadThreadClientAccess.displayCrashReport(crashreport);
            } else {
                FixRtm.INSTANCE.reportCrash(crashreport);
            }
        } finally {
            if (this.displayWindow && !this.debug) {
                this.mainFrame.dispose();
            }
        }
    }

    private void runThread() throws InterruptedException {
        if (!this.reload && this.threadSide == EnvType.CLIENT && RTMCore.useServerModelPack) { // port: not for a pack reload
            this.setBarMaxValue(ProgressStateHolder.BAR_MAIN, 0, "Waiting for connecting to Server");
            this.setBarMaxValue(ProgressStateHolder.BAR_SUB, 0, "You can start game");

            // 1.12: the game is playable meanwhile; model packs load after a server sent its ModelPack_*.zip files.
            // port: while waiting, ModelPackWaitScreen does not hold back opening a world (1.12 had no such wait,
            //  and a single player world must open for the integrated server to answer).
            waitingForServer = true;
            try {
                while (RTMCore.proxy.getConnectionState() == 0) {
                    // port: SimpleNetworkWrapper#sendToServer drops the packet while not connected (1.12 FML did too)
                    RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, "getModelPack"));
                    sleep(500L);
                }

                while (!PacketModelPack.MP_WRITER.finish) {
                    sleep(500L);
                }
            } finally {
                waitingForServer = false;
            }
        }

        this.setBarMaxValue(ProgressStateHolder.BAR_MAIN, ProgressState.values().length, "");


        NGTLog.startTimer();
        // port (pack manager): the pack list must match packLoadMode of config/rtm.cfg (see FIXFileLoader#ensureMode)
        com.anatawa12.fixRtm.io.FIXFileLoader.ensureMode();
        tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.PackLoadMemory.check(this.threadSide); // port (2026-11-13): -Xmx vs the packs
        ExModelPackConstructThread thread2 = new ExModelPackConstructThread(this.threadSide, this);
        thread2.start();
        // dev-only (multiplayer self test): -Drtm.mptest.packdelay=<ms> delays the pack registration, i.e. a slow pack load
        long packDelay = Long.getLong("rtm.mptest.packdelay", 0L);
        if (packDelay > 0L) {
            NGTLog.debug("[mptest] delaying the model pack registration by %d ms", packDelay);
            sleep(packDelay);
        }
        ModelPackManager.INSTANCE.load(this);
        while (!thread2.setFinish()) {
            if (thread2.getConstructFailed()) {
                this.reloadFailed = this.reload; // port (pack manager)
                // port: 1.12.2 kept polling here; the crash report already handed over stops the game, and its
                // dedicated server ended with System.exit. 1.20.4 waits for non-daemon threads, so stop this thread
                // (and winUpdate) instead of keeping the crashed JVM alive. modelConstructed stays false as in 1.12.2.
                this.finish();
                return;
            }
            sleep(500L);
        }
        if (!this.reload && this.threadSide == EnvType.CLIENT && jp.ngt.rtm.RTMConfig.preloadTextures) {
            // port (user decision 2026-11-14, rtm.cfg Model / preloadTextures): every model texture is decoded and
            // uploaded before the load counts as finished (a world opens after it), so none is drawn without its texture
            long t = System.nanoTime();
            LoadThreadClientAccess.preloadTextures(this);
            RTMCore.LOGGER.info("[texpreload] model pack load extended by {} ms", (System.nanoTime() - t) / 1000000L);
        }
        this.finish();
        if (this.reload) {
            // port (pack manager): the caller commits the staged sets, then logs the summary
            NGTLog.stopTimer("Model reload time");
            return;
        }
        ModelPackManager.INSTANCE.modelConstructed = true;
        NGTLog.stopTimer("Model load time");
        PackLoadReport.logSummary(); // port: phase-0 load summary (/rtm packs)
    }

    public void finish() {
        this.finished = true;
    }

    public void setBarMaxValue(int barId, int value, String label) {
        if (this.progress != null) { // port (pack manager)
            if (value > 0) this.progressMax[barId] = value;
            this.progress.update(barId, -1, value, label);
        }
        if (!this.displayWindow) {
            return;
        }

        if (value > 0) {
            if (this.bars[barId].isIndeterminate()) {
                this.bars[barId].setIndeterminate(false);
            }
            this.maxValue[barId] = value;
        } else {
            this.bars[barId].setIndeterminate(true);
        }

        if (label != null && label.length() > 0) {
            this.labels[barId].setText(label);
        }
    }

    public void setBarValue(int barId, ProgressState state) {
        this.setBarValue(barId, state.ordinal(), state.message);
    }

    public void setBarValue(int barId, int value, String label) {
        if (this.progress != null) { // port (pack manager)
            this.progress.update(barId, value, this.progressMax[barId], label);
        }
        if (!this.displayWindow) {
            return;
        }

        int max = this.maxValue[barId];
        int i = (int) ((float) value / (float) max * 100.0F);
        this.bars[barId].setValue(i);
        this.bars[barId].setStringPainted(true);
        this.bars[barId].setString(String.format("%d/%d", value, max));

        if (label != null && label.length() > 0) {
            this.labels[barId].setText(label);
        }
    }
}