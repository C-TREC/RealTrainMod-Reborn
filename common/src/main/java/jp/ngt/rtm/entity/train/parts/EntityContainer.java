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

package jp.ngt.rtm.entity.train.parts;

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.item.ItemCargo;
import jp.ngt.rtm.item.ItemCrowbar;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.ContainerConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetContainer;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 1.12 IInventory -> 1.20 {@link Container}. 1.12 openInventory / closeInventory = startOpen / stopOpen (the slots
 * are read from / written to the cargo item NBT on the server).
 * 1.12 bugs kept: the crowbar branch attacks with the anvil damage source (no player), which does nothing; the held
 * container item is used up also in creative mode.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class EntityContainer extends EntityCargoWithModel<ModelSetContainer> implements Container {
    private ItemStack[] containerSlots = ItemUtil.getEmptyArray(6 * 7);

    public EntityContainer(EntityType<? extends EntityContainer> type, Level world) {
        super(type, world);
        this.setSize(3.0F, 2.5F);
    }

    public EntityContainer(Level world) {
        this(RTMEntity.type(EntityContainer.class), world);
    }

    public EntityContainer(Level world, ItemStack itemStack, int x, int y, int z) {
        super(RTMEntity.type(EntityContainer.class), world, itemStack, x, y, z);
    }

    public EntityContainer(Level world, EntityVehicleBase par2, ItemStack itemStack, float[] par4Pos, byte id) {
        super(RTMEntity.type(EntityContainer.class), world, par2, itemStack, par4Pos, id);
    }

    @Override
    protected void readCargoFromNBT(CompoundTag nbt) {
        super.readCargoFromNBT(nbt);

        ListTag tagList = nbt.getList("Items", 10);
        for (int i = 0; i < tagList.size(); ++i) {
            CompoundTag nbt2 = tagList.getCompound(i);
            byte b0 = nbt2.getByte("Slot");

            if (b0 >= 0 && b0 < this.containerSlots.length) {
                this.containerSlots[b0] = ItemUtil.readFromNBT(nbt2);
            }
        }
    }

    @Override
    protected void writeCargoToNBT(CompoundTag nbt) {
        super.writeCargoToNBT(nbt);

        ListTag nbttaglist = new ListTag();
        for (int i = 0; i < this.containerSlots.length; ++i) {
            if (!this.containerSlots[i].isEmpty()) {
                CompoundTag nbttagcompound = new CompoundTag();
                nbttagcompound.putByte("Slot", (byte) i);
                ItemUtil.writeToNBT(nbttagcompound, this.containerSlots[i]);
                nbttaglist.add(nbttagcompound);
            }
        }

        if (nbttaglist.size() != 0)
            nbt.put("Items", nbttaglist);
    }

    private CompoundTag getCargoNBT() {
        return this.itemCargo.getOrCreateTag();
    }

    /** 1.12 getCollisionBox(entity): the other entity's box, except floors / vehicles / bogies */
    @Override
    public boolean canCollideWith(Entity entity) {
        return !(entity instanceof EntityFloor || entity instanceof EntityVehicleBase || entity instanceof EntityBogie);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
    }

    @Override
    protected void dropCargoItem() {
        this.writeCargoToNBT(this.getCargoNBT());
        this.spawnAtLocation(this.itemCargo, 1.0F);
    }

    @Override
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        if (super.processInitialInteract(player, hand)) {
            return true;
        }

        ItemStack itemstack = player.getInventory().getSelected();
        if (this.isIndependent && itemstack != null) {
            if (itemstack.getItem() instanceof ItemCargo && ItemUtil.getMetadata(itemstack) == 0) {
                double d0 = 1.5D;
                double d1 = 256.0D;
                List<Entity> list = this.level().getEntities(player,
                        new AABB(this.getX() - d0, this.getY(), this.getZ() - d0, this.getX() + d0, this.getY() + d1, this.getZ() + d0));
                EntityContainer topEntity = this;
                for (Entity entity : list) {
                    if (entity instanceof EntityContainer && entity.getY() > topEntity.getY()) {
                        topEntity = (EntityContainer) entity;
                    }
                }
                ResourceSet<ContainerConfig> set = topEntity.getResourceState().getResourceSet();
                EntityContainer cargo = new EntityContainer(this.level(), itemstack.copy(), 0, 0, 0);
                // 1.12 setPositionAndRotation
                cargo.moveTo(topEntity.getX(), topEntity.getY() + set.getConfig().containerHeight, topEntity.getZ(), topEntity.getYRot(), 0.0F);
                cargo.readCargoFromItem();
                if (!this.level().isClientSide) {
                    this.level().addFreshEntity(cargo);

                    ResourceState st2 = ((ItemCargo) itemstack.getItem()).getModelState(itemstack);
                    cargo.getResourceState().readFromNBT(st2.writeToNBT());
                    cargo.updateResourceState();
                }
                itemstack.shrink(1);
                return true;
            } else if (itemstack.getItem() instanceof ItemCrowbar) {
                this.attackEntityFrom(this.damageSources().anvil(null), 0.0F);
                return true;
            }
        }

        if (!this.level().isClientSide) {
            if (this.itemCargo != null) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdItemContainer, this.level(), this.getId(), 0, 0);
            }
        }
        return true;
    }

    @Override
    public Vec3 getPartVec() {
        if (this.getResourceState() == null) {
            this.needsUpdatePos = true;
            return Vec3.ZERO;
        }

        ContainerConfig cfg = this.getResourceState().getResourceSet().getConfig();
        CargoPos cp = CargoPos.getCargoPos(cfg.containerLength);
        float zPos = cp.zPos[this.getCargoId()];
        if (zPos == 20.0F) {
            zPos = 0.0F;
        }
        Vec3 vec = super.getPartVec();
        return PooledVec3.create(vec.getX(), vec.getY(), zPos);
    }

    // 1.12 IInventory -> 1.20 Container

    @Override
    public int getContainerSize() {
        return this.containerSlots.length;
    }

    @Override
    public ItemStack getItem(int par1) {
        return this.containerSlots[par1];
    }

    @Override
    public ItemStack removeItem(int par1, int par2) {
        if (!this.containerSlots[par1].isEmpty()) {
            ItemStack itemstack;
            if (this.containerSlots[par1].getCount() <= par2) {
                itemstack = this.containerSlots[par1];
                this.containerSlots[par1] = ItemStack.EMPTY;
                return itemstack;
            } else {
                itemstack = this.containerSlots[par1].split(par2);
                if (this.containerSlots[par1].getCount() == 0) {
                    this.containerSlots[par1] = ItemStack.EMPTY;
                }
                return itemstack;
            }
        } else {
            return ItemStack.EMPTY;
        }
    }

    @Override
    public ItemStack removeItemNoUpdate(int par1) {
        if (!this.containerSlots[par1].isEmpty()) {
            ItemStack itemstack = this.containerSlots[par1];
            this.containerSlots[par1] = ItemStack.EMPTY;
            return itemstack;
        } else {
            return ItemStack.EMPTY;
        }
    }

    @Override
    public void setItem(int par1, ItemStack itemStack) {
        this.containerSlots[par1] = itemStack;
        if (itemStack.getCount() > this.getMaxStackSize()) {
            itemStack.setCount(this.getMaxStackSize());
        }
    }

    // 1.12 getName "Inventory_Container", hasCustomName false: GuiItemContainer

    @Override
    public int getMaxStackSize() {
        return 1024;
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return this.distanceToSqr(player) < 64.0D;
    }

    @Override
    public void startOpen(Player player) {
        if (!this.level().isClientSide) {
            this.readCargoFromNBT(this.getCargoNBT());
        }
    }

    @Override
    public void stopOpen(Player player) {
        if (!this.level().isClientSide) {
            this.writeCargoToNBT(this.getCargoNBT());
        }
    }

    @Override
    public boolean canPlaceItem(int var1, ItemStack var2) {
        return true;
    }

    @Override
    public void clearContent() {
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.CONTAINER;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    protected ItemStack getItem() {
        return ItemUtil.create(RTMItem.itemCargo, 1, 0);
    }
}
