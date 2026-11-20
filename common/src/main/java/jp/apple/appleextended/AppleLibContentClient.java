package jp.apple.appleextended;

import jp.apple.appleextended.artpe.SoundGuard;
import jp.apple.appleextended.render.RenderTileEntityTrainModel;
import jp.apple.appleextended.tileentity.TileEntityTrainModel;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/** client part of {@link AppleLibContent} (RTMClient#onInitializeClient) */
@Environment(EnvType.CLIENT)
final class AppleLibContentClient {
    private AppleLibContentClient() {
    }

    static void init() {
        // 1.12 AppleLib.RegistryEvents#onModelRegister: ClientRegistry.bindTileEntitySpecialRenderer
        RenderTileEntityTrainModel renderer = new RenderTileEntityTrainModel();
        dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(NGTRegHandler.getTileEntityType(TileEntityTrainModel.class), ctx -> renderer);
        // 1.12 ARTPECore#preInit (client side): SoundGuard.register()
        SoundGuard.register();
    }
}
