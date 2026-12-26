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

import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.IFluidBarrier;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12: Material.ROCK, not opaque, not full cube, CUTOUT layer, ladder, faces against itself are culled.
 * 1.20: render layer CUTOUT (RTMClient), ladder via the minecraft:climbable tag, culling via skipRendering.
 */
public class BlockIronPillar extends Block implements IFluidBarrier {
    private static final LegacyBlockProps PROPS = LegacyBlockProps.of(LegacyMaterial.ROCK).hardness(2.0F).resistance(10.0F).lightOpacity(1);

    public BlockIronPillar() {
        super(PROPS.build());
    }

    @Override
    public boolean stopsFluids() {
        return PROPS.material.blocksMovement;
    }

    /** a bucket or dispenser asks this before it pours a fluid here */
    @Override
    public boolean canBeReplaced(BlockState state, Fluid fluid) {
        return !this.stopsFluids() && super.canBeReplaced(state, fluid);
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return PROPS.getLightBlock();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return false;
    }

    /** 1.12 shouldSideBeRendered: hidden against another iron pillar */
    @Override
    public boolean skipRendering(BlockState state, BlockState adjacent, Direction side) {
        return adjacent.is(this) || super.skipRendering(state, adjacent, side);
    }

    /** 1.12 default drop (this block, meta 0) with the explosion chance */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> list = new ArrayList<>();
        list.add(new ItemStack(this));
        return BlockUtil.applyExplosionChance(list, builder);
    }
}
