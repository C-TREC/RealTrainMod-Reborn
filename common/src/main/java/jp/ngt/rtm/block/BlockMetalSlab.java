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

import jp.ngt.ngtlib.block.BlockCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import jp.ngt.rtm.RTMMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1.12: fireproof, MODEL render, 1/16 slab AABB, meta = heat 0..15 (cools down by random ticks).
 * Harvest tool "" level -1: no tool can harvest it (not in any mineable tag).
 */
public class BlockMetalSlab extends BlockCustomWithMeta {
    public BlockMetalSlab() {
        // 1.12 RTMBlock.init chained .setHardness(2.0F).setResistance(10.0F)
        super(LegacyBlockProps.of(RTMMaterial.fireproof).fullCube().lightOpacity(0).tickRandomly(true).hardness(2.0F).resistance(10.0F));
        this.setAABB(new AABB(0.0F, 0.0F, 0.0F, 1.0F, 0.0625F, 1.0F));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** 1.12 onEntityCollidedWithBlock */
    @Override
    public void entityInside(BlockState state, Level world, BlockPos pos, Entity entity) {
        if (BlockUtil.getMetadata(world, pos) > 0) {
            entity.hurt(world.damageSources().lava(), 1.0F);
            entity.setSecondsOnFire(1);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource rand) {
        if (!world.isClientSide) {
            int meta = BlockUtil.getMetadata(world, pos);
            if (meta > 0) {
                BlockUtil.setBlock(world, pos, this, --meta, 2);
            }
        }
    }

    @Override
    public void randomTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource rand) {
        this.tick(state, world, pos, rand);
    }
}
