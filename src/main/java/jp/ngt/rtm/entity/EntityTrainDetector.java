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

package jp.ngt.rtm.entity;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.electric.SignalLevel;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public class EntityTrainDetector extends EntityElectricalWiring {
    private boolean findTrain;

    public EntityTrainDetector(EntityType<? extends EntityTrainDetector> type, Level world) {
        super(type, world);
        // 1.12 setSize(1.0F, 0.0625F): the registered type size (RTMEntity)
        this.noCulling = true; // 1.12 ignoreFrustumCheck
    }

    public EntityTrainDetector(Level world) {
        this(RTMEntity.type(EntityTrainDetector.class), world);
    }

    @Override
    public void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);
    }

    @Override
    public void readEntityFromNBT(CompoundTag nbt) {
        super.readEntityFromNBT(nbt);
    }

    @Override
    public void onUpdate() {
        if (!this.level().isClientSide) {
            this.findTrain = false;
            boolean foundRail = false;
            for (int i = 0; i < 8; ++i) {
                BlockEntity tile = BlockUtil.getTileEntity(this.level(),
                        this.tileEW.getPos().getX(), this.tileEW.getPos().getY() - i, this.tileEW.getPos().getZ());
                if (tile != null && tile instanceof TileEntityLargeRailBase) {
                    this.findTrain = ((TileEntityLargeRailBase) tile).isTrainOnRail();
                    foundRail = true;
                    break;
                }
            }
            jp.ngt.rtm.rail.ext.ExternalRailProvider ext;
            if (!foundRail && (ext = jp.ngt.rtm.rail.ext.ExternalRails.provider()) != null) {
                // port addition (external rails, jp.ngt.rtm.rail.ext): no RTM rail below: an RTM train on an external
                // rail through the detector (null = no external rail there)
                Boolean occupied = ext.isOccupiedAt(this.level(), this.getX(), this.getY(), this.getZ());
                if (occupied != null) {
                    this.findTrain = occupied;
                }
            }
        }

        super.onUpdate();
    }

    @Override
    public int getElectricity() {
        return this.findTrain ? SignalLevel.STOP.level : SignalLevel.PROCEED.level;
    }

    @Override
    public void setElectricity(int par1) {
    }

    @Override
    protected void dropItems() {
        this.spawnAtLocation(ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.TRAIN_DETECTOR.id), 0.0F);
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_ANTENNA_RECEIVE;
    }
}
