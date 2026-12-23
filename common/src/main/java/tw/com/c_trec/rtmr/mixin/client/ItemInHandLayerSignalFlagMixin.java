package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.item.flag.client.SignalFlagPoses;

/**
 * signal flags: the flag turns like a child bone of the arm (the animation's rightItem / leftItem): in the arm's space,
 * about the hand, before the vanilla hand transforms; as Blockbench shows it.
 */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerSignalFlagMixin {
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/model/ArmedModel;translateToHand(Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void rtm$signalFlagTurn(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack matrices,
                                    MultiBufferSource buffers, int light, CallbackInfo ci) {
        SignalFlagPoses.applyItemTurn(matrices, SignalFlagPoses.itemTurn(entity, arm), arm);
    }
}
