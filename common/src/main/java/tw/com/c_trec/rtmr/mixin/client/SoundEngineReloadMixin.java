package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.ngtlib.sound.SoundEngineState;

/** the sound engine restarted, its sounds are gone (tw.com.c_trec.rtmr.ngtlib.sound.SoundEngineState) */
@Mixin(SoundEngine.class)
public abstract class SoundEngineReloadMixin {
    @Inject(method = "reload", at = @At("TAIL"))
    private void rtm$restarted(CallbackInfo ci) {
        SoundEngineState.onEngineRestarted();
    }
}
