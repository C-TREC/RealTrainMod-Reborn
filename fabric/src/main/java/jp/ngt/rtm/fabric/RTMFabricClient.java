package jp.ngt.rtm.fabric;

import jp.ngt.rtm.platform.client.fabric.FabricClientPlatformEvents;
import net.fabricmc.api.ClientModInitializer;

/**
 * Fabric "client" entrypoint. Runs the common client initializers in the order of the 1.20.4 fabric.mod.json "client"
 * list (RTMClient, the RenderBench / LoadBench / HighPolyBench / SoundProbe dev tools, AppleExtended ClientProxy),
 * after the Fabric client hooks of jp.ngt.rtm.platform.client are installed.
 */
public final class RTMFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricClientPlatformEvents.register();
        new jp.ngt.rtm.client.RTMClient().onInitializeClient();
        new jp.ngt.rtm.client.bench.RenderBench().onInitializeClient();
        new jp.ngt.rtm.client.bench.LoadBench().onInitializeClient();
        new jp.ngt.rtm.client.bench.HighPolyBench().onInitializeClient();
        new jp.ngt.rtm.client.bench.SoundProbe().onInitializeClient();
        new jp.apple.appleextended.proxy.ClientProxy().onInitializeClient();
    }
}
