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

package jp.apple.appleextended.artpe.block;

import jp.apple.appleextended.artpe.ARTPECore;
import jp.apple.appleextended.artpe.ARTPEGuiHandler;
import jp.apple.appleextended.artpe.tileentity.TileEntityTrainPlacer;
import jp.apple.appleextended.block.AppleTileBlock;
import jp.ngt.ngtlib.block.LegacyBlockProps;
import jp.ngt.ngtlib.block.LegacyMaterial;
import jp.ngt.rtm.compat.gui.LegacyGuiHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12: {@code Block(Material.IRON)}, hardness 2, "artpe:trainplacerblock", unlocalized "trainplacerblock",
 * tab applelib_tab (registered in RegistryHandler).
 */
public class BlockTrainPlacer extends AppleTileBlock {
    public BlockTrainPlacer() {
        super(LegacyBlockProps.of(LegacyMaterial.IRON).opaqueCube().hardness(2.0F));
    }

    @Override
    protected boolean onBlockActivated(Level world, BlockPos pos, BlockState state, Player player, InteractionHand hand,
                                       Direction facing, float hitX, float hitY, float hitZ) {
        if (world.isClientSide) {
            return true;
        }

        BlockEntity te = world.getBlockEntity(pos);
        if (!(te instanceof TileEntityTrainPlacer)) {
            System.out.println("Error: TileEntity not found at " + pos);
            return false;
        }

        LegacyGuiHandler.openGui(player, ARTPECore.MODID, ARTPEGuiHandler.GUI_ID_TRAIN_PLACER, world, pos.getX(), pos.getY(),
                pos.getZ());
        return true;
    }

    @Override
    protected BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityTrainPlacer(pos, state);
    }
}
