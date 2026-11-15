package jp.ngt.rtm.mixin.client;

import com.mojang.blaze3d.audio.Listener;
import com.mojang.blaze3d.audio.ListenerTransform;
import jp.ngt.ngtlib.sound.LegacyAttenuation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** port: 1.12 Library#setListenerPosition re-ran every source's distance gain (see LegacyAttenuation) */
@Mixin(Listener.class)
public abstract class ListenerLegacyAttenuationMixin {
    @Inject(method = "setTransform", at = @At("TAIL"))
    private void rtm$setTransform(ListenerTransform transform, CallbackInfo ci) {
        LegacyAttenuation.onListenerMoved(transform.position());
    }
}
