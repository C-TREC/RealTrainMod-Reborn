package tw.com.c_trec.rtmr.mixin.fixrtm.client;

import com.anatawa12.fixRtm.asm.config.MainConfig;
import com.mojang.blaze3d.audio.Library;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.nio.IntBuffer;

/**
 * fixRTM MainConfig.expandPlayableSoundCount (1.12: SoundSystemConfig.setNumberNormalChannels(1024) and
 * setNumberStreamingChannels(32) in FixRtm.preInit, client). port: 1.20 sizes its channel pools from the number of
 * mono sources the OpenAL context has: streaming = clamp(sqrt(n), 2, 8), static = clamp(n - streaming, 8, 255).
 * With the option on, the context is asked for 1024 + 32 mono sources and the upper bounds are raised to 32 / 1024,
 * which gives the 1.12 pools of 1024 normal and 32 streaming channels when OpenAL grants them (fewer sources granted
 * = smaller pools, as before). If OpenAL refuses the request, the context is created as without the option.
 */
@Mixin(Library.class)
public abstract class SoundLibraryMixin {
    private static final int RTM$NORMAL = 1024;
    private static final int RTM$STREAMING = 32;

    @Redirect(method = "init", at = @At(value = "INVOKE", remap = false,
            target = "Lorg/lwjgl/openal/ALC10;alcCreateContext(JLjava/nio/IntBuffer;)J"))
    private long rtm$expandSources(long device, IntBuffer attributes) {
        if (!MainConfig.expandPlayableSoundCount) {
            return ALC10.alcCreateContext(device, attributes);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            int n = 0;
            while (attributes != null && attributes.get(attributes.position() + n) != 0) n += 2;
            IntBuffer expanded = stack.callocInt(n + 5);
            for (int i = 0; i < n; ++i) expanded.put(attributes.get(attributes.position() + i));
            expanded.put(ALC11.ALC_MONO_SOURCES).put(RTM$NORMAL + RTM$STREAMING);
            expanded.put(ALC11.ALC_STEREO_SOURCES).put(RTM$STREAMING);
            expanded.put(0).flip();
            long context = ALC10.alcCreateContext(device, expanded);
            if (context != 0L) {
                return context;
            }
            ALC10.alcGetError(device); // clear the error of the refused request
        }
        return ALC10.alcCreateContext(device, attributes);
    }

    @ModifyConstant(method = "init", constant = @Constant(intValue = 8, ordinal = 0))
    private int rtm$streamingMax(int max) {
        return MainConfig.expandPlayableSoundCount ? RTM$STREAMING : max;
    }

    @ModifyConstant(method = "init", constant = @Constant(intValue = 255))
    private int rtm$staticMax(int max) {
        return MainConfig.expandPlayableSoundCount ? RTM$NORMAL : max;
    }
}
