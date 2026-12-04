package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyTranslucentPass;

/**
 * Right after the vanilla clouds (before rain / snow): RTM's translucent pass when the camera is below the clouds
 * ({@link LegacyTranslucentPass#afterClouds}, the 1.12 order: 1.12 drew the clouds before the terrain then).
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererCloudsMixin {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FDDD)V",
            shift = At.Shift.AFTER))
    private void rtm$afterClouds(CallbackInfo ci) {
        LegacyTranslucentPass.afterClouds();
    }
}
