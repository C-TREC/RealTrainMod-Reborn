package jp.ngt.rtm.client;

import jp.ngt.ngtlib.block.LegacyLiquidFluid;
import jp.ngt.rtm.RTMFluid;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMParticle;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import jp.ngt.rtm.compat.pack.PackPaths;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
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
        ParticleFactoryRegistry.getInstance().register(RTMParticle.SPARK, jp.ngt.rtm.block.ParticleSpark.Provider::new);

        // decoration block renderers: RTMGuiClientInit (wip/port-gui)
        // 1.12 RTMBlock.initClient: RenderEffect (atomic bomb / marker sphere), RenderConverter (draws nothing in 1.12).
        // port: created on the first renderer reload (they load models from the RTM resources), once, as 1.12 (one instance)
        BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityEffect.class), ctx -> renderEffect());
        BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityConverterCore.class), ctx -> renderConverter());
        // port (user decision 2026-11-13: mirror reflections drawn, KaizPatchX 1.7.10): ClientProxy bindTileEntitySpecialRenderer(
        // TileEntityMirror, RenderMirror.INSTANCE); RTMTickHandlerClient: the mirror textures at the start of a client tick
        // (not paused, world loaded), at most once per frame (reset at the end of the frame)
        BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityMirror.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMirror.INSTANCE);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (!mc.isPaused() && mc.level != null && !jp.ngt.rtm.block.tileentity.RenderMirror.INSTANCE.finishRender) {
                jp.ngt.rtm.block.tileentity.RenderMirror.INSTANCE.update();
            }
        });
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.END.register(ctx -> jp.ngt.rtm.block.tileentity.RenderMirror.INSTANCE.onRenderTickEnd());
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(jp.ngt.rtm.block.tileentity.MirrorObject::clearAll));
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
        BlockRenderLayerMap.INSTANCE.putFluids(RenderType.translucent(), RTMFluid.fluidFurnaceFire, RTMFluid.fluidExhaustGas,
                RTMFluid.fluidLiquefiedPigIron, RTMFluid.fluidLiquefiedSteel, RTMFluid.fluidSlag);
    }

    private static void register(LegacyLiquidFluid fluid, String still, String flow) {
        // 1.12 ResourceLocation(RTMCore.MODID, icon); names invalid in 1.20 (furnaceF_fire) go through the pack sanitizer
        FluidRenderHandlerRegistry.INSTANCE.register(fluid, new SimpleFluidRenderHandler(
                new ResourceLocation("rtm", PackPaths.sanitize(still)), new ResourceLocation("rtm", PackPaths.sanitize(flow))));
    }
}
