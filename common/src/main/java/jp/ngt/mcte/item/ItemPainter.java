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

import jp.apple.appleextended.log.AppleLogger;
import jp.ngt.mcte.editor.EntityEditor;
import jp.ngt.ngtlib.block.BlockSet;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class ItemPainter extends ItemCustom {
    public ItemPainter() {
        // 1.12 setMaxStackSize(1)
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        holder.getPlayer().startUsingItem(holder.getHand());
        //holder.getPlayer().setItemInUse(holder.getItemStack(), this.getMaxItemUseDuration(holder.getItemStack()));//1.8
        return holder.success();
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        BlockPos pos = holder.getBlockPos();

        if (!world.isClientSide) {
            if (player.isShiftKeyDown())//ブロックの詳細をチャットに表示
            {
                BlockState state = world.getBlockState(pos);
                Block block = state.getBlock();
                // port: 1.12 name / metadata of the state (pre-flattening for vanilla blocks)
                BlockSet set = BlockSet.ofState(0, -1, 0, state, null);
                int meta = set.metadata;
                ItemStack stack = new ItemStack(block, 1);
                NGTLog.sendChatMessage(player, stack.getHoverName().getString() + "(" + set.writeToNBT().getString("Block") + ", " + meta + ")");
                if (state.hasBlockEntity()) {
                    BlockEntity tile = world.getBlockEntity(pos);
                    if (tile != null) {
                        NGTLog.sendChatMessage(player, tile.getClass().toString());
                    } else {
                        NGTLog.sendChatMessage(player, "No TileEntity");
                    }
                }
            } else {
                this.onUsingTick(itemStack, player, 0);
            }
        }
        return holder.success();
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        this.onUsingTick(stack, living, remainingUseDuration);
    }

    /** 1.12 onUsingTick */
    public void onUsingTick(ItemStack stack, LivingEntity living, int count) {
        if (!living.level().isClientSide && living instanceof Player) {
            Player player = (Player) living;
            PainterSetting setting = PainterSetting.getPainterSettingFromItem(stack);
            BlockHitResult target = ItemEditor.getTarget((Player) living, setting.drawMode == 0, false);
            if (target != null && setting != null) {
                BlockPos pos = target.getBlockPos();
                this.placeBlocks(player, setting, living.level(), pos.getX(), pos.getY(), pos.getZ());
            }
        }
    }

    private void placeBlocks(Player player, PainterSetting setting, Level world, int x, int y, int z) {
        int size = setting.size - 1;
        for (int i = -size; i <= size; ++i) {
            for (int j = -size; j <= size; ++j) {
                for (int k = -size; k <= size; ++k) {
                    int x0 = x + i;
                    int y0 = y + j;
                    int z0 = z + k;
                    if ((i * i + j * j + k * k) <= size * size) {
                        BlockState targetState = BlockUtil.getBlockState(world, x0, y0, z0);
                        Block targetBlock = targetState.getBlock();
                        // port: the 1.12 metadata of the world block (LegacyBlocks for vanilla blocks)
                        int targetMetadata = EntityEditor.getLegacyMetadata(targetState);

                        boolean flag1 = setting.fill && targetBlock == Blocks.AIR;
                        boolean flag2 = setting.rewrite && targetBlock != Blocks.BEDROCK && (setting.rewriteBlock.block == Blocks.AIR || (setting.rewriteBlock.block == targetBlock && setting.rewriteBlock.metadata == targetMetadata));
                        if (flag1 || flag2) {
						/*
						ここからAppleLibLoggerだよ
						 */
                            if (!world.isClientSide) {
                                AppleLogger.logBlockChange(
                                        player,
                                        new BlockPos(x0, y0, z0),
                                        setting.fillBlock.toBlockState(),
                                        "MCTE_PAINT"
                                );
                            }
						/*
						終わり
						 */
                            // port: 1.12 BlockUtil.setBlock(..., block, meta, 2) with the exact state; + UPDATE_KNOWN_SHAPE
                            //  (1.12 flag 2 changed no neighbour)
                            world.setBlock(new BlockPos(x0, y0, z0), setting.fillBlock.toBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        }
                    }
                }
            }
        }
    }

    @Override
    public int getUseDuration(ItemStack itemStack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack par1) {
        return UseAnim.NONE;
    }
}
