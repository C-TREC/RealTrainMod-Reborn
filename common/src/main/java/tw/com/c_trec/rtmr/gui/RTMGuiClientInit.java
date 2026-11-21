package tw.com.c_trec.rtmr.gui;

import jp.ngt.ngtlib.item.ItemRenderHandler;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.ClientProxy;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.block.tileentity.RenderDecoration;
import jp.ngt.rtm.block.tileentity.TileEntityDecoration;
import jp.ngt.rtm.gui.camera.Camera;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.event.events.client.ClientGuiEvent;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/**
 * port: the client registrations of the 1.12 decoration block / screenshot camera (1.12 ClientProxy#init,
 * RTMBlock#initClient, RTMEventHandlerClient).
 */
@Environment(EnvType.CLIENT)
public final class RTMGuiClientInit {
    /**
     * 1.12 RenderGameOverlayEvent.Pre events after HELMET in a survival frame (PORTAL, CROSSHAIRS, BOSSHEALTH, ARMOR,
     * HEALTH, FOOD, AIR, HOTBAR, EXPERIENCE, CHAT); each called Camera#onRenderGameOverlayPre, which copies the screen
     * for the "sensitivity" afterimage every 10 calls.
     */
    private static final int OVERLAY_PRE_EVENTS_AFTER_HELMET = 10;

    private RTMGuiClientInit() {
    }

    public static void init() {
        // 1.12 ClientProxy#init: ItemRenderHandler.INSTANCE.register(RTMItem.decoration_block, new RenderDecoration())
        ItemRenderHandler.INSTANCE.register(RTMItem.decoration_block, new RenderDecoration());
        // 1.12 RTMBlock#initClient: ClientRegistry.bindTileEntitySpecialRenderer(TileEntityDecoration.class, new RenderDecoration())
        dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(NGTRegHandler.getTileEntityType(TileEntityDecoration.class), ctx -> new RenderDecoration());

        // 1.12 RTMEventHandlerClient#onTick(RenderWorldLastEvent)
        WorldRenderEvents.LAST.register(ctx -> {
            if (ClientProxy.getViewMode(Minecraft.getInstance().player) == ClientProxy.ViewMode_Camera) {
                Camera.INSTANCE.onRenderWorldPost();
            }
        });
        ClientGuiEvent.RENDER_HUD.register((graphics, tickDelta) -> {
            if (ClientProxy.getViewMode(Minecraft.getInstance().player) == ClientProxy.ViewMode_Camera) {
                for (int i = 0; i < OVERLAY_PRE_EVENTS_AFTER_HELMET; ++i) {
                    Camera.INSTANCE.onRenderGameOverlayPre();
                }
            }
        });
    }
}
