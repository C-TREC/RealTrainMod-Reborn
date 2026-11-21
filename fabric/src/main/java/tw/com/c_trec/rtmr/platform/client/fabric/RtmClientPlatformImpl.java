package tw.com.c_trec.rtmr.platform.client.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;
import tw.com.c_trec.rtmr.platform.client.ScreenEvents;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Fabric implementation of {@link RtmClientPlatform} (the Fabric API calls the 1.20.4 port made directly) */
@Environment(EnvType.CLIENT)
public final class RtmClientPlatformImpl {
    /** core shaders registered by RTM, loaded by the one CoreShaderRegistrationCallback listener (FabricClientPlatformEvents) */
    static final List<CoreShader> CORE_SHADERS = new ArrayList<>();

    record CoreShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loadCallback) {
    }

    private RtmClientPlatformImpl() {
    }

    public static void registerItemRenderer(ItemLike item, RtmClientPlatform.DynamicItemRenderer renderer) {
        BuiltinItemRendererRegistry.INSTANCE.register(item, renderer::render);
    }

    public static void registerArmorRenderer(RtmClientPlatform.ArmorRenderer renderer, ItemLike... items) {
        ArmorRenderer.register(renderer::render, items);
    }

    public static void renderArmorPart(PoseStack matrices, MultiBufferSource vertexConsumers, int light, ItemStack stack, HumanoidModel<?> model, ResourceLocation texture) {
        ArmorRenderer.renderPart(matrices, vertexConsumers, light, stack, model, texture);
    }

    public static void registerFluidSprites(Fluid fluid, ResourceLocation still, ResourceLocation flow) {
        FluidRenderHandlerRegistry.INSTANCE.register(fluid, new SimpleFluidRenderHandler(still, flow));
    }

    public static void registerCoreShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loadCallback) {
        synchronized (CORE_SHADERS) {
            CORE_SHADERS.add(new CoreShader(id, format, loadCallback));
        }
    }

    public static InputConstants.Key getBoundKeyOf(KeyMapping key) {
        return KeyBindingHelper.getBoundKeyOf(key);
    }

    public static List<AbstractWidget> getButtons(Screen screen) {
        return Screens.getButtons(screen);
    }

    public static void registerAfterRender(Screen screen, ScreenEvents.AfterRender listener) {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register(listener::afterRender);
    }
}
