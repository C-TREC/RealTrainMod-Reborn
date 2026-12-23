package tw.com.c_trec.rtmr.fabric;

import tw.com.c_trec.rtmr.platform.fabric.FabricPlatformEvents;
import net.fabricmc.api.ModInitializer;

/**
 * Fabric "main" entrypoint. Runs the common initializers in the order of the 1.20.4 fabric.mod.json "main" list
 * (RTMCore, RTMConfig, MCTE, AppleExtended AppleLib), after the Fabric hooks of jp.ngt.rtm.platform are installed.
 */
public final class RTMFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        FabricPlatformEvents.register();
        new jp.ngt.rtm.RTMCore().onInitialize();
        new jp.ngt.rtm.RTMConfig().onInitialize();
        new jp.ngt.mcte.MCTE().onInitialize();
        new jp.apple.appleextended.AppleLib().onInitialize();
    }
}
