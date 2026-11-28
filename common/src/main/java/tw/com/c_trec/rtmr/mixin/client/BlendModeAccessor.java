package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.shaders.BlendMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** LegacyGL draw fast path: the blend mode whose apply() ran last (ShaderInstance#apply skips it when it is this one) */
@Mixin(BlendMode.class)
public interface BlendModeAccessor {
    @Accessor("lastApplied")
    static BlendMode rtm$getLastApplied() {
        throw new AssertionError();
    }
}
