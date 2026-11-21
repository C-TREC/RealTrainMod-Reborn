package tw.com.c_trec.rtmr.platform.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.architectury.injectables.annotations.ExpectPlatform;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;

import java.util.List;
import java.util.function.Consumer;

/**
 * Client loader services that neither Minecraft nor the Architectury API provide (Fabric: the Fabric API classes of
 * the same purpose). Implemented per loader ({@code jp.ngt.rtm.platform.client.<loader>.RtmClientPlatformImpl}).
 */
@Environment(EnvType.CLIENT)
public final class RtmClientPlatform {
    private RtmClientPlatform() {
    }

    /** draws the item in code when its model is builtin/entity (Fabric: BuiltinItemRendererRegistry) */
    @ExpectPlatform
    public static void registerItemRenderer(ItemLike item, DynamicItemRenderer renderer) {
        throw new AssertionError();
    }

    /** draws the armor of these items in code (Fabric: ArmorRenderer.register) */
    @ExpectPlatform
    public static void registerArmorRenderer(ArmorRenderer renderer, ItemLike... items) {
        throw new AssertionError();
    }

    /** one armor model like vanilla's armor layer (Fabric: ArmorRenderer.renderPart) */
    @ExpectPlatform
    public static void renderArmorPart(PoseStack matrices, MultiBufferSource vertexConsumers, int light, ItemStack stack, HumanoidModel<?> model, ResourceLocation texture) {
        throw new AssertionError();
    }

    /** still / flowing sprites of a fluid (Fabric: FluidRenderHandlerRegistry + SimpleFluidRenderHandler, no tint) */
    @ExpectPlatform
    public static void registerFluidSprites(Fluid fluid, ResourceLocation still, ResourceLocation flow) {
        throw new AssertionError();
    }

    /** a core shader loaded with the vanilla ones on every resource reload (Fabric: CoreShaderRegistrationCallback) */
    @ExpectPlatform
    public static void registerCoreShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loadCallback) {
        throw new AssertionError();
    }

    /** the key a mapping is bound to now (Fabric: KeyBindingHelper.getBoundKeyOf) */
    @ExpectPlatform
    public static InputConstants.Key getBoundKeyOf(KeyMapping key) {
        throw new AssertionError();
    }

    @ExpectPlatform
    public static List<AbstractWidget> getButtons(Screen screen) {
        throw new AssertionError();
    }

    @ExpectPlatform
    public static void registerAfterRender(Screen screen, ScreenEvents.AfterRender listener) {
        throw new AssertionError();
    }

    @FunctionalInterface
    public interface DynamicItemRenderer {
        void render(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay);
    }

    @FunctionalInterface
    public interface ArmorRenderer {
        void render(PoseStack matrices, MultiBufferSource vertexConsumers, ItemStack stack, LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<LivingEntity> contextModel);
    }
}
