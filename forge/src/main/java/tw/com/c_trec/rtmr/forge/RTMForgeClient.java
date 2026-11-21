package tw.com.c_trec.rtmr.forge;

import tw.com.c_trec.rtmr.platform.client.forge.ForgeClientPlatformEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * Client part of {@link RTMForge}: the common client initializers in the order of the Fabric "client" entrypoint
 * (RTMClient, the RenderBench / LoadBench / HighPolyBench / SoundProbe dev tools, AppleExtended ClientProxy), after the
 * Forge client hooks of jp.ngt.rtm.platform.client are installed. The KaizPatchX config screen is the Forge mod list
 * "Config" button (Fabric: Mod Menu; KaizPatchX 1.7.10: guiFactory = RTMConfigGuiFactory).
 */
@OnlyIn(Dist.CLIENT)
public final class RTMForgeClient {
    private RTMForgeClient() {
    }

    public static void init() {
        ForgeClientPlatformEvents.register();
        new tw.com.c_trec.rtmr.client.RTMClient().onInitializeClient();
        new jp.ngt.rtm.client.bench.RenderBench().onInitializeClient();
        new tw.com.c_trec.rtmr.client.bench.LoadBench().onInitializeClient();
        new tw.com.c_trec.rtmr.client.bench.HighPolyBench().onInitializeClient();
        new tw.com.c_trec.rtmr.client.bench.SoundProbe().onInitializeClient();
        new jp.apple.appleextended.proxy.ClientProxy().onInitializeClient();
        registerHelmetOverlay();
    }

    /**
     * 1.12 RenderGameOverlayEvent.Pre(HELMET) (RTMEventHandlerClient -> GuiIngameCustom: scope / night vision / camera
     * overlays; a RTM view mode cancels the helmet element). Fabric: GunHudMixin in vanilla Gui#render, after the
     * vignette and before the spyglass scope, plus a redirect of the carved pumpkin check. ForgeGui#render never runs
     * Gui#render (it draws the VanillaGuiOverlay list), so the same two points are the Pre events of SPYGLASS (the
     * element after VIGNETTE) and HELMET. Canceled events are received as well: the Fabric hook runs whatever other
     * mods do to the spyglass element.
     */
    private static void registerHelmetOverlay() {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, true, (RenderGuiOverlayEvent.Pre e) -> {
            ResourceLocation id = e.getOverlay().id();
            if (id.equals(VanillaGuiOverlay.SPYGLASS.id())) {
                tw.com.c_trec.rtmr.client.RTMHud.renderHelmet(e.getGuiGraphics());
            } else if (id.equals(VanillaGuiOverlay.HELMET.id())
                    && jp.ngt.rtm.ClientProxy.getViewMode(Minecraft.getInstance().player) >= 0) {
                e.setCanceled(true); // 1.12: the HELMET event was canceled
            }
        });
    }

    /** from the mod constructor (the mod's own loading context) */
    public static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> jp.ngt.rtm.gui.RTMConfigGuiFactory.createConfigGui(parent)));
    }
}
