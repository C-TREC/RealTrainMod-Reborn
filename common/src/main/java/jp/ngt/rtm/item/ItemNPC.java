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

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 1.12 ItemNPC: meta 0 spawns a motorman, meta 1 an NPC with the selected model (subtypes = item damage,
 *  model selection: getModelType / getNewState, NBT "State" as in 1.12).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class ItemNPC extends ItemWithModel {
    public ItemNPC() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    protected net.minecraft.world.InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemStack = holder.getItemStack();
        net.minecraft.world.level.Level world = holder.getWorld();
        net.minecraft.world.entity.player.Player player = holder.getPlayer();
        net.minecraft.core.BlockPos pos = holder.getBlockPos();

        if (!world.isClientSide) {
            float rotationInterval = 15.0F;
            int yaw = jp.ngt.ngtlib.math.NGTMath.floor(jp.ngt.ngtlib.math.NGTMath.normalizeAngle(-player.getYRot() + 180.0D + (rotationInterval / 2.0D)) / (double) rotationInterval);
            float yawF = (float) yaw * rotationInterval;

            jp.ngt.rtm.entity.npc.EntityNPC entity = ItemUtil.getMetadata(itemStack) == 0 ? new jp.ngt.rtm.entity.npc.EntityMotorman(world, player) : new jp.ngt.rtm.entity.npc.EntityNPC(world, player);
            entity.moveTo((double) pos.getX() + 0.5D, (double) pos.getY() + 1.0D, (double) pos.getZ() + 0.5D, yawF, 0.0F);
            entity.yHeadRot = yawF;
            world.addFreshEntity(entity);
            if (ItemUtil.getMetadata(itemStack) == 1) {
                entity.getResourceState().readFromNBT(this.getModelState(itemStack).writeToNBT());
                entity.updateResourceState();
            }
            // 1.12: the item is not used up (kept)
        }
        return holder.success();
    }

    @Override
    public String getUnlocalizedName(ItemStack itemStack) {
        return super.getUnlocalizedName() + "." + ItemUtil.getMetadata(itemStack);
    }

    @Override
    public void getSubItems(CreativeModeTab tab, NonNullList<ItemStack> list) {
        if (!this.isInCreativeTab(tab)) {
            return;
        }
        for (int j = 0; j < 2; ++j) {
            list.add(ItemUtil.create(this, 1, j));
        }
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    @Override
    public tw.com.c_trec.rtmr.compat.gui.GuiScreen newGuiScreen(ItemArgHolder holder) {
        return newGuiSelectModel(holder);
    }

    @Override
    protected ResourceType getModelType(ItemStack itemStack) {
        return ItemUtil.getMetadata(itemStack) == 1 ? RTMResource.NPC : null;
    }

    @Override
    protected ResourceState getNewState(ItemStack itemStack, ResourceType type) {
        return new ResourceState(type, null);
    }
}
