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
            boolean found = false;
            for (int i = 0; i < 8; ++i) {
                BlockEntity tile = BlockUtil.getTileEntity(this.level(),
                        this.tileEW.getPos().getX(), this.tileEW.getPos().getY() - i, this.tileEW.getPos().getZ());
                if (tile != null && tile instanceof TileEntityLargeRailBase) {
                    if (!((TileEntityLargeRailBase) tile).requestCore()) {
                        // the rail's core is in a chunk not loaded yet: the last result until it has loaded
                        // (reading it would make the server thread wait for that chunk)
                        found = this.findTrain;
                    } else {
                        found = ((TileEntityLargeRailBase) tile).isTrainOnRail();
                    }
                    break;
                }
            }
            this.findTrain = found;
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
