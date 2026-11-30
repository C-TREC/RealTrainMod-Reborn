/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.entity.vehicle;

public final class VehicleController {
    private static final float MOVE_STRAFE = 1.0F;
    private static final float MOVE_FORWARD = 1.0F;

    private final double[] prevPos = new double[3];
    private double moveDistance;

    private float prevYaw;
    private float rotation;

    /**
     * 無人の場合のみ更新
     */
    public void onUpdate(EntityVehicle vehicle) {
        float moveStrafe = 0.0F;
        float moveForward = 0.0F;

        if (this.moveDistance > 0.0D) {
            double d0 = (double) net.minecraft.util.Mth.sqrt((float) vehicle.distanceToSqr(this.prevPos[0], this.prevPos[1], this.prevPos[2])); // 1.12 getDistance (float sqrt);
            if (d0 < this.moveDistance) {
                moveForward = MOVE_FORWARD * (float) (1.0D - (d0 / this.moveDistance));
            } else {
                this.moveDistance = 0.0D;
            }
        }

        if (this.rotation != 0.0F) {
            float f0 = vehicle.getYRot() - this.prevYaw;
            if (Math.abs(this.rotation) > Math.abs(f0)) {
                moveStrafe = MOVE_STRAFE;
            } else {
                this.rotation = 0.0F;
            }
        }

        vehicle.updateMotion(null, moveStrafe, moveForward);
    }

    public void setMoveDistance(EntityVehicle vehicle, double par1) {
        this.prevPos[0] = vehicle.getX();
        this.prevPos[1] = vehicle.getY();
        this.prevPos[2] = vehicle.getZ();
        this.moveDistance = par1;
    }

    public void addYaw(EntityVehicle vehicle, float par1) {
        this.prevYaw = vehicle.getYRot();
        this.rotation = par1;
    }
}