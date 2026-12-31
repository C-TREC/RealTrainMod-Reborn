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

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.train.VehicleMotion;

public class EntityCar extends EntityVehicle {
    public EntityCar(EntityType<?> type, Level world) {
        super(type, world);
        this.setStepHeight(2.0F);
        this.renderDelayTicks = 1;
        this.motion = new VehicleMotion(0.6D);
    }

    /** 1.12 constructor EntityCar(World) */
    public EntityCar(Level world) {
        this(jp.ngt.rtm.RTMEntity.type(EntityCar.class), world);
    }

    @Override
    protected ItemStack getVehicleItem() {
        return ItemUtil.create(RTMItem.itemVehicle, 1, 0);
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.VEHICLE_CAR;
    }
}
