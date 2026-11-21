package tw.com.c_trec.rtmr.fabric;

import tw.com.c_trec.rtmr.platform.client.fabric.FabricClientPlatformEvents;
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
        new tw.com.c_trec.rtmr.client.RTMClient().onInitializeClient();
        new jp.ngt.rtm.client.bench.RenderBench().onInitializeClient();
        new tw.com.c_trec.rtmr.client.bench.LoadBench().onInitializeClient();
        new tw.com.c_trec.rtmr.client.bench.HighPolyBench().onInitializeClient();
        new tw.com.c_trec.rtmr.client.bench.SoundProbe().onInitializeClient();
        new jp.apple.appleextended.proxy.ClientProxy().onInitializeClient();
    }
}
