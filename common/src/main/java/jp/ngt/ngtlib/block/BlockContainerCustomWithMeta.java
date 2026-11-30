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

import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * メタデータ持ちブロック
 * <p>1.20: the 1.12 metadata is the state property {@code meta} (0..15), 1:1.
 */
public abstract class BlockContainerCustomWithMeta extends BlockContainerCustom {
    public static final IntegerProperty META = IntegerProperty.create("meta", 0, 15);

    protected BlockContainerCustomWithMeta(LegacyBlockProps props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(META, Integer.valueOf(0)));
    }

    @Override
    public BlockState getStateFromMeta(int meta) {
        return this.defaultBlockState().setValue(META, meta & 15);
    }

    @Override
    public int getMetaFromState(BlockState state) {
        return state.getValue(META);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.getStateFromMeta(jp.ngt.ngtlib.item.ItemUtil.getPlacementMetadata(context.getItemInHand()));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(META);
    }

    /** 1.12 dropBlockAsItemWithChance: getItem(meta) */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> list = new ArrayList<>();
        // 1.12: if (getItem(0) != null) spawnAsEntity(getItem(meta)) - spawnAsEntity ignores empty stacks
        ItemStack drop = this.getItem(this.getMetaFromState(state));
        if (drop != null && !drop.isEmpty()) {
            list.add(drop);
        }
        return list;
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return this.getItem(BlockUtil.getMetadata(world, pos));
    }
}
