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

package jp.ngt.mcte.item;

import jp.ngt.mcte.editor.Editor;
import jp.ngt.mcte.editor.EditorManager;
import jp.ngt.mcte.editor.EntityEditor;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.ngtlib.math.NGTMath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class ItemEditor extends ItemCustom {
    public ItemEditor() {
        // 1.12 setMaxStackSize(1)
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        Level world = holder.getWorld();
        Player player = holder.getPlayer();

        if (world.isClientSide) {
            return holder.success();
        } else {
            if (EditorManager.INSTANCE.canPlayerUseEditor(player)) {
                Editor editor = EditorManager.INSTANCE.getEditor(player);
                if (editor != null) {
                    BlockHitResult target = editor.getEntity().getTarget(false);
                    if (target != null) {
                        BlockPos pos = target.getBlockPos();
                        EntityDataAccessor<BlockPos> dp = editor.getEntity().isSelectEnd() ? EntityEditor.START_POS : EntityEditor.END_POS;
                        editor.getEntity().setPos(dp, pos.getX(), pos.getY(), pos.getZ());
                    }
                    return holder.success();
                }
            }
            return holder.success();
        }
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        BlockPos pos = holder.getBlockPos();

        if (!world.isClientSide) {
            if (EditorManager.INSTANCE.canPlayerUseEditor(player)) {
                Editor editor = EditorManager.INSTANCE.getEditor(player);
                if (editor != null) {
                    EntityDataAccessor<BlockPos> dp = editor.getEntity().isSelectEnd() ? EntityEditor.START_POS : EntityEditor.END_POS;
                    editor.getEntity().setPos(dp, pos.getX(), pos.getY(), pos.getZ());
                    return holder.success();
                }

                EntityEditor entityEditor = Editor.getNewEditor(world, player, pos.getX(), pos.getY(), pos.getZ());
                entityEditor.moveTo(player.getX(), player.getY(), player.getZ(), 0.0F, 0.0F);
                world.addFreshEntity(entityEditor);
            } else {
                NGTLog.sendChatMessage(player, "You don't have permission to use Editor.");
            }
        }
        return holder.success();
    }

    public static BlockHitResult getTarget(Player player, boolean par2, boolean selectSide) {
        if (par2) {
            BlockHitResult target = BlockUtil.getMOPFromPlayer(player, 128.0D, true);
            if (target != null && target.getType() == BlockHitResult.Type.BLOCK) {
                BlockPos pos = target.getBlockPos();
                if (selectSide) {
                    switch (target.getDirection()) {
                        case DOWN:
                            pos = pos.below();
                            break;
                        case UP:
                            pos = pos.above();
                            break;
                        case NORTH:
                            pos = pos.north();
                            break;
                        case SOUTH:
                            pos = pos.south();
                            break;
                        case EAST:
                            pos = pos.east();
                            break;
                        case WEST:
                            pos = pos.west();
                            break;
                    }
                }
                return new BlockHitResult(target.getLocation(), target.getDirection(), pos, false);
            }
        } else {
            float f = 1.0F;
            float pitch = player.xRotO + (player.getXRot() - player.xRotO) * f;
            float yaw = player.yRotO + (player.getYRot() - player.yRotO) * f;
            double dx = player.xo + (player.getX() - player.xo) * (double) f;
            // 1.12: + 1.62 - getYOffset() (0 for players)
            double dy = player.yo + (player.getY() - player.yo) * (double) f + 1.62D;
            double dz = player.zo + (player.getZ() - player.zo) * (double) f;
            Vec3 vec3 = new Vec3(dx, dy, dz);
            float f3 = NGTMath.cos(-yaw - 180.0F);//0.017453292=PI/180
            float f4 = NGTMath.sin(-yaw - 180.0F);
            float f5 = -NGTMath.cos(-pitch);
            float f6 = NGTMath.sin(-pitch);
            float x2 = f4 * f5;
            float z2 = f3 * f5;
            double distance = 8.0D;
            Vec3 vec31 = vec3.add((double) x2 * distance, (double) f6 * distance, (double) z2 * distance);

            int x = NGTMath.floor(vec31.x);
            int y = NGTMath.floor(vec31.y);
            int z = NGTMath.floor(vec31.z);
            // 1.20 world bottom instead of 1.12 y<=0 (user decision 2026-11-11):
            // 1.12 "y >= 0" / clamp to 255 -> the 1.20 world bottom / top
            if (y >= player.level().getMinBuildHeight()) {
                if (y > player.level().getMaxBuildHeight() - 1) {
                    y = player.level().getMaxBuildHeight() - 1;
                }
                return new BlockHitResult(vec31, Direction.UP, new BlockPos(x, y, z), false);
            }
        }
        return null;
    }
}
