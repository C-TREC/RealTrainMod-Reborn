package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import jp.ngt.rtm.entity.train.parts.EntityFloor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12 RTMEventHandlerClient#onRenderPlayer (RenderPlayerEvent.Pre / Post): a player on a sleeper berth seat (seat
 * type 3) is drawn with glRotatef(90, 0, 0, 1) and glRotatef(270, 0, 1, 0) applied to the modelview of the event,
 * i.e. before RenderLivingBase translated to the player (x, y - sneak offset, z relative to the camera). The 1.20
 * dispatcher has already translated by that vector v, so the same matrix is cam * T(v) * T(-v) * R * T(v).
 * (1.12 also set mainModel.isRiding = false, which doRender overwrote right after; no effect, not reproduced.)
 */
@Mixin(PlayerRenderer.class)
public abstract class SleeperSeatRenderMixin {
    @Unique
    private int rtm$pushed;

    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void rtm$sleeperPre(AbstractClientPlayer player, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!(player.isPassenger() && player.getVehicle() instanceof EntityFloor && ((EntityFloor) player.getVehicle()).getSeatType() == 3)) {//寝台
            return;
        }
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 offset = ((PlayerRenderer) (Object) this).getRenderOffset(player, partialTicks);
        float x = (float) (Mth.lerp(partialTicks, player.xOld, player.getX()) - cam.x + offset.x);
        float y = (float) (Mth.lerp(partialTicks, player.yOld, player.getY()) - cam.y + offset.y);
        float z = (float) (Mth.lerp(partialTicks, player.zOld, player.getZ()) - cam.z + offset.z);
        poseStack.pushPose();
        poseStack.translate(-x, -y, -z);
        poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(270.0F));
        poseStack.translate(x, y, z);
        this.rtm$pushed++;
    }

    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
    private void rtm$sleeperPost(AbstractClientPlayer player, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (this.rtm$pushed > 0) {
            this.rtm$pushed--;
            poseStack.popPose();
        }
    }
}
