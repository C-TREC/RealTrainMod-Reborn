package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.audio.Listener;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.ngtlib.sound.LegacyAttenuation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * port: 1.12 Library#setListenerPosition re-ran every source's distance gain (see LegacyAttenuation). 1.20.1 sets the
 * listener position and orientation separately (1.20.2+: one setTransform); the gain only depends on the position.
 */
@Mixin(Listener.class)
public abstract class ListenerLegacyAttenuationMixin {
    @Inject(method = "setListenerPosition", at = @At("TAIL"))
    private void rtm$setListenerPosition(Vec3 position, CallbackInfo ci) {
        LegacyAttenuation.onListenerMoved(position);
    }
}
