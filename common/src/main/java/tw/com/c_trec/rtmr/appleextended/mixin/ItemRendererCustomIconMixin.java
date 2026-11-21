package tw.com.c_trec.rtmr.appleextended.mixin;

import jp.apple.appleextended.render.item.CustomIconModelHandler;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AppleExtended CustomIconModelHandler (1.12: ModelBakeEvent wrapper of the ItemWithModel inventory models) */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererCustomIconMixin {
    @Inject(method = "getModel", at = @At("RETURN"), cancellable = true)
    private void rtm$aeCustomIcon(ItemStack stack, Level level, LivingEntity entity, int seed, CallbackInfoReturnable<BakedModel> cir) {
        BakedModel model = CustomIconModelHandler.getModel(stack, cir.getReturnValue());
        if (model != cir.getReturnValue()) {
            cir.setReturnValue(model);
        }
    }
}
