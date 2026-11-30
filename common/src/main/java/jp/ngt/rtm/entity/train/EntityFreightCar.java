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

package jp.ngt.rtm.entity.train;

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.parts.EntityArtillery;
import jp.ngt.rtm.entity.train.parts.EntityCargo;
import jp.ngt.rtm.entity.train.parts.EntityCargoWithModel;
import jp.ngt.rtm.entity.train.parts.EntityContainer;
import jp.ngt.rtm.entity.train.parts.EntityTie;
import jp.ngt.rtm.item.ItemCargo;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 1.12 IInventory -> 1.20 {@link Container}. NBT "Items" written with {@link ItemUtil#writeToNBT}.
 * 1.12 bug kept: only the slots that have a cargo entity are saved (writeCargoToItem first), so an item that is not
 * a cargo item, or a cargo that was not spawned yet, is lost when the freight car is saved.
 */
public final class EntityFreightCar extends EntityTrainBase implements Container {
    private static final float[][] CARGO_POS = new float[][]{
            {0.0F, 0.0F, 8.0F},
            {0.0F, 0.0F, 4.0F},
            {0.0F, 0.0F, 0.0F},
            {0.0F, 0.0F, -4.0F},
            {0.0F, 0.0F, -8.0F}};

    private ItemStack[] cargoSlots = ItemUtil.getEmptyArray(5);
    public EntityCargo[] cargoEntities = new EntityCargo[5];

    public EntityFreightCar(EntityType<? extends EntityFreightCar> type, Level world) {
        super(type, world);
    }

    public EntityFreightCar(Level world) {
        this(RTMEntity.type(EntityFreightCar.class), world);
    }

    public EntityFreightCar(Level world, String s) {
        this(world);
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        super.readEntityFromNBT(nbt);

        ListTag list = nbt.getList("Items", 10);
        for (int i = 0; i < list.size(); ++i) {
            CompoundTag nbt1 = list.getCompound(i);
            if (nbt1.contains("Slot", 1)) {
                byte b0 = nbt1.getByte("Slot");
                if (b0 >= 0 && b0 < this.cargoSlots.length) {
                    this.cargoSlots[b0] = ItemUtil.readFromNBT(nbt1);
                }
            }
        }
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);
        ListTag list = new ListTag();
        for (int i = 0; i < this.cargoSlots.length; ++i) {
            if (this.cargoSlots[i] != null && this.cargoEntities[i] != null) {
                this.cargoEntities[i].writeCargoToItem();
                CompoundTag nbt0 = new CompoundTag();
                nbt0.putByte("Slot", (byte) i);
                ItemUtil.writeToNBT(nbt0, this.cargoSlots[i]);
                list.add(nbt0);
            }
        }
        nbt.put("Items", list);
    }

    @Override
    public void setDead() {
        super.setDead();

        for (int i = 0; i < this.cargoEntities.length; ++i) {
            if (this.cargoEntities[i] != null) {
                this.cargoEntities[i].setDead();
            }
        }
    }

    @Override
    public void onVehicleUpdate() {
        super.onVehicleUpdate();

        if (!this.level().isClientSide) {
            for (int i = 0; i < this.cargoSlots.length; ++i) {
                if (this.hasCargo(i)) {
                    if (this.cargoEntities[i] == null) {
                        EntityCargo entity = this.createCargoEntity((byte) i);
                        entity.updatePartPos(this);
                        this.level().addFreshEntity(entity);
                        this.cargoEntities[i] = entity;
                    }
                } else {
                    if (this.cargoEntities[i] != null) {
                        this.cargoEntities[i].setDead();
                        this.cargoEntities[i] = (EntityContainer) null;
                    }
                }
            }
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private EntityCargo createCargoEntity(byte slot) {
        EntityCargo cargo = null;
        int damage = ItemUtil.getMetadata(this.cargoSlots[slot]);
        float[] pos = CARGO_POS[slot].clone();
        pos[1] += this.getVehicleYOffset();
        switch (damage) {
            case 0:
                cargo = new EntityContainer(this.level(), this, this.cargoSlots[slot], pos, slot);
                break;
            case 1:
                cargo = new EntityArtillery(this.level(), this, this.cargoSlots[slot], pos, slot);
                break;
            case 2:
                cargo = new EntityTie(this.level(), this, this.cargoSlots[slot], pos, slot);
                break;
            default:
                cargo = new EntityContainer(this.level(), this, this.cargoSlots[slot], pos, slot);
                break;
        }

        cargo.readCargoFromItem();

        if (damage == 0 || damage == 1) {
            EntityCargoWithModel entity = (EntityCargoWithModel) cargo;
            ResourceState state = entity.getResourceState();
            if (state.getResourceSet().isDummy()) {
                state.setResourceName(state.type.defaultName);
                entity.updateResourceState();
            }
        }

        return cargo;
    }

    @Override
    public boolean attackEntityFrom(DamageSource par1, float par2) {
        if (!this.level().isClientSide) {
            for (int i = 0; i < this.cargoSlots.length; ++i) {
                if (this.cargoSlots[i] != null) {
                    this.spawnAtLocation(this.cargoSlots[i], 1.0F);
                }
            }
        }
        return super.attackEntityFrom(par1, par2);
    }

    @Override
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        if (super.processInitialInteract(player, hand)) {
            return true;
        } else {
            if (!this.level().isClientSide) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdFreightCar, player.level(), this.getId(), 0, 0);
            }
            return true;
        }
    }

    private boolean hasCargo(int par1) {
        ItemStack itemstack = this.cargoSlots[par1];
        return itemstack != null && itemstack.getItem() instanceof ItemCargo;
    }

    // 1.12 IInventory -> 1.20 Container

    @Override
    public int getContainerSize() {
        return this.cargoSlots.length;
    }

    @Override
    public ItemStack getItem(int par1) {
        return this.cargoSlots[par1];
    }

    @Override
    public ItemStack removeItem(int par1, int par2) {
        if (!this.cargoSlots[par1].isEmpty()) {
            ItemStack itemstack;
            if (this.cargoSlots[par1].getCount() <= par2) {
                itemstack = this.cargoSlots[par1];
                this.cargoSlots[par1] = ItemStack.EMPTY;
                return itemstack;
            } else {
                itemstack = this.cargoSlots[par1].split(par2);
                if (this.cargoSlots[par1].getCount() == 0) {
                    this.cargoSlots[par1] = ItemStack.EMPTY;
                }
                return itemstack;
            }
        } else {
            return ItemStack.EMPTY;
        }
    }

    @Override
    public ItemStack removeItemNoUpdate(int par1) {
        if (!this.cargoSlots[par1].isEmpty()) {
            ItemStack itemstack = this.cargoSlots[par1];
            this.cargoSlots[par1] = ItemStack.EMPTY;
            return itemstack;
        } else {
            return ItemStack.EMPTY;
        }
    }

    @Override
    public void setItem(int par1, ItemStack itemStack) {
        this.cargoSlots[par1] = itemStack;
        if (!itemStack.isEmpty() && itemStack.getCount() > this.getMaxStackSize()) {
            itemStack.setCount(this.getMaxStackSize());
        }
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return this.distanceToSqr(player) < 64.0D;
    }

    @Override
    public void clearContent() {
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.TRAIN_CC;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }
}
