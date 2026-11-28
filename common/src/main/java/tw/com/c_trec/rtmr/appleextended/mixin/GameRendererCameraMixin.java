package tw.com.c_trec.rtmr.appleextended.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import jp.apple.appleextended.train.PlayerCameraCant;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * AppleExtended PlayerCameraCant (1.12 EntityViewRenderEvent.CameraSetup roll / pitch): right before renderLevel
 * rotates the view by the camera pitch (first Camera#getXRot call), Z(roll) and X(pitch delta) go onto the view pose,
 * so the view rotation is Z(roll) X(pitch + delta) Y(yaw + 180) as in 1.12.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererCameraMixin {
    @Shadow
    @Final
    private Camera mainCamera;

    /** port (standing floor, 2026-11-28): the standing player's view direction turned with its car, before Camera#setup */
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void rtmr$standingView(float partialTicks, long finishTimeNano, PoseStack poseStack, CallbackInfo ci) {
        tw.com.c_trec.rtmr.train.standing.client.StandingCamera.onFrame(partialTicks);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getXRot()F", ordinal = 0))
    private void rtm$aeCantCamera(float partialTicks, long finishTimeNano, PoseStack poseStack, CallbackInfo ci) {
        float[] angles = PlayerCameraCant.computeCameraAngles(this.mainCamera, partialTicks);
        if (angles != null) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(angles[0]));
            poseStack.mulPose(Axis.XP.rotationDegrees(angles[1]));
        }
    }
}
