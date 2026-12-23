package tw.com.c_trec.rtmr.item.flag.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.ResourceLocation;
import tw.com.c_trec.rtmr.item.flag.ItemSignalFlag;
import tw.com.c_trec.rtmr.item.flag.SignalFlags;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;

/** client setup of the signal flags: the unfurled model override and the waving cloth renderer */
@Environment(EnvType.CLIENT)
public final class SignalFlagClient {
    /** item property of the model overrides: 1 = unfurled ({@code signal_flag_*_unfurled}, drawn by SignalFlagRenderer) */
    public static final ResourceLocation UNFURLED = new ResourceLocation("rtm", "unfurled");

    private SignalFlagClient() {
    }

    public static void init() {
        for (ItemSignalFlag flag : new ItemSignalFlag[]{SignalFlags.red, SignalFlags.green}) {
            dev.architectury.registry.item.ItemPropertiesRegistry.register(flag, UNFURLED,
                    (stack, level, entity, seed) -> ItemSignalFlag.isUnfurled(stack) ? 1.0F : 0.0F);
            RtmClientPlatform.registerItemRenderer(flag, SignalFlagRenderer.INSTANCE);
        }
        // the hand signals and their animations (signal_flag_actions + Blockbench / Bedrock animation json of every pack),
        // read again on every resource reload
        dev.architectury.registry.ReloadListenerRegistry.register(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) SignalFlagSignals::reload,
                new ResourceLocation("rtm", "signal_flag_actions"));
    }
}
