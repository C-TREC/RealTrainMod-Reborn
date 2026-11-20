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

import jp.apple.appleextended.arse.tileentity.TileEntitySoundRemover;
import jp.apple.appleextended.block.AppleTileBlock;
import jp.ngt.ngtlib.block.LegacyBlockProps;
import jp.ngt.ngtlib.block.LegacyMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12: {@code Block(Material.IRON)} (sound STONE), hardness 2, "arse:sound_remover", unlocalized "sound_remover",
 * tab applelib_tab.
 */
public class SoundRemover extends AppleTileBlock {
    public SoundRemover() {
        super(LegacyBlockProps.of(LegacyMaterial.IRON).opaqueCube().hardness(2.0F));
    }

    @Override
    protected BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntitySoundRemover(pos, state);
    }

    @Override
    protected boolean onBlockActivated(Level worldIn, BlockPos pos, BlockState state, Player playerIn,
                                       InteractionHand hand, Direction facing, float hitX, float hitY, float hitZ) {
        if (!worldIn.isClientSide) {
            BlockEntity te = worldIn.getBlockEntity(pos);
            if (te instanceof TileEntitySoundRemover) {
                TileEntitySoundRemover tesr = (TileEntitySoundRemover) te;

                boolean nextMode = !tesr.isUseRS();
                tesr.setUseRS(nextMode);

                String modeStr = nextMode ? "RS信号が必要 (ON)" : "常に動作 (OFF)";
                playerIn.sendSystemMessage(Component.literal("[ARSE] モード切替: " + modeStr));
            }
        }
        return true;
    }
}
