package tw.com.c_trec.rtmr.fabric;

import tw.com.c_trec.rtmr.platform.client.fabric.FabricClientPlatformEvents;
import net.fabricmc.api.ClientModInitializer;

/**
 * Fabric "client" entrypoint. Runs the common client initializers in the order of the 1.20.4 fabric.mod.json "client"
 * list (RTMClient, AppleExtended ClientProxy), after the Fabric client hooks of jp.ngt.rtm.platform.client are
 * installed.
 */
public final class RTMFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricClientPlatformEvents.register();
        new tw.com.c_trec.rtmr.client.RTMClient().onInitializeClient();
        new jp.apple.appleextended.proxy.ClientProxy().onInitializeClient();
    }
}
