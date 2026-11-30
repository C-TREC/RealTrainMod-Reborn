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

import com.anatawa12.fixRtm.rtm.block.BlockOrnamentMain;
import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMSound;
import jp.ngt.rtm.block.tileentity.TileEntityScaffold;
import jp.ngt.rtm.block.tileentity.TileEntityScaffoldStairs;
import jp.ngt.rtm.item.ItemInstalledObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class BlockScaffoldStairs extends BlockContainerCustomWithMeta {
    private static final AABB FULL_BLOCK_AABB = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);

    public BlockScaffoldStairs(Block par1) {
        super(LegacyBlockProps.of(LegacyMaterial.IRON).hardness(2.0F).resistance(10.0F).sound(RTMSound.SOUND_METAL2));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityScaffoldStairs(pos, state);
    }

    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        int facing = (NGTMath.floor((NGTMath.normalizeAngle(placer.getYRot() + 180.0D) / 90.0D) + 0.5D) & 3);
        BlockEntity tile = world.getBlockEntity(pos);
        if (tile instanceof TileEntityScaffold) {
            ((TileEntityScaffold) tile).setDir((byte) facing);
        }
    }

    /** 1.12 addCollisionBoxToList: side walls + 4 steps */
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        BlockEntity tile = world.getBlockEntity(pos);
        if (!(tile instanceof TileEntityScaffold)) {
            return Shapes.block();
        }

        VoxelShape shape = Shapes.empty();
        byte dir = ((TileEntityScaffold) tile).getDir();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        byte flag0 = getConnectionType(world, x + 1, y, z, dir);
        byte flag1 = getConnectionType(world, x - 1, y, z, dir);
        byte flag2 = getConnectionType(world, x, y, z + 1, dir);
        byte flag3 = getConnectionType(world, x, y, z - 1, dir);

        if (dir == 0 || dir == 2) {
            if (flag1 != 3) {
                shape = Shapes.or(shape, Shapes.create(new AABB(0.0F, 0.0F, 0.0F, 0.0625F, 2.0F, 1.0F)));
            }
            if (flag0 != 3) {
                shape = Shapes.or(shape, Shapes.create(new AABB(0.9375F, 0.0F, 0.0F, 1.0F, 2.0F, 1.0F)));
            }
            for (int i = 0; i < 4; ++i) {
                float f0 = i * 0.25F;
                float f1 = (dir == 2) ? f0 : 0.75F - f0;
                shape = Shapes.or(shape, Shapes.create(new AABB(0.0F, 0.0F + f0, f1, 1.0F, 0.25F + f0, 0.25F + f1)));
            }
        } else {
            if (flag3 != 3) {
                shape = Shapes.or(shape, Shapes.create(new AABB(0.0F, 0.0F, 0.0F, 1.0F, 2.0F, 0.0625F)));
            }
            if (flag2 != 3) {
                shape = Shapes.or(shape, Shapes.create(new AABB(0.0F, 0.0F, 0.9375F, 1.0F, 2.0F, 1.0F)));
            }
            for (int i = 0; i < 4; ++i) {
                float f0 = i * 0.25F;
                float f1 = (dir == 1) ? f0 : 0.75F - f0;
                shape = Shapes.or(shape, Shapes.create(new AABB(f1, 0.0F + f0, 0.0F, 0.25F + f1, 0.25F + f0, 1.0F)));
            }
        }
        return shape;
    }

    public static byte getConnectionType(BlockGetter world, int x, int y, int z, byte dir) {
        BlockState state = BlockUtil.getBlockState(world, x, y, z);
        Block block = state.getBlock();
        Block blockD = BlockUtil.getBlock(world, x, y - 1, z);
        Block blockU = BlockUtil.getBlock(world, x, y + 1, z);
        if (block == RTMBlock.scaffold) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof TileEntityScaffold) {
                byte dir2 = ((TileEntityScaffold) tile).getDir();
                boolean b0 = (dir2 == 0 || dir2 == 2);
                return (byte) (b0 ? 1 : 2);
            }
            return 0;
        } else if (block == RTMBlock.scaffoldStairs) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof TileEntityScaffoldStairs) {
                if (((TileEntityScaffoldStairs) tile).getDir() == dir) {
                    return 3;
                }
            }
            return 0;
        } else if (blockD == RTMBlock.scaffoldStairs) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y - 1, z);
            if (tile instanceof TileEntityScaffoldStairs) {
                if (((TileEntityScaffoldStairs) tile).getDir() == dir) {
                    return 3;
                }
            }
            return 0;
        } else if (blockU == RTMBlock.scaffoldStairs) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y + 1, z);
            if (tile instanceof TileEntityScaffoldStairs) {
                if (((TileEntityScaffoldStairs) tile).getDir() == dir) {
                    return 3;
                }
            }
            return 0;
        } else if (state.isSolidRender(world, new BlockPos(x, y, z))) {
            return 4;
        } else {
            return 0;
        }
    }

    // 1.12 dropBlockAsItemWithChance: getItem(meta) (same as BlockContainerCustomWithMeta#getDrops)

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(this, 1, damage);
    }

    /** 1.12 onEntityWalk */
    @Override
    public void stepOn(Level world, BlockPos pos, BlockState state, Entity entity) {
        BlockEntity tile = world.getBlockEntity(pos);
        if (tile instanceof TileEntityScaffoldStairs) {
            Vec3 vec = ((TileEntityScaffoldStairs) tile).getMotionVec();
            BlockScaffold.addVecToEntity(entity, vec);
        }
    }

    // 1.12 isEntityInsideMaterial / modifyAcceleration: BlockScaffold#handleConveyors (both blocks)

    @Override
    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        return BlockOrnamentMain.onBlockActivated(holder);
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.STAIR);
    }
}
