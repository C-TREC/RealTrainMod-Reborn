package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import jp.ngt.rtm.entity.train.parts.EntityFloor;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.ngtlib.math.NGTMath;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.train.standing.Standing;

/**
 * Port addition (user decision 2026-11-30; 1.12 drew players upright): a player standing on a car (standing floor) or
 * sitting in it (a seat / the driver's seat) is drawn rolled with the car's cant, body and head together, about the
 * player's feet (standing) or the seat point (sitting) and the car's length axis: the same roll as the car body
 * (RenderVehicleBase: Y(yaw), X(-pitch), Z(roll)), without the slope. Sleeper berths (seat type 3) keep their own pose.
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerCantRenderMixin {
    @Unique
    private int rtm$cantPushed;

    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void rtm$cantPre(AbstractClientPlayer player, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        EntityVehicleBase car = rtm$car(player);
        if (car == null) {
            return;
        }
        float roll = car.prevRotationRoll + (car.rotationRoll - car.prevRotationRoll) * partialTicks;
        if (roll == 0.0F) {
            return;
        }
        float carYaw = car.yRotO + NGTMath.wrapAngle(car.getYRot() - car.yRotO) * partialTicks;
        // the dispatcher translated the pose to the player's (interpolated) position: rotate about it
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(carYaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        poseStack.mulPose(Axis.YP.rotationDegrees(-carYaw));
        this.rtm$cantPushed++;
    }

    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("RETURN"))
    private void rtm$cantPost(AbstractClientPlayer player, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (this.rtm$cantPushed > 0) {
            this.rtm$cantPushed--;
            poseStack.popPose();
        }
    }

    /** the car the player stands on or sits in, null otherwise (and for sleeper berths) */
    @Unique
    private static EntityVehicleBase rtm$car(AbstractClientPlayer player) {
        Standing s = Standing.get(player);
        if (s != null) {
            return s.car.isRemoved() ? null : s.car;
        }
        Entity v = player.getVehicle();
        if (v instanceof EntityFloor floor) {
            if (floor.getSeatType() == 3) {
                return null;
            }
            EntityVehicleBase car = floor.getParentVehicle();
            return car == null || car.isRemoved() ? null : car;
        }
        if (v instanceof EntityVehicleBase car) {
            return car;
        }
        return null;
    }
}
