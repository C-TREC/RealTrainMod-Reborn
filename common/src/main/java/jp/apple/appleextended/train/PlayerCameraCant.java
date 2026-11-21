/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.train;

import jp.apple.appleextended.config.AppleConfig;
import jp.apple.appleextended.train.render.TrainBodySway;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * 車両のカントにプレイヤー視点を追従させる。
 * 運転席・座席・立ち乗りに対応。
 * 1.12: EntityViewRenderEvent.CameraSetup (roll and pitch added before the camera rotation; GL order Z, X, Y).
 * port: mixin tw.com.c_trec.rtmr.appleextended.mixin.GameRendererCameraMixin calls {@link #computeCameraAngles} where
 * GameRenderer#renderLevel rotates the view and applies Z(roll), then X(pitch delta), before the vanilla X / Y
 * rotations: the same matrix as the 1.12 rotate(roll, Z) rotate(pitch, X) rotate(yaw + 180, Y).
 */
@Environment(EnvType.CLIENT)
public class PlayerCameraCant {
    private static final float ROLL_SIGN = 1.0F;

    /**
     * @return {roll, pitch delta} in degrees, or null for no change
     */
    public static float[] computeCameraAngles(Camera camera, float partialTicks) {
        if (!AppleConfig.enableCantCamera) {
            return null;
        }

        Player player = Minecraft.getInstance().player;
        // CameraSetup was posted for the render view entity
        if (player == null || camera.getEntity() != player) return null;

        EntityTrainBase train = findTrain(player);
        if (train == null) return null;

        float pt = partialTicks;
        float roll = train.prevRotationRoll + (train.rotationRoll - train.prevRotationRoll) * pt;
        if (roll == 0.0F) return null;

        float trainYaw = train.yRotO
                + Mth.wrapDegrees(train.getYRot() - train.yRotO) * pt;
        // 1.12: CameraSetup yaw = entity yaw + 180 and viewYaw = yaw - 180, i.e. the interpolated player yaw
        float viewYaw = player.getViewYRot(pt);
        double delta = Math.toRadians(Mth.wrapDegrees(trainYaw + viewYaw));

        float amount = ROLL_SIGN * roll;
        float[] result = {amount * (float) Math.cos(delta), amount * (float) Math.sin(delta)};
        if (AppleConfig.enableBodySway) {
            // 1.12 updated the sway state here and did not use the result. Kept; no visible effect since the port
            // draws no body sway (KaizPatchX behavior, user decision 2026-11-11 item 3)
            TrainBodySway.update(train);
            TrainBodySway.getTotalRoll(train, partialTicks);
        }
        return result;
    }

    private static EntityTrainBase findTrain(Player player) {
        if (player.isPassenger()) {
            Entity riding = player.getVehicle();
            if (riding instanceof EntityTrainBase) {
                return (EntityTrainBase) riding;           // 運転席
            }
            if (riding instanceof EntityVehiclePart) {      // 座席
                EntityVehicleBase<?> vehicle = ((EntityVehiclePart) riding).getParentVehicle();
                return vehicle instanceof EntityTrainBase ? (EntityTrainBase) vehicle : null;
            }
            return null;
        }
        return PlayerCameraTrain.getStandingTrain();        // 立ち乗り
    }
}
