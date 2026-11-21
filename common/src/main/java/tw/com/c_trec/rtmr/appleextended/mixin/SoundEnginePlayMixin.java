package tw.com.c_trec.rtmr.appleextended.mixin;

import jp.apple.appleextended.train.SoundBlocker;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** AppleExtended SoundBlocker (1.12 PlaySoundEvent -> result sound null) */
@Mixin(SoundEngine.class)
public abstract class SoundEnginePlayMixin {
    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void rtm$aeSoundBlocker(SoundInstance sound, CallbackInfo ci) {
        if (SoundBlocker.onPlaySound(sound)) {
            ci.cancel();
        }
    }
}
