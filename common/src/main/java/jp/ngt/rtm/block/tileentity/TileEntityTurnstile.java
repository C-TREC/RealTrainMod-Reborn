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

package jp.ngt.rtm.block.tileentity;

import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

@SuppressWarnings("rawtypes")
public class TileEntityTurnstile extends TileEntityMachineBase {
    private int count = 0;

    public TileEntityTurnstile(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityTurnstile.class), pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.count = nbt.getInt("Count");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putInt("Count", this.count);
        return nbt;
    }

    @Override
    public void update() {
        super.update();
        if (this.count > 0) {
            --this.count;
        }
    }

    /**
     * 通り抜けられる
     */
    public boolean canThrough() {
        return this.count > 0;
    }

    public void setCount(int par1) {
        this.count = par1;
        if (!this.level.isClientSide) {
            this.sendPacket();
        }
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_TURNSTILE;
    }
}
