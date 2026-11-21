package tw.com.c_trec.rtmr.client;

import tw.com.c_trec.rtmr.ngtlib.block.LegacyLiquidFluid;
import jp.ngt.rtm.RTMFluid;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMParticle;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.registry.client.rendering.RenderTypeRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Client registrations of the RTM "world content" (fluids, particles, block entity renderers of the decoration /
 * effect / converter / mirror blocks). Called from RTMBlock.initClient (1.12 RTMBlock.initClient / ClientProxy.init).
 */
@Environment(EnvType.CLIENT)
public final class RTMWorldClient {
    private RTMWorldClient() {
    }

    public static void init() {
        // 1.12 ClientProxy#init: NGTParticle.INSTANCE.register(RTMParticle.PARTICLE_SPARK, ParticleSpark factory)
        dev.architectury.registry.client.particle.ParticleProviderRegistry.register(RTMParticle.SPARK, jp.ngt.rtm.block.ParticleSpark.Provider::new);

        // decoration block renderers: RTMGuiClientInit (wip/port-gui)
        // 1.12 RTMBlock.initClient: RenderEffect (atomic bomb / marker sphere), RenderConverter (draws nothing in 1.12).
        // port: created on the first renderer reload (they load models from the RTM resources), once, as 1.12 (one instance)
        dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityEffect.class), ctx -> renderEffect());
        dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityConverterCore.class), ctx -> renderConverter());
        // port (user decision 2026-11-13: mirror reflections drawn, KaizPatchX 1.7.10): ClientProxy bindTileEntitySpecialRenderer(
        // TileEntityMirror, RenderMirror.INSTANCE); RTMTickHandlerClient: the mirror textures at the start of a client tick
        // (not paused, world loaded), at most once per frame (reset at the end of the frame)
        dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityMirror.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMirror.INSTANCE);
        dev.architectury.event.events.client.ClientTickEvent.CLIENT_PRE.register(mc -> {
            if (!mc.isPaused() && mc.level != null && !jp.ngt.rtm.block.tileentity.RenderMirror.INSTANCE.finishRender) {
                jp.ngt.rtm.block.tileentity.RenderMirror.INSTANCE.update();
            }
        });
        tw.com.c_trec.rtmr.platform.client.WorldRenderEvents.END.register(ctx -> jp.ngt.rtm.block.tileentity.RenderMirror.INSTANCE.onRenderTickEnd());
        tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(jp.ngt.rtm.block.tileentity.MirrorObject::clearAll));
    }

    private static jp.ngt.rtm.block.tileentity.RenderEffect renderEffect;
    private static jp.ngt.rtm.block.tileentity.RenderConverter renderConverter;

    private static synchronized jp.ngt.rtm.block.tileentity.RenderEffect renderEffect() {
        if (renderEffect == null) {
            renderEffect = new jp.ngt.rtm.block.tileentity.RenderEffect();
        }
        return renderEffect;
    }

    private static synchronized jp.ngt.rtm.block.tileentity.RenderConverter renderConverter() {
        if (renderConverter == null) {
            renderConverter = new jp.ngt.rtm.block.tileentity.RenderConverter();
        }
        return renderConverter;
    }

    /**
     * 1.12 RTMFluid.initClient: Forge fluid model (ModelFluid: still texture on top while not flowing, flowing texture
     * on the sides / when flowing, fluid colour = white, BlockFluidBase render layer TRANSLUCENT).
     */
    public static void initFluids() {
        register(RTMFluid.fluidFurnaceFire, "blocks/furnace_fire", "blocks/furnaceF_fire");
        register(RTMFluid.fluidExhaustGas, "blocks/exhaust_gas", "blocks/exhaust_gas");
        register(RTMFluid.fluidLiquefiedPigIron, "blocks/pig_iron_l", "blocks/pig_iron_l");
        register(RTMFluid.fluidLiquefiedSteel, "blocks/steel_l", "blocks/steel_l");
        register(RTMFluid.fluidSlag, "blocks/slag", "blocks/slag");
        RenderTypeRegistry.register(RenderType.translucent(), RTMFluid.fluidFurnaceFire, RTMFluid.fluidExhaustGas,
                RTMFluid.fluidLiquefiedPigIron, RTMFluid.fluidLiquefiedSteel, RTMFluid.fluidSlag);
    }

    private static void register(LegacyLiquidFluid fluid, String still, String flow) {
        // 1.12 ResourceLocation(RTMCore.MODID, icon); names invalid in 1.20 (furnaceF_fire) go through the pack sanitizer
        tw.com.c_trec.rtmr.platform.client.RtmClientPlatform.registerFluidSprites(fluid,
                new ResourceLocation("rtm", PackPaths.sanitize(still)), new ResourceLocation("rtm", PackPaths.sanitize(flow)));
    }
}
