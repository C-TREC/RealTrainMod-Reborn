package tw.com.c_trec.rtmr.compat.world.convert;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.registry.client.rendering.RenderTypeRegistry;
import dev.architectury.registry.client.level.entity.EntityRendererRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.NoopRenderer;

/** Client side of the world conversion: placeholder rendering. */
@Environment(EnvType.CLIENT)
public final class LegacyWorldConversionClient {
    private LegacyWorldConversionClient() {
    }

    public static void init() {
        EntityRendererRegistry.register(() -> LegacyPlaceholders.ENTITY, NoopRenderer::new);
        RenderTypeRegistry.register(RenderType.cutout(), LegacyPlaceholders.BLOCK);
    }
}
