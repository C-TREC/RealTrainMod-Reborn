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

package jp.apple.appleextended.arse.block;

import jp.apple.appleextended.arse.core.ARSE;
import jp.apple.appleextended.arse.tileentity.TileEntitySounder;
import jp.apple.appleextended.block.AppleTileBlock;
import jp.ngt.ngtlib.block.LegacyBlockProps;
import jp.ngt.ngtlib.block.LegacyMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12: {@code Block(Material.ROCK)}, sound STONE, no hardness set (0: breaks instantly; drops only with a pickaxe,
 * as rock needs a tool), "arse:sounder", unlocalized "sounder", tab applelib_tab (registered in ARSE#preInit).
 */
public class Sounder extends AppleTileBlock {
    public Sounder() {
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).sound(SoundType.STONE).opaqueCube());
    }

    @Override
    protected BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntitySounder(pos, state);
    }

    @Override
    protected boolean onBlockActivated(Level worldIn, BlockPos pos, BlockState state, Player playerIn,
                                       InteractionHand hand, Direction facing, float hitX, float hitY, float hitZ) {
        if (worldIn.isClientSide) {
            BlockEntity te = worldIn.getBlockEntity(pos);
            if (te instanceof TileEntitySounder) {
                ARSE.proxy.openSounderGui((TileEntitySounder) te);
            }
        }
        return true;
    }
}
