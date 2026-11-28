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
        tw.com.c_trec.rtmr.devtest.DevHooks.site("init.begin"); // dev-only (DevExitGuard)
        tw.com.c_trec.rtmr.devtest.DevHooks.launchArguments = () -> java.util.Arrays.asList(net.fabricmc.loader.api.FabricLoader.getInstance().getLaunchArguments(false));
        FabricPlatformEvents.register();
        new jp.ngt.rtm.RTMCore().onInitialize();
        new jp.ngt.rtm.RTMConfig().onInitialize();
        new jp.ngt.mcte.MCTE().onInitialize();
        new jp.apple.appleextended.AppleLib().onInitialize();
        // dev-only: runServer -PrtmAll -> the first step of the self-test chain (the later ones: DevExitGuard)
        tw.com.c_trec.rtmr.devtest.DevHooks.site("init.end");
    }
}
