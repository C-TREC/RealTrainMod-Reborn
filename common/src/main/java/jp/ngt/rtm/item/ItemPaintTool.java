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

package jp.ngt.rtm.item;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.block.tileentity.TileEntityPaint;
import tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler;
import jp.ngt.rtm.item.PaintProperty.EnumPaintType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class ItemPaintTool extends ItemCustom {
    public ItemPaintTool() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        Level world = holder.getWorld();
        Player player = holder.getPlayer();

        if (player.isShiftKeyDown()) {
            if (world.isClientSide) {
                LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdPaintTool, world, player.getId(), 0, 0);
            }
        } else {
            player.startUsingItem(holder.getHand());
        }
        return holder.success();
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        return holder.pass();
    }

    /**
     * ServerOnly
     */
    public void usePaintTool(ItemStack itemStack, Player player, Level world, int x, int y, int z, int dir, float fx, float fy, float fz) {
        if (world.isClientSide) {
            return;
        }

        PaintProperty prop = PaintProperty.getProperty(itemStack);
        int[] ia = BlockUtil.facing[dir];
        int bx = (int) (fx * 16.0F);
        int by = (int) (fy * 16.0F);
        int bz = (int) (fz * 16.0F);
        int maxX = (bx + prop.radius) * (1 - ia[0]);
        int maxY = (by + prop.radius) * (1 - ia[1]);
        int maxZ = (bz + prop.radius) * (1 - ia[2]);
        int minX = (bx - prop.radius) * (1 - ia[0]);
        int minY = (by - prop.radius) * (1 - ia[1]);
        int minZ = (bz - prop.radius) * (1 - ia[2]);

        int i = minX >= 0 ? (minX >> 4) : (-(Math.abs(minX - 1) >> 4) - 1);
        for (; i <= maxX >> 4; ++i) {
            int j = minY >= 0 ? (minY >> 4) : (-(Math.abs(minY - 1) >> 4) - 1);
            for (; j <= maxY >> 4; ++j) {
                int k = minZ >= 0 ? (minZ >> 4) : (-(Math.abs(minZ - 1) >> 4) - 1);
                for (; k <= maxZ >> 4; ++k) {
                    this.paint(world, x + i, y + j, z + k, dir, bx - (i << 4), by - (j << 4), bz - (k << 4), prop);
                }
            }
        }
    }

    /** 1.12 onUsingTick (both sides; painting happens on the server) */
    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int count) {
        if (living instanceof Player) {
            Player player = (Player) living;
            float f0 = player.getAbilities().instabuild ? 5.0F : 4.5F;//PlayerControllerMP.getBlockReachDistance()
            BlockHitResult mop = this.rayTrace(player, f0, 0.0F);//EntityRenderer.getMouseOver()
            if (mop != null) {
                int x = mop.getBlockPos().getX();
                int y = mop.getBlockPos().getY();
                int z = mop.getBlockPos().getZ();
                float fx = (float) mop.getLocation().x - (float) x;
                float fy = (float) mop.getLocation().y - (float) y;
                float fz = (float) mop.getLocation().z - (float) z;
                this.usePaintTool(stack, player, player.level(), x, y, z, mop.getDirection().get3DDataValue(), fx, fy, fz);
            }
        }
    }

    /**
     * EntityPlayer.rayTrace()はClientOnlyなので同様の内容を実装
     * (1.12 World#rayTraceBlocks(start, end, false, false, true): selection boxes, no fluids; a miss returns the last
     * position, which the opaque check in paint() rejects)
     */
    private BlockHitResult rayTrace(Player player, double distance, float partialTicks) {
        Vec3 vec3d = player.getEyePosition(partialTicks);
        Vec3 vec3d1 = player.getViewVector(partialTicks);
        Vec3 vec3d2 = vec3d.add(vec3d1.x * distance, vec3d1.y * distance, vec3d1.z * distance);
        return player.level().clip(new ClipContext(vec3d, vec3d2, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    @Override
    public void releaseUsing(ItemStack stack, Level worldIn, LivingEntity entityLiving, int timeLeft) {
        ;
    }

    private void paint(Level world, int x, int y, int z, int dir, int paintX, int paintY, int paintZ, PaintProperty prop) {
        BlockPos pos0 = new BlockPos(x, y, z);
        BlockState state = world.getBlockState(pos0);
        // 1.12 IBlockState#isOpaqueCube (full opaque cube; glass false) = 1.20 isSolidRender
        if (!state.isSolidRender(world, pos0)) {
            return;
        }//isFullCube(),isOpaqueCube()はガラスでfalse

        int[] ia = BlockUtil.facing[dir];
        x += ia[0];
        y += ia[1];
        z += ia[2];
        BlockPos pos = new BlockPos(x, y, z);
        Block block = BlockUtil.getBlock(world, pos);
        if (block == Blocks.AIR) {
            BlockUtil.setBlock(world, pos, RTMBlock.paint, 0, 3);
        } else if (block != RTMBlock.paint) {
            return;
        }

        int p1 = -1;
        int p2 = -1;
        switch (dir) {
            case 0:
            case 1:
                p1 = paintX;
                p2 = paintZ;
                break;
            case 2:
            case 3:
                p1 = paintX;
                p2 = paintY;
                break;
            case 4:
            case 5:
                p1 = paintY;
                p2 = paintZ;
                break;
        }

        BlockEntity tile = world.getBlockEntity(pos);
        if (tile instanceof TileEntityPaint) {
            TileEntityPaint paint = (TileEntityPaint) tile;
            for (int i = 0; i < 16; ++i)//前の位置記憶して間を補完
            {
                for (int j = 0; j < 16; ++j) {
                    EnumPaintType type = EnumPaintType.values()[prop.type];
                    boolean flag = false;
                    int alpha = prop.alpha;
                    int r = prop.radius - 1;
                    if (type == EnumPaintType.pen_circle || type == EnumPaintType.brush || type == EnumPaintType.eraser_circle) {
                        int disQ = (i - p1) * (i - p1) + (j - p2) * (j - p2);
                        int rad2 = r * r;
                        flag = disQ <= rad2;

                        if (type == EnumPaintType.brush && rad2 > 0) {
                            alpha -= (alpha * disQ / rad2);
                        }
                    } else if (type == EnumPaintType.pen_square || type == EnumPaintType.eraser_square) {
                        flag = Math.abs(i - p1) <= r && Math.abs(j - p2) <= r;
                    }

                    if (flag) {
                        if (type == EnumPaintType.eraser_circle || type == EnumPaintType.eraser_square) {
                            paint.clearColor(i, j, dir);
                        } else {
                            paint.setColor(prop.color, alpha, i, j, dir);
                        }
                    }
                }
            }
            paint.setChanged();
            BlockUtil.markBlockForUpdate(world, paint.getBlockPos());
        }
    }

    @Override
    public int getUseDuration(ItemStack itemStack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public int getEnchantmentValue() {
        return 1;
    }
}
