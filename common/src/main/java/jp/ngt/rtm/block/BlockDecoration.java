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

package jp.ngt.rtm.block;

import com.anatawa12.fixRtm.rtm.block.BlockDecorationKt;
import jp.ngt.ngtlib.block.BlockContainerCustom;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.rtm.block.tileentity.TileEntityDecoration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

public class BlockDecoration extends BlockContainerCustom {
    public BlockDecoration() {
        super(LegacyBlockProps.of(LegacyMaterial.ROCK));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityDecoration(pos, state);
    }

    /**
     * port: user decision 2026-11-13: decoration blocks are craftable and placing one consumes the item (1.12 never
     * consumed it and dropped nothing), so breaking one drops the decoration item with its model (creative breaks drop
     * nothing, as for every block).
     */
    @Override
    public java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        BlockEntity tile = builder.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
        java.util.List<ItemStack> list = new java.util.ArrayList<>();
        if (tile instanceof TileEntityDecoration) {
            ItemStack stack = new ItemStack(jp.ngt.rtm.RTMItem.decoration_block);
            jp.ngt.rtm.item.ItemDecoration.setModel(stack, ((TileEntityDecoration) tile).getModelName());
            list.add(stack);
        }
        return list;
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockDecorationKt.getPickBlock(world, pos);
    }
}
