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
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * port notes:
 * <ul>
 * <li>Entity size: 1.12 set the cargo sizes (container / artillery 3.0 x 2.5, tie 3.0 x 0.125) only in the
 * {@code (World)} constructors; the item / freight car constructors chained to {@code EntityCargo(World)} and kept the
 * 1.12 Entity default 0.6 x 1.8. Kept: the registered type size is 0.6 x 1.8 and {@link #setSize} sets the per-entity
 * size, so a freshly placed cargo is 0.6 x 1.8 until reloaded (the client always creates it with the World
 * constructor).</li>
 * <li>NBT "ContainerItem" is written with {@link ItemUtil#writeToNBT} (int Count, string id), as the freight car
 * slots.</li>
 * </ul>
 */
public abstract class EntityCargo extends EntityVehiclePart {
    private static final EntityDataAccessor<Byte> CARGO_ID = SynchedEntityData.<Byte>defineId(EntityCargo.class, EntityDataSerializers.BYTE);

    protected ItemStack itemCargo;
    /**
     * port: the item of {@link #itemCargo}. ItemCargo#onItemUse shrinks the cargo stack to 0 (1.12 bug: it shrinks the
     * copy given to the entity); a 1.12 stack of 0 kept its item and tag (the model, so it survived a reload, and
     * nothing was dropped when broken), while a 1.20 empty stack reports air: its item is kept here for the NBT.
     */
    private net.minecraft.world.item.Item cargoItem;

    /** port: 1.12 Entity#setSize of this entity (null: the registered 0.6 x 1.8) */
    private EntityDimensions legacySize;

    public EntityCargo(EntityType<?> type, Level par1) {
        super(type, par1);
        this.noCulling = true; // 1.12 ignoreFrustumCheck
        this.blocksBuilding = true; // 1.12 preventEntitySpawning
    }

    public EntityCargo(EntityType<?> type, Level par1, ItemStack itemStack, int x, int y, int z) {
        this(type, par1);
        this.setItem(itemStack);
        this.isIndependent = true;
    }

    public EntityCargo(EntityType<?> type, Level par1, EntityVehicleBase par2, ItemStack itemStack, float[] par4Pos, byte id) {
        super(type, par1, par2, par4Pos);
        this.noCulling = true;
        this.blocksBuilding = true;
        this.setItem(itemStack);
        this.setCargoId(id);
        this.isIndependent = false;
    }

    /** 1.12 Entity#setSize */
    protected void setSize(float width, float height) {
        this.legacySize = EntityDimensions.scalable(width, height);
        this.refreshDimensions();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return this.legacySize != null ? this.legacySize : super.getDimensions(pose);
    }

    private void setItem(ItemStack stack) {
        if (stack.getCount() > 1) {
            stack.setCount(1);
        }
        this.itemCargo = stack;
        this.cargoItem = stack.getItem();
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(CARGO_ID, Byte.valueOf((byte) 0));
    }

    protected byte getCargoId() {
        return this.entityData.get(CARGO_ID);
    }

    protected void setCargoId(byte id) {
        this.entityData.set(CARGO_ID, Byte.valueOf((byte) id));
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        CompoundTag itemNBT = nbt.getCompound("ContainerItem");
        this.itemCargo = ItemUtil.readFromNBT(itemNBT);
        this.cargoItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.tryParse(itemNBT.getString("id")));
        this.setCargoId(nbt.getByte("cargoId"));
        this.readCargoFromItem();
        super.readEntityFromNBT(nbt);
    }

    protected abstract void readCargoFromNBT(CompoundTag nbt);

    public void readCargoFromItem() {
        CompoundTag itemNBT = this.itemCargo.getTag();
        if (itemNBT != null) {
            this.readCargoFromNBT(itemNBT);
        }
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        this.writeCargoToItem();
        CompoundTag itemNBT = new CompoundTag();
        ItemUtil.writeToNBT(itemNBT, this.itemCargo);
        if (this.itemCargo.isEmpty() && this.cargoItem != null && this.cargoItem != net.minecraft.world.item.Items.AIR) {
            // port: a 1.12 stack of 0 kept its item (1.20 getItem() is air), see cargoItem
            itemNBT.putString("id", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(this.cargoItem).toString());
        }
        nbt.put("ContainerItem", itemNBT);
        nbt.putByte("cargoId", this.getCargoId());
        super.writeEntityToNBT(nbt);
    }

    protected abstract void writeCargoToNBT(CompoundTag nbt);

    public void writeCargoToItem() {
        this.writeCargoToNBT(this.itemCargo.getOrCreateTag()); // 1.12: setTagCompound(new) when missing
    }

    @Override
    public void onLoadVehicle() {
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return this.attackEntityFrom(source, amount);
    }

    /**
     * 1.12 Entity#attackEntityFrom
     */
    public boolean attackEntityFrom(DamageSource par1, float par2) {
        if (this.isInvulnerableTo(par1) || this.isRemoved()) {
            return false;
        } else {
            if (!par1.is(DamageTypeTags.IS_EXPLOSION) && par1.getEntity() instanceof Player) {
                if (!this.level().isClientSide) {
                    if (this.isIndependent || this.getParentVehicle() == null) {
                        this.setDead();
                        if (!((Player) par1.getEntity()).getAbilities().instabuild) {
                            this.dropCargoItem();
                        }
                    }
                }
                return true;
            }
            return false;
        }
    }

    protected void dropCargoItem() {
        this.spawnAtLocation(this.itemCargo, 1.0F);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        // 1.12 processInitialInteract true: handled (no arm swing) -> CONSUME
        return this.processInitialInteract(player, hand) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /**
     * 1.12 Entity#processInitialInteract (default false)
     */
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        return false;
    }
}
