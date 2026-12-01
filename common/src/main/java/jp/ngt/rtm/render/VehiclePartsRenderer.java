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

package jp.ngt.rtm.render;

import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import net.minecraft.world.entity.Entity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class VehiclePartsRenderer extends EntityPartsRenderer<ModelSetVehicleBase> {
    /**
     * 台車の場合はfalse
     */
    private boolean isvehicle;

    static {
        // port (extension point): scripts that read entity.pantograph_F / _B directly see an add-on's smooth value
        // (interpolated between ticks, RTM's 0..40 scale); without one (NaN) exactly the integer field as before
        tw.com.c_trec.rtmr.compat.script.LegacyMembers.field(EntityVehicleBase.class, v -> scriptPantograph(v, 0),
                (v, x) -> v.pantograph_F = tw.com.c_trec.rtmr.compat.script.LegacyMembers.toInt32(x), "pantograph_F");
        tw.com.c_trec.rtmr.compat.script.LegacyMembers.field(EntityVehicleBase.class, v -> scriptPantograph(v, 1),
                (v, x) -> v.pantograph_B = tw.com.c_trec.rtmr.compat.script.LegacyMembers.toInt32(x), "pantograph_B");
    }

    private static Object scriptPantograph(EntityVehicleBase v, int id) {
        float smooth = v.pantographSmooth[id];
        if (Float.isNaN(smooth)) {
            noteBeyond(id, Float.NaN);
            return id == 0 ? v.pantograph_F : v.pantograph_B;
        }
        float prev = v.pantographSmoothPrev[id];
        float m = Float.isNaN(prev) ? smooth : prev + (smooth - prev) * net.minecraft.client.Minecraft.getInstance().getFrameTime();
        noteBeyond(id, m);
        return (double) (m * EntityVehicleBase.MAX_PANTOGRAPH_MOVE);
    }

    /**
     * port (extension point): the pantograph values past 1 (lower than RTM's lowest) an add-on drives, as last handed
     * to the renderer / a script; PartsRenderer#sigmoid carries on past 1 only for these values (render thread)
     */
    private static final float[] BEYOND = {Float.NaN, Float.NaN};

    private static void noteBeyond(int id, float m) {
        if (id >= 0 && id < 2) BEYOND[id] = m > 1.0F ? m : Float.NaN;
    }

    /** is x one of the pantograph values past 1 an add-on drives (as a script gets it: value * 40 / 40) */
    public static boolean isPantographBeyond(float x) {
        for (float b : BEYOND) {
            if (!Float.isNaN(b) && Math.abs(x - b) <= 1.0E-5F * Math.max(1.0F, b)) return true;
        }
        return false;
    }

    public VehiclePartsRenderer(String... par1) {
        super(par1);

        if (par1.length >= 1) {
            if ("true".equals(par1[0])) {
                this.isvehicle = true;
            } else if ("false".equals(par1[0])) {
                this.isvehicle = false;
            }
        }
    }

    @Override
    public void init(ModelSetVehicleBase par1, ModelObject par2) {
        super.init(par1, par2);
    }

    public float getWheelRotationR(Entity entity) {
        return this.getWheelRotation(entity, 1);
    }

    public float getWheelRotationL(Entity entity) {
        return getWheelRotation(entity, 0);
    }

    /**
     * @param id 0:L, 1:R
     */
    private float getWheelRotation(Entity entity, int id) {
        if (!this.isvehicle && entity instanceof EntityBogie) {
            EntityBogie bogie = (EntityBogie) entity;
            EntityTrainBase train = bogie.getTrain();
            if (train != null) {
                float f0 = (id == 0) ? train.getWheelRotationL() : train.getWheelRotationR(); // port: interpolated while rendering (AnimSmoothing)
                return f0 * (bogie.getBogieId() == 0 ? 1.0F : -1.0F);
            }
        } else if (entity instanceof EntityVehicleBase) {
            EntityVehicleBase vehicle = (EntityVehicleBase) entity;
            return (id == 0) ? vehicle.getWheelRotationL() : vehicle.getWheelRotationR(); // port: interpolated while rendering
        }
        return 0.0F;
    }

    public float getDoorMovementR(Entity entity) {
        return this.getDoorMovement(entity, 1);
    }

    public float getDoorMovementL(Entity entity) {
        return this.getDoorMovement(entity, 0);
    }

    /**
     * @param id 0:L, 1:R
     */
    private float getDoorMovement(Entity entity, int id) {
        if (this.isvehicle && entity instanceof EntityVehicleBase) {
            EntityVehicleBase vehicle = (EntityVehicleBase) entity;
            float f0 = (id == 0) ? vehicle.getDoorMoveL() : vehicle.getDoorMoveR(); // port: interpolated while rendering
            return f0 / (float) EntityVehicleBase.MAX_DOOR_MOVE;
        }
        return 0.0F;
    }

    public float getPantographMovementFront(Entity entity) {
        return this.getPantographMovement(entity, 0);
    }

    public float getPantographMovementBack(Entity entity) {
        return this.getPantographMovement(entity, 1);
    }

    /**
     * @param id 0:Front, 1:Back
     */
    private float getPantographMovement(Entity entity, int id) {
        if (this.isvehicle && entity instanceof EntityVehicleBase) {
            EntityVehicleBase vehicle = (EntityVehicleBase) entity;
            // port (extension point): an add-on's smooth value, interpolated between ticks
            float smooth = vehicle.pantographSmooth[id];
            if (!Float.isNaN(smooth)) {
                float prev = vehicle.pantographSmoothPrev[id];
                float m = Float.isNaN(prev) ? smooth : prev + (smooth - prev) * net.minecraft.client.Minecraft.getInstance().getFrameTime();
                noteBeyond(id, m);
                return m;
            }
            float f0 = (id == 0) ? vehicle.getPantograph_F() : vehicle.getPantograph_B(); // port: interpolated while rendering
            return f0 / (float) EntityVehicleBase.MAX_PANTOGRAPH_MOVE;
        }
        return 0.0F;
    }

    public float getPlayerYaw(Entity entity) {
        if (this.isRidden(entity)) {
            Entity rider = entity.getPassengers().get(0);
            return -rider.getYRot();
        }
        return 0.0F;
    }

    /**
     * 当ClientのプレーヤーがこのEntityに乗ってるのと同一か
     */
    public boolean isRidden(Entity entity) {
        if (entity != null && entity.isVehicle()) {
            boolean isHostPlayer = NGTUtilClient.getMinecraft().player == entity.getPassengers().get(0);
            return isHostPlayer;
        }
        return false;
    }
}