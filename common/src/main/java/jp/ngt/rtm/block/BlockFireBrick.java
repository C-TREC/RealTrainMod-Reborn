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
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12: fireproof material, opaque cube, MODEL render, layer CUTOUT_MIPPED (hot stove) / SOLID, harvest tool
 * pickaxe level 0 (mineable/pickaxe tag). Meta: hot stove brick temperature 0..15 (BlockCustomWithMeta.META).
 */
public class BlockFireBrick extends BlockCustomWithMeta {
    private boolean changeColor;

    public BlockFireBrick(boolean randomTick) {
        super(LegacyBlockProps.of(RTMMaterial.fireproof).opaqueCube().tickRandomly(randomTick).hardness(2.0F).resistance(10.0F));
        this.changeColor = randomTick;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** RTMClient: CUTOUT_MIPPED if true, else SOLID */
    public boolean isChangeColor() {
        return this.changeColor;
    }

    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(world, pos, state, placer, stack);
        if (!world.isClientSide && placer instanceof Player) {
            if (this == RTMBlock.fireBrick) {
            } else if (this == RTMBlock.hotStoveBrick) {
            }
        }
    }

    /** 1.12 updateTick (random ticks call it in 1.20 too) */
    @Override
    public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource rand) {
        if (!world.isClientSide) {
            if (this == RTMBlock.hotStoveBrick) {
                int x = pos.getX();
                int y = pos.getY();
                int z = pos.getZ();
                int meta = BlockUtil.getMetadata(world, x, y, z);
                int n = 16 - meta;

                for (int i = 0; i < 6; ++i) {
                    int x0 = x + BlockUtil.field_01[i][0];
                    int y0 = y + BlockUtil.field_01[i][1];
                    int z0 = z + BlockUtil.field_01[i][2];
                    Block block = BlockUtil.getBlock(world, x0, y0, z0);
                    if (block == Blocks.AIR) {
                        if (meta > 0 && world.random.nextInt(n) == 0) {
                            BlockUtil.setBlock(world, x0, y0, z0, jp.ngt.rtm.RTMFluid.furnaceFire, 15, 2);
                            BlockUtil.setBlock(world, x, y, z, this, 0, 2);
                            break;
                        }
                    } else if (block == jp.ngt.rtm.RTMFluid.exhaustGas) {
                        int m0 = BlockUtil.getMetadata(world, x0, y0, z0);
                        if (meta < 15 && m0 > 0) {
                            BlockUtil.setBlock(world, x, y, z, this, meta + 1, 2);
                            BlockUtil.setBlock(world, x0, y0, z0, jp.ngt.rtm.RTMFluid.exhaustGas, m0 - 1, 2);
                            break;
                        }
                    } else if (block == Blocks.LAVA) {
                        if (meta < 15) {
                            BlockUtil.setBlock(world, x, y, z, this, meta + 1, 2);
                            break;
                        }
                    }
                }
            }
        }
    }

    @Override
    public void randomTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource rand) {
        this.tick(state, world, pos, rand);
    }
}
