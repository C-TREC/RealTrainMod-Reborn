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

import jp.ngt.ngtlib.block.BlockLiquidBase;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyLiquidFluid;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMFluid;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12 BlockMeltedMetal (pig_iron_l / steel_l / slag): Material.LAVA (fluid tag minecraft:lava), light 15.
 */
public class BlockMeltedMetal extends BlockLiquidBase {
    public BlockMeltedMetal(LegacyLiquidFluid fluid) {
        super(fluid, LegacyMaterial.LAVA, 1.0F);
    }

    @Override
    public int tickRate(Level world) {
        return 10;
    }

    @Override
    public void updateTick(Level world, BlockPos pos, BlockState state, RandomSource random) {
        super.updateTick(world, pos, state, random);

        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        if (this == RTMFluid.liquefiedSteel) {
            if (BlockUtil.getMetadata(world, x, y, z) == 0 && random.nextInt(5) == 0) {
                if (!world.isClientSide) {
                    boolean flag0 = false;//air
                    boolean flag1 = true;//meltedMetal
                    for (int i = 0; i < BlockUtil.facing.length; ++i) {
                        int x0 = x + BlockUtil.facing[i][0];
                        int y0 = y + BlockUtil.facing[i][1];
                        int z0 = z + BlockUtil.facing[i][2];
                        Block block1 = BlockUtil.getBlock(world, x0, y0, z0);
                        if (block1 == Blocks.AIR) {
                            flag0 = true;
                        }

                        if (block1 instanceof BlockLiquidBase && BlockUtil.getMetadata(world, x0, y0, z0) > 0) {
                            flag1 = false;
                        }
                    }

                    if (flag0 && flag1 && random.nextInt(5) == 0) {
                        BlockUtil.setBlock(world, x, y, z, RTMBlock.steelSlab, 15, 2);
                    }
                }
            }
        }
    }

    @Override
    protected int canFlowLiquid(Level world, int x, int y, int z) {
        Block block = BlockUtil.getBlock(world, x, y, z);
        if (block == RTMFluid.furnaceFire || block == RTMFluid.exhaustGas) {
            return 15;
        }
        return super.canFlowLiquid(world, x, y, z);
    }

    @Override
    public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        if (!world.isClientSide) {
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();

            for (int i = 0; i < BlockUtil.facing.length; ++i) {
                int x0 = x + BlockUtil.facing[i][0];
                int y0 = y + BlockUtil.facing[i][1];
                int z0 = z + BlockUtil.facing[i][2];
                BlockState state2 = BlockUtil.getBlockState(world, x0, y0, z0);
                // 1.12 Material.WATER: the water block (still / flowing)
                if (state2.getBlock() instanceof LiquidBlock && state2.getFluidState().is(FluidTags.WATER)) {
                    BlockUtil.setAir(world, x0, y0, z0);
                    BlockUtil.setAir(world, x, y, z);
                    // 1.12 createExplosion(null, ..., 8.0F, true): terrain damage, no fire
                    world.explode(null, (double) x + 0.5D, (double) y + 0.5D, (double) z + 0.5D, 8.0F, Level.ExplosionInteraction.BLOCK);
                }
            }
        }

        super.neighborChanged(state, world, pos, block, fromPos, isMoving);
    }

    @Override
    public void onEntityCollidedWithBlock(Level world, BlockPos pos, BlockState state, Entity entity) {
        entity.setDeltaMovement((double) ((world.random.nextFloat() - world.random.nextFloat()) * 0.2F),
                0.20000000298023224D, (double) ((world.random.nextFloat() - world.random.nextFloat()) * 0.2F));
        entity.playSound(SoundEvents.LAVA_POP, 0.4F, 2.0F + world.random.nextFloat() * 0.4F);
        entity.hurt(world.damageSources().lava(), 1.0F);
        entity.setSecondsOnFire(5);
    }
}
