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

import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.block.BlockSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class TileEntitySlot extends BlockEntity implements ITickableTileEntity {
    private int count;

    public TileEntitySlot(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntitySlot.class), pos, state);
    }

    @Override
    public void update() {
        ++count;
        if (count > 4) {
            count = 0;
        }

        // 1.12 World#isBlockPowered -> Level#hasNeighborSignal
        if (count == 0 && this.level.hasNeighborSignal(this.getBlockPos())) {
            if (!this.level.isClientSide) {
                ((BlockSlot) RTMBlock.slot).inhaleLiquid(this.level, this.getBlockPos().getX(), this.getBlockPos().getY(), this.getBlockPos().getZ());
            }
        }
    }
}
