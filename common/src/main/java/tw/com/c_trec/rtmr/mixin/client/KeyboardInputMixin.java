package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12 Forge InputUpdateEvent (posted by EntityPlayerSP#onLivingUpdate right after the movement input was read from
 * the keys) for RTMKeyHandlerClient#onInputUpdateEvent. KeyboardInput#tick is only called for the local player.
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void rtm$inputUpdate(boolean slow, float slowFactor, CallbackInfo ci) {
        jp.ngt.rtm.event.RTMKeyHandlerClient.INSTANCE.onInputUpdateEvent((Input) (Object) this);
    }
}
