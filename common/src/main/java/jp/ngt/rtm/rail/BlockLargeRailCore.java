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

package jp.ngt.rtm.rail;

import jp.apple.appleextended.rail.TileEntityLargeRailSectionCore;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class BlockLargeRailCore extends BlockLargeRailBase {
    public BlockLargeRailCore() {
        super(false);
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        // meta 1: AppleExtended sectioned rail core
        return this.getMetaFromState(state) == 1 ? new TileEntityLargeRailSectionCore(pos, state) : new TileEntityLargeRailNormalCore(pos, state);
    }

    @Override
    public boolean isCore() {
        return true;
    }
}
