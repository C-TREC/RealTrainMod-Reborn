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

package jp.apple.appleextended;

import jp.apple.appleextended.compat.ReplaySyncManager;
import jp.apple.appleextended.config.AppleConfig;
import jp.apple.appleextended.log.BlockLogHandler;
import jp.apple.appleextended.train.TrainTickHandler;
import jp.apple.appleextended.util.AppleDir;
import dev.architectury.platform.Platform;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;

/**
 * AppleExtended's own mod class (1.12 mod "appleextended" 2.5.5): config, block change log, ReplayMod sync, train
 * safety.
 * port: a "main" entrypoint of the rtm mod (after RTMCore / RTMConfig / MCTE); the 1.12 preInit and init run in
 * {@link #onInitialize()} in the 1.12 order. The client half (1.12 proxy.ClientProxy) is the client entrypoint
 * jp.apple.appleextended.proxy.ClientProxy. The AppleLibs blocks (creative tab applelib_tab, train model block, ARSE
 * sounder / sound remover, ARTPE train placer) were removed from the port.
 */
public class AppleLib {
    public static final String MODID = "appleextended";
    public static final String NAME = "AppleExtended";
    public static final String VERSION = "2.5.5";
    public static final Logger LOGGER = LogManager.getLogger(NAME);


    /** entrypoint, called by the loader glue (1.20.4 Fabric entrypoint order) */
    public void onInitialize() {
        // 1.12 preInit
        File mcRoot = Platform.getGameFolder().toFile();
        AppleDir.init(mcRoot);
        AppleConfig.init(Platform.getConfigFolder().resolve(MODID + ".cfg").toFile());
        // port: the block change logger is started by AppleConfig#sync once enableBlockChangeLog is on (1.12 started it
        // before reading the config, with the option at its default true)
        BlockLogHandler.register();
        ReplaySyncManager.init();

        // 1.12 init
        TrainTickHandler.register();
        // port (user decision 2026-11-28): the standing floor replaces AppleExtended's TrainPlatformHandler
        tw.com.c_trec.rtmr.train.standing.StandingServer.init();
    }

}
