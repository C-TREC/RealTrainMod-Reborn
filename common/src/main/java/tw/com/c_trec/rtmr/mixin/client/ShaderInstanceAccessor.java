package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.shaders.Uniform;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** LegacyGL draw fast path: keep the legacy_gl program bound between consecutive legacy draws */
@Mixin(ShaderInstance.class)
public interface ShaderInstanceAccessor {
    @Accessor("lastProgramId")
    static int rtm$getLastProgramId() {
        throw new AssertionError();
    }

    @Accessor("uniforms")
    List<Uniform> rtm$getUniforms();

    @Accessor("samplerNames")
    List<String> rtm$getSamplerNames();

    /** the shader whose apply() ran last (any shader) */
    @Accessor("lastAppliedShader")
    static ShaderInstance rtm$getLastAppliedShader() {
        throw new AssertionError();
    }

    @Accessor("blend")
    com.mojang.blaze3d.shaders.BlendMode rtm$getBlend();
}
