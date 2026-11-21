package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.SoundBuffer;
import tw.com.c_trec.rtmr.ngtlib.sound.LegacyAttenuation;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.openal.AL10;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * port: 1.12 paulscode software linear attenuation (AL_GAIN = distance gain * volume) for RTM sounds with a
 * multi-channel buffer, which OpenAL would not attenuate at all. See {@link LegacyAttenuation}. Channels that never
 * get {@link #rtm$enableLegacyAttenuation} (every non-RTM sound, every mono buffer) behave exactly as vanilla.
 */
@Mixin(Channel.class)
public abstract class ChannelLegacyAttenuationMixin implements LegacyAttenuation.ChannelExt {
    @Shadow
    @Final
    private int source;

    /** 1.12 distOrRoll; <= 0 = not requested */
    @Unique
    private float rtm$maxDist = -1.0F;
    /** channels of the attached buffer/stream; 0 = nothing attached yet */
    @Unique
    private int rtm$channels;
    /** the volume the engine set (SoundEngine#calculateVolume, 1.12 sourceVolume) */
    @Unique
    private float rtm$volume = 1.0F;
    @Unique
    private Vec3 rtm$position = Vec3.ZERO;
    @Unique
    private boolean rtm$registered;
    @Unique
    private float rtm$gain = -1.0F;

    @Inject(method = "setVolume", at = @At("HEAD"), cancellable = true)
    private void rtm$setVolume(float volume, CallbackInfo ci) {
        this.rtm$volume = volume;
        if (this.rtm$registered) {
            this.rtm$applyGain();
            ci.cancel();
        }
    }

    @Inject(method = "setSelfPosition", at = @At("TAIL"))
    private void rtm$setSelfPosition(Vec3 position, CallbackInfo ci) {
        this.rtm$position = position;
        if (this.rtm$registered) {
            this.rtm$applyGain();
        }
    }

    @Inject(method = "attachStaticBuffer", at = @At("TAIL"))
    private void rtm$attachStaticBuffer(SoundBuffer buffer, CallbackInfo ci) {
        this.rtm$channels = ((SoundBufferAccessor) buffer).rtm$getFormat().getChannels();
        this.rtm$refresh();
    }

    @Inject(method = "attachBufferStream", at = @At("TAIL"))
    private void rtm$attachBufferStream(AudioStream stream, CallbackInfo ci) {
        this.rtm$channels = stream.getFormat().getChannels();
        this.rtm$refresh();
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void rtm$destroy(CallbackInfo ci) {
        if (this.rtm$registered) {
            this.rtm$registered = false;
            LegacyAttenuation.unregister(this);
        }
    }

    @Override
    public void rtm$enableLegacyAttenuation(float maxDist) {
        this.rtm$maxDist = maxDist;
        this.rtm$refresh();
    }

    @Override
    public void rtm$listenerMoved() {
        if (this.rtm$registered) {
            this.rtm$applyGain();
        }
    }

    @Override
    public float rtm$legacyGain() {
        return this.rtm$registered ? this.rtm$gain : -1.0F;
    }

    @Override
    public int rtm$channelCount() {
        return this.rtm$channels;
    }

    @Override
    public int rtm$source() {
        return this.source;
    }

    @Override
    public float rtm$engineVolume() {
        return this.rtm$volume;
    }

    /** active once both the 1.12 distance and a multi-channel buffer are known (the order differs per sound) */
    @Unique
    private void rtm$refresh() {
        if (!this.rtm$registered && this.rtm$maxDist > 0.0F && this.rtm$channels > 1) {
            this.rtm$registered = true;
            LegacyAttenuation.register(this);
            this.rtm$applyGain();
        }
    }

    /** paulscode SourceLWJGLOpenAL#positionChanged: AL_GAIN = gain * sourceVolume */
    @Unique
    private void rtm$applyGain() {
        double distance = this.rtm$position.distanceTo(LegacyAttenuation.listenerPosition());
        this.rtm$gain = LegacyAttenuation.gain(distance, this.rtm$maxDist);
        AL10.alSourcef(this.source, AL10.AL_GAIN, this.rtm$volume * this.rtm$gain);
    }
}
