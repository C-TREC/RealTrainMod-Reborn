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
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public class EntityATC extends EntityElectricalWiring {
    private int signalLevel;

    public EntityATC(EntityType<? extends EntityATC> type, Level world) {
        super(type, world);
        // 1.12 setSize(1.0F, 0.0625F): the registered type size (RTMEntity)
        this.noCulling = true; // 1.12 ignoreFrustumCheck
    }

    public EntityATC(Level world) {
        this(RTMEntity.type(EntityATC.class), world);
    }

    @Override
    public boolean attackEntityFrom(DamageSource par1, float par2) {
        if (!this.level().isClientSide) {
            this.setSignalToRail(0);
        }
        return super.attackEntityFrom(par1, par2);
    }

    private void setSignalToRail(int signalLevel) {
        int x = NGTMath.floor(this.getX());
        int y = NGTMath.floor(this.getY());
        int z = NGTMath.floor(this.getZ());
        for (int i = 0; i < 8; ++i) {
            BlockEntity tile0 = BlockUtil.getTileEntity(this.level(), x, y - i, z);
            if (tile0 instanceof TileEntityLargeRailBase) {
                TileEntityLargeRailCore tile = ((TileEntityLargeRailBase) tile0).getRailCore();
                tile.setSignal(signalLevel);
                return;
            }
        }
        // port addition (external rails, jp.ngt.rtm.rail.ext): no RTM rail below: the external rails through this ATC
        // (no-op without a provider)
        jp.ngt.rtm.rail.ext.ExternalRailProvider ext = jp.ngt.rtm.rail.ext.ExternalRails.provider();
        if (ext != null) {
            ext.setSignalAt(this.level(), this.getX(), this.getY(), this.getZ(), signalLevel);
        }
    }

    @Override
    public int getElectricity() {
        return -1;
    }

    @Override
    public void setElectricity(int par1) {
        this.signalLevel = par1;
        this.setSignalToRail(this.signalLevel);
    }

    @Override
    protected void dropItems() {
        this.spawnAtLocation(ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.ATC.id), 0.0F);
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_ANTENNA_SEND;
    }
}
