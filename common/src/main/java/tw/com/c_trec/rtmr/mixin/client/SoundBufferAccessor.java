package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.audio.SoundBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import javax.sound.sampled.AudioFormat;

/** channel count of a static buffer (ChannelLegacyAttenuationMixin) */
@Mixin(SoundBuffer.class)
public interface SoundBufferAccessor {
    @Accessor("format")
    AudioFormat rtm$getFormat();
}
