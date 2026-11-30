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
import jp.ngt.rtm.block.decoration.DecorationModel;
import jp.ngt.rtm.block.tileentity.TileEntityDecoration;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** NBT: stack tag "ModelName" (decoration model name). */
public class ItemDecoration extends ItemCustom {
    public ItemDecoration() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        if (holder.getWorld().isClientSide) {
            tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.getPlayer(), jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdDecoration, holder.getWorld(), holder.getPlayer().getId(), 0, 0);
        }
        return holder.success();
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        if (!holder.getWorld().isClientSide) {
            BlockPos pos = holder.getBlockPos().relative(holder.getFacing());
            BlockUtil.setBlock(holder.getWorld(), pos, RTMBlock.decoration, 0, 3);
            TileEntityDecoration tile = (TileEntityDecoration) holder.getWorld().getBlockEntity(pos);
            tile.setModelName(getModelName(holder.getItemStack()));
            // port: user decision 2026-11-13: placing consumes the item outside creative (1.12 never consumed it);
            // BlockDecoration drops it again with its model
            if (!holder.getPlayer().getAbilities().instabuild) {
                holder.getItemStack().shrink(1);
            }
        }
        return holder.success();
    }

    @Override
    protected void addInformation(ItemArgHolder holder, List<String> list, TooltipFlag flag) {
        super.addInformation(holder, list, flag);
        list.add(ChatFormatting.GRAY + "Model:" + getModelName(holder.getItemStack()));
    }

    public static void setModel(ItemStack stack, String modelName) {
        stack.getOrCreateTag().putString("ModelName", modelName);
    }

    public static String getModelName(ItemStack stack) {
        if (stack.hasTag()) {
            return stack.getTag().getString("ModelName");
        }
        return DecorationModel.DEFAULT_MODEL.name;
    }
}
