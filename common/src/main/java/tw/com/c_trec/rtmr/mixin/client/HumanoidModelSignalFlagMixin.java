package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.item.flag.client.SignalFlagPoses;

/** signal flags: the arm poses of a flag signal, after the model's own animation (PlayerModel copies them to the sleeves) */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelSignalFlagMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void rtm$signalFlagPose(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                                    float headPitch, CallbackInfo ci) {
        SignalFlagPoses.apply((HumanoidModel<?>) (Object) this, entity);
    }
}
