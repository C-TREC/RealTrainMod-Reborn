package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12 RenderPlayerEvent.Post (RTMEventHandlerClient#onRenderPlayer): the gun muzzle flash (third person flag) with
 * the 1.12 GL modelview of that event (camera transform, see RenderBullet#onPlayerRender).
 */
@Mixin(PlayerRenderer.class)
public abstract class GunPlayerRenderMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("TAIL"))
    private void rtm$postRender(AbstractClientPlayer entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 off = ((PlayerRenderer) (Object) this).getRenderOffset(entity, partialTicks);
        double x = Mth.lerp(partialTicks, entity.xOld, entity.getX()) - cam.x + off.x;
        double y = Mth.lerp(partialTicks, entity.yOld, entity.getY()) - cam.y + off.y;
        double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - cam.z + off.z;
        Matrix4f cameraPose = new Matrix4f(poseStack.last().pose()).translate((float) -x, (float) -y, (float) -z);
        jp.ngt.rtm.entity.RenderBullet.onPlayerRender(entity, false, jp.ngt.rtm.entity.RenderBullet.viewOrigin(cameraPose, partialTicks));
    }
}
