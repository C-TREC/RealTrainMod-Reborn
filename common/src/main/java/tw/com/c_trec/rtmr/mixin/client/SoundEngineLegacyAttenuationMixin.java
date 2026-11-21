package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import tw.com.c_trec.rtmr.ngtlib.sound.LegacyAttenuation;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * port: hands the 1.12 attenuation distance of an RTM sound to its channel, right after SoundEngine#play queued the
 * channel setup (volume, pitch, linearAttenuation(max(volume, 1) * attenuationDistance), position) and before the
 * buffer is attached. Same distance as 1.12 SoundManager#playSound ({@code 16 * max(volume, 1)}, fixed at start).
 * See {@link LegacyAttenuation}.
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineLegacyAttenuationMixin implements LegacyAttenuation.EngineExt {
    @Shadow
    @Final
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    @Inject(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/ChannelAccess$ChannelHandle;execute(Ljava/util/function/Consumer;)V",
            ordinal = 0, shift = At.Shift.AFTER))
    private void rtm$afterChannelSetup(SoundInstance sound, CallbackInfo ci) {
        if (!LegacyAttenuation.ENABLED || sound.getAttenuation() != SoundInstance.Attenuation.LINEAR || sound.isRelative()
                || !LegacyAttenuation.isRtmSound(sound)) {
            return;
        }
        ChannelAccess.ChannelHandle handle = this.instanceToChannel.get(sound);
        if (handle == null) {
            return;
        }
        float maxDist = Math.max(sound.getVolume(), 1.0F) * (float) sound.getSound().getAttenuationDistance();
        handle.execute((Channel channel) -> ((LegacyAttenuation.ChannelExt) channel).rtm$enableLegacyAttenuation(maxDist));
    }

    @Override
    public Map<SoundInstance, ChannelAccess.ChannelHandle> rtm$instanceToChannel() {
        return this.instanceToChannel;
    }
}
