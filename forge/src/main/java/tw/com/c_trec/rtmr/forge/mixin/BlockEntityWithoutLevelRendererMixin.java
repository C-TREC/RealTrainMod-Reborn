package tw.com.c_trec.rtmr.forge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;
import tw.com.c_trec.rtmr.platform.client.forge.RtmClientPlatformImpl;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * RtmClientPlatform#registerItemRenderer on Forge, as Fabric API's BuiltinModelItemRendererMixin: a builtin/entity item
 * model is drawn by vanilla's BlockEntityWithoutLevelRenderer (Forge's default IClientItemExtensions renderer), which
 * hands registered items to their renderer.
 */
@Mixin(BlockEntityWithoutLevelRenderer.class)
public abstract class BlockEntityWithoutLevelRendererMixin {
    @Inject(method = "renderByItem", at = @At("HEAD"), cancellable = true)
    private void rtm$builtinRenderer(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource vertexConsumers,
                                     int light, int overlay, CallbackInfo ci) {
        RtmClientPlatform.DynamicItemRenderer renderer = RtmClientPlatformImpl.ITEM_RENDERERS.get(stack.getItem());
        if (renderer != null) {
            renderer.render(stack, mode, matrices, vertexConsumers, light, overlay);
            ci.cancel();
        }
    }
}
