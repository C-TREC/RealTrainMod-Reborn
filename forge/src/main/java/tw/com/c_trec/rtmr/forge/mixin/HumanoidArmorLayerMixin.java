package tw.com.c_trec.rtmr.forge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;
import tw.com.c_trec.rtmr.platform.client.forge.RtmClientPlatformImpl;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * RtmClientPlatform#registerArmorRenderer on Forge, as Fabric API's ArmorFeatureRendererMixin: renderArmorPiece of an
 * item with a registered renderer calls it (with the parent model as the context model) instead of the vanilla armor.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin<T extends LivingEntity, M extends HumanoidModel<T>, A extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private HumanoidArmorLayerMixin(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "renderArmorPiece", at = @At("HEAD"), cancellable = true)
    private void rtm$armorRenderer(PoseStack matrices, MultiBufferSource vertexConsumers, T entity, EquipmentSlot slot, int light, A model, CallbackInfo ci) {
        ItemStack stack = entity.getItemBySlot(slot);
        RtmClientPlatform.ArmorRenderer renderer = RtmClientPlatformImpl.ARMOR_RENDERERS.get(stack.getItem());
        if (renderer != null) {
            renderer.render(matrices, vertexConsumers, stack, entity, slot, light, (HumanoidModel<LivingEntity>) this.getParentModel());
            ci.cancel();
        }
    }
}
