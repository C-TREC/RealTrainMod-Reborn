package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.12 FOVUpdateEvent (RTMEventHandlerClient#onUpdateFOV): RTMCore.proxy.getFov replaces the FOV modifier */
@Mixin(AbstractClientPlayer.class)
public abstract class GunFovMixin {
    @Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
    private void rtm$fov(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(jp.ngt.rtm.RTMCore.proxy.getFov((AbstractClientPlayer) (Object) this, cir.getReturnValueF()));
    }
}
