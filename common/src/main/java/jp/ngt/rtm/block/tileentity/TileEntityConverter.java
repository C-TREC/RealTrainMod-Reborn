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

import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class TileEntityConverter extends TileEntityCustom implements ITickableTileEntity {
    private int[] corePos = {0, 0, 0};
    private TileEntityConverterCore core;

    public TileEntityConverter(BlockPos pos, BlockState state) {
        this(NGTRegHandler.getTileEntityType(TileEntityConverter.class), pos, state);
    }

    protected TileEntityConverter(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.corePos = nbt.getIntArray("core");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putIntArray("core", this.corePos);
        return nbt;
    }

    @Override
    public void update() {
        if (this.getCore() != null) {
            if (this.level.getBestNeighborSignal(this.getPos()) > 0) {
                this.core.powered = true;
            }
        }
    }

    /**
     * null有り
     */
    public TileEntityConverterCore getCore() {
        if (this.core == null) {
            BlockEntity tile = BlockUtil.getTileEntity(this.getWorld(), this.corePos[0], this.corePos[1], this.corePos[2]);
            if (tile instanceof TileEntityConverterCore) {
                this.core = (TileEntityConverterCore) tile;
            }
        }
        return this.core;
    }

    public void setCorePos(int x, int y, int z) {
        this.corePos = new int[]{x, y, z};
    }

    @Override
    public void setPos(int x, int y, int z, int prevX, int prevY, int prevZ) {
        super.setPos(x, y, z, prevX, prevY, prevZ);
        this.corePos[0] += prevX - x;
        this.corePos[1] += prevY - y;
        this.corePos[2] += prevZ - z;
    }
}
