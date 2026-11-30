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

import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.parts.EntityArtillery;
import jp.ngt.rtm.entity.train.parts.EntityCargo;
import jp.ngt.rtm.entity.train.parts.EntityCargoWithModel;
import jp.ngt.rtm.entity.train.parts.EntityContainer;
import jp.ngt.rtm.entity.train.parts.EntityTie;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Cargo item: damage 0 container, 1 artillery, 2 tie. Model selection: NGT "State" in the stack tag as in 1.12.
 * 1.12 bug kept: placing a cargo shrinks the copy of the held stack that the entity keeps, so the held item is not
 * used up and the placed cargo drops nothing when broken (its stack is empty).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class ItemCargo extends ItemWithModel {
    public ItemCargo() {
        super(new Item.Properties());
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        if (ItemUtil.getMetadata(holder.getItemStack()) != 2) {
            return super.onItemRightClick(holder);
        }
        return holder.success();
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        BlockPos pos = holder.getBlockPos();

        if (!world.isClientSide) {
            BlockPos newPos = ItemUtil.getPlacePos(pos, holder.getFacing());
            int x = newPos.getX();
            int y = newPos.getY();
            int z = newPos.getZ();
            ItemStack itemstack = itemStack.copy();
            int damage = ItemUtil.getMetadata(itemstack);
            EntityCargo cargo = this.createCargoEntity(world, itemstack, x, y, z, damage);
            float rotationInterval = 15.0F;
            int yaw = NGTMath.floor(NGTMath.normalizeAngle(-player.getYRot() + 180.0D + (rotationInterval / 2.0D)) / (double) rotationInterval);
            float yawF = (float) yaw * rotationInterval;
            cargo.moveTo((double) x + 0.5D, (double) y, (double) z + 0.5D, yawF, 0.0F); // 1.12 setPositionAndRotation
            cargo.readCargoFromItem();

            world.addFreshEntity(cargo);

            if (cargo instanceof EntityCargoWithModel) {
                EntityCargoWithModel cwm = (EntityCargoWithModel) cargo;
                cwm.getResourceState().readFromNBT(this.getModelState(itemstack).writeToNBT());
                cwm.updateResourceState();
            }

            itemstack.shrink(1);
        }
        return holder.success();
    }

    public EntityCargo createCargoEntity(Level world, ItemStack itemstack, int x, int y, int z, int damage) {
        switch (damage) {
            case 0:
                return new EntityContainer(world, itemstack, x, y, z);
            case 1:
                return new EntityArtillery(world, itemstack, x, y, z);
            case 2:
                return new EntityTie(world, itemstack, x, y, z);
            default:
                return new EntityContainer(world, itemstack, x, y, z);
        }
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
        for (int j = 0; j < 3; ++j) {
            list.add(ItemUtil.create(this, 1, j));
        }
    }

    @Override
    protected ResourceType getModelType(ItemStack itemStack) {
        switch (ItemUtil.getMetadata(itemStack)) {
            case 0:
                return RTMResource.CONTAINER;
            case 1:
                return RTMResource.FIREARM;
            case 2:
                return null;
            default:
                return RTMResource.CONTAINER;
        }
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    @Override
    public tw.com.c_trec.rtmr.compat.gui.GuiScreen newGuiScreen(ItemArgHolder holder) {
        return newGuiSelectModel(holder);
    }

    @Override
    protected ResourceState getNewState(ItemStack itemStack, ResourceType type) {
        return new ResourceState(type, (Object) null);
    }
}
