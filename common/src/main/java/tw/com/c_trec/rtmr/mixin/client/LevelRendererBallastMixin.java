package tw.com.c_trec.rtmr.mixin.client;

import tw.com.c_trec.rtmr.rail.RailBallastInvalidator;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** port (user decision 2026-11-12: K): RTM ballast is rebuilt with its chunk section, as in KaizPatchX (RailBallastInvalidator) */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererBallastMixin {
    @Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"))
    private void rtm$markBallast(int x, int y, int z, boolean reRenderOnMainThread, CallbackInfo ci) {
        RailBallastInvalidator.markSection(x, y, z);
    }
}
