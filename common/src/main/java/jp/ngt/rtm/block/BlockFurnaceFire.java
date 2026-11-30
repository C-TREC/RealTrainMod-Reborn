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
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMFluid;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 1.12 BlockFurnaceFire (furnace_fire / exhaust_gas): RTMMaterial.melted, light 15 / 0, translucent (fluid layer).
 */
public class BlockFurnaceFire extends BlockLiquidBase {

    public BlockFurnaceFire(LegacyLiquidFluid fluid, boolean light) {
        super(fluid, RTMMaterial.melted, light ? 1.0F : 0.0F);
    }

    @Override
    public void updateTick(Level world, BlockPos pos, BlockState state, RandomSource random) {
        super.updateTick(world, pos, state, random);

        if (!world.isClientSide) {
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();
            int meta = BlockUtil.getMetadata(world, pos);

            if (this == RTMFluid.furnaceFire) {
                if (meta == 0) {
                    BlockPos below = new BlockPos(x, y - 1, z);
                    BlockState state2 = world.getBlockState(below);
                    Block block = state2.getBlock();
                    // 1.12 IBlockState#isNormalCube (opaque full cube, not a power source)
                    if (block != RTMBlock.fireBrick && block != RTMBlock.hotStoveBrick && state2.isRedstoneConductor(world, below)) {
                        setFireBlock(world, pos, 0);
                    }
                }
            } else if (this == RTMFluid.exhaustGas) {
                if (BlockUtil.getBlock(world, x, y + 1, z) == RTMFluid.furnaceFire) {
                    int m1 = BlockUtil.getMetadata(world, x, y + 1, z);
                    BlockUtil.setBlock(world, x, y, z, RTMFluid.furnaceFire, m1, 2);
                    BlockUtil.setBlock(world, x, y + 1, z, RTMFluid.exhaustGas, meta, 2);
                    world.scheduleTick(new BlockPos(x, y + 1, z), this, this.tickRate(world));
                } else if (BlockUtil.isAir(world, x, y + 1, z)) {
                    if (random.nextInt(10) == 0) {
                        if (meta > 0) {
                            BlockUtil.setBlock(world, x, y, z, RTMFluid.exhaustGas, meta - 1, 2);
                        } else {
                            BlockUtil.setBlock(world, x, y, z, Blocks.AIR, 0, 2);
                        }
                    }
                }
            }
        }
    }

    /** 1.12 BlockUtil.setBlock(world, pos, Blocks.FIRE, meta (AGE), 2) */
    private static void setFireBlock(Level world, BlockPos pos, int age) {
        BlockState fire = Blocks.FIRE.defaultBlockState().setValue(FireBlock.AGE, age);
        world.setBlock(pos, Block.updateFromNeighbourShapes(fire, world, pos), 2);
    }

    @Override
    public void onEntityCollidedWithBlock(Level world, BlockPos pos, BlockState state, Entity entity) {
        boolean flag1 = true;//焼却
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        if (entity instanceof ItemEntity) {
            ItemStack itemstack0 = ((ItemEntity) entity).getItem();
            int sizeCoke = 0;
            int sizeIron = 0;
            boolean isIron = false;

            // 1.12 Entity#setInWeb = the cobweb motion factors (0.25, 0.05, 0.25)
            if (RTMItem.isCoke(itemstack0)) {
                sizeCoke = itemstack0.getCount() / 2;
                entity.makeStuckInBlock(state, new Vec3(0.25D, 0.05D, 0.25D));
                flag1 = false;
            } else if (itemstack0.getItem() == Items.CHARCOAL) {// 1.12 Items.COAL with damage 1
                sizeCoke = itemstack0.getCount() / 8;
                entity.makeStuckInBlock(state, new Vec3(0.25D, 0.05D, 0.25D));
                flag1 = false;
            } else if (jp.ngt.rtm.RTMItem.isSmeltableIron(itemstack0)) {
                sizeIron = itemstack0.getCount();
                isIron = true;
                entity.makeStuckInBlock(state, new Vec3(0.25D, 0.05D, 0.25D));
                flag1 = false;
            }

            if (sizeCoke > 0 || sizeIron > 0) {
                if (!world.isClientSide) {
                    List<ItemEntity> list = world.getEntitiesOfClass(ItemEntity.class, new AABB((double) x, (double) y, (double) z, (double) x + 1.0D, (double) y + 1.0D, (double) z + 1.0D));
                    if (list != null && !list.isEmpty()) {
                        int i2 = 0;
                        for (int i = 0; i < list.size(); ++i) {
                            ItemEntity entityItem = list.get(i);
                            ItemStack itemstack1 = entityItem.getItem();
                            if (RTMItem.isCoke(itemstack1)) {
                                i2 = itemstack1.getCount() / 2;
                            } else if (itemstack1.getItem() == Items.CHARCOAL) {
                                i2 = itemstack1.getCount() / 8;
                            } else {
                                i2 = 0;
                            }

                            if (i2 > 0) {
                                if (sizeCoke + i2 > sizeIron) {
                                    itemstack1.setCount(sizeCoke + i2 - sizeIron);
                                    entityItem.setItem(itemstack1);
                                    sizeCoke = sizeIron;
                                } else {
                                    sizeCoke += i2;
                                    entityItem.discard();
                                }
                            }
                        }
                    }

                    if (isIron) {
                        if (sizeCoke == 0) {
                            return;
                        } else if (sizeCoke < sizeIron) {
                            itemstack0.shrink(sizeCoke);
                            ((ItemEntity) entity).setItem(itemstack0);
                            sizeIron = sizeCoke;
                        } else {
                            entity.discard();
                        }
                    } else {
                        if (sizeIron == 0) {
                            return;
                        } else if (sizeCoke > sizeIron) {
                            itemstack0.shrink(sizeIron);
                            ((ItemEntity) entity).setItem(itemstack0);
                            sizeCoke = sizeIron;
                        } else {
                            entity.discard();
                        }
                    }

                    this.onCollidedIronOre(world, x, y, z, sizeIron);
                }
            }

            if (flag1) {
                entity.setDeltaMovement((double) ((world.random.nextFloat() - world.random.nextFloat()) * 0.2F),
                        0.20000000298023224D, (double) ((world.random.nextFloat() - world.random.nextFloat()) * 0.2F));
                entity.playSound(SoundEvents.LAVA_EXTINGUISH, 0.4F, 2.0F + world.random.nextFloat() * 0.4F);
            }
        }

        if (flag1) {
            entity.hurt(world.damageSources().lava(), 1.0F);
            entity.setSecondsOnFire(5);
        }
    }

    /**
     * 材料が投入された時
     */
    protected void onCollidedIronOre(Level world, int x, int y, int z, int amount) {
        if (BlockUtil.getBlock(world, x, y - 1, z) instanceof BlockFurnaceFire) {
            if (BlockUtil.getBlock(world, x, y, z) == RTMFluid.furnaceFire && world.random.nextInt(10) == 0) {
                int meta = BlockUtil.getMetadata(world, x, y, z);
                amount += world.random.nextInt(meta + 1);
                if (world.random.nextInt(5) == 0) {
                    BlockUtil.setBlock(world, x, y, z, RTMFluid.exhaustGas, 15, 2);
                }
            }
            this.onCollidedIronOre(world, x, y - 1, z, amount);//下のガスブロックへ送る
        } else {
            while (amount > 0) {
                if (!(BlockUtil.getBlock(world, x, y, z) instanceof BlockFurnaceFire)) {
                    break;
                }
                BlockUtil.setAir(world, x, y, z);
                amount = BlockLiquidBase.addLiquid(world, x, y, z, RTMFluid.liquefiedPigIron, amount, true);
                ++y;
            }
        }
    }

    /**
     * port: 1.12 had this with the pre-1.8 signature (World, int, int, int, Random): it overrode nothing and was never
     * called, so 1.12 showed no smoke particles / lava sounds above furnace fire. Kept uncalled (body omitted).
     */
    public void randomDisplayTick(Level world, int x, int y, int z, RandomSource random) {
    }

    @Override
    protected void meltBlock(Level world, int x, int y, int z) {
        if (this == RTMFluid.furnaceFire) {
            super.meltBlock(world, x, y, z);
        }
    }
}
