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
    /** a signal not yet set on the rail because its core's chunk was not loaded (retried each tick), or -1 */
    private int pendingRailSignal = -1;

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
        this.pendingRailSignal = -1;
        int x = NGTMath.floor(this.getX());
        int y = NGTMath.floor(this.getY());
        int z = NGTMath.floor(this.getZ());
        for (int i = 0; i < 8; ++i) {
            BlockEntity tile0 = BlockUtil.getTileEntity(this.level(), x, y - i, z);
            if (tile0 instanceof TileEntityLargeRailBase) {
                if (!((TileEntityLargeRailBase) tile0).requestCore()) {
                    // the core's chunk is not loaded: set once it has loaded (onUpdate) instead of the server
                    // thread waiting for that chunk
                    this.pendingRailSignal = signalLevel;
                    return;
                }
                TileEntityLargeRailCore tile = ((TileEntityLargeRailBase) tile0).getRailCore();
                if (tile != null) { // 1.12 threw a NullPointerException for a rail without its core
                    tile.setSignal(signalLevel);
                }
                return;
            }
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (this.pendingRailSignal >= 0 && !this.level().isClientSide) {
            this.setSignalToRail(this.pendingRailSignal);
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
