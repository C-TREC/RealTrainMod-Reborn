package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.shaders.Uniform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * LegacyGL draw fast path (RenderPerf.uniforms): Uniform#set marks the uniform dirty and Uniform#upload clears it, so a
 * uniform that is not dirty holds exactly the value last sent to its program.
 */
@Mixin(Uniform.class)
public interface UniformAccessor {
    @Accessor("dirty")
    boolean rtm$isDirty();
}
