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

package jp.ngt.ngtlib.block;

import jp.ngt.ngtlib.item.ItemArgHolderBase;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

public class BlockArgHolder extends ItemArgHolderBase<BlockArgHolder> {
    private BlockState state;
    private BlockGetter access;

    public BlockState getBlockState() {
        return this.state;
    }

    public BlockArgHolder setBlockState(BlockState par1) {
        this.state = par1;
        return this;
    }

    /** 1.12 IBlockAccess -> 1.20 BlockGetter */
    public BlockGetter getBlockAccess() {
        return this.access;
    }

    public BlockArgHolder setBlockAccess(BlockGetter par1) {
        this.access = par1;
        return this;
    }
}
