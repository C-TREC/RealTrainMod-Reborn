/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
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
import jp.apple.appleextended.log.AppleLogger;
import jp.apple.appleextended.log.BlockLogHandler;
import jp.apple.appleextended.train.TrainTickHandler;
import jp.apple.appleextended.util.AppleDir;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;

/**
 * AppleExtended's own mod class (1.12 mod "appleextended" 2.5.5): config, block change log, ReplayMod sync, train
 * safety. The registry part (creative tab applelib_tab, train model block) is {@link AppleLibContent}.
 * port: a "main" entrypoint of the rtm mod (after RTMCore / RTMConfig / MCTE); the 1.12 preInit and init run in
 * {@link #onInitialize()} in the 1.12 order. The client half (1.12 proxy.ClientProxy) is the client entrypoint
 * jp.apple.appleextended.proxy.ClientProxy. The train model block (1.12 RegistryEvents: BlockTrainModel /
 * ItemBlockTrainModel / TileEntityTrainModel) is AppleLibContent; ARSE / ARTPE register themselves.
 */
public class AppleLib implements ModInitializer {
    public static final String MODID = "appleextended";
    public static final String NAME = "AppleExtended";
    public static final String VERSION = "2.5.5";
    public static final Logger LOGGER = LogManager.getLogger(NAME);


    @Override
    public void onInitialize() {
        // 1.12 preInit
        File mcRoot = FabricLoader.getInstance().getGameDir().toFile();
        AppleDir.init(mcRoot);
        // 1.12 order: the logger starts before the config is read (so with enableBlockChangeLog at its default true)
        AppleLogger.init();
        AppleConfig.init(FabricLoader.getInstance().getConfigDir().resolve(MODID + ".cfg").toFile());
        BlockLogHandler.register();
        ReplaySyncManager.init();
        AppleSound.registerSounds();

        // 1.12 init
        TrainTickHandler.register();
    }

}
