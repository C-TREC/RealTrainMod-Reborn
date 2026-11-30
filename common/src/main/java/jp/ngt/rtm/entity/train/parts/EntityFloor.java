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

import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class EntityFloor extends EntityVehiclePart {
    private static final EntityDataAccessor<Byte> TYPE = SynchedEntityData.<Byte>defineId(EntityFloor.class, EntityDataSerializers.BYTE);

    private int seatType;

    public EntityFloor(EntityType<? extends EntityFloor> type, Level par1) {
        super(type, par1);
        this.blocksBuilding = true; // 1.12 preventEntitySpawning
        // 1.12 setSize(1.0F, 0.0625F): the registered type size (RTMEntity)
    }

    public EntityFloor(Level par1) {
        this(RTMEntity.type(EntityFloor.class), par1);
    }

    public EntityFloor(Level par1, EntityVehicleBase par2, float[] par3Pos, byte par4Type) {
        super(RTMEntity.type(EntityFloor.class), par1, par2, par3Pos);
        this.blocksBuilding = true;
        this.setSeatType(par4Type);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(TYPE, Byte.valueOf((byte) 0));
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        this.setSeatType(nbt.getByte("seatType"));
        super.readEntityFromNBT(nbt);
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        nbt.putByte("seatType", this.getSeatType());
        super.writeEntityToNBT(nbt);
    }

    @Override
    public boolean canBeCollidedWith() {
        return false; // 1.12 getCollisionBoundingBox() == null
    }

    @Override
    public void onLoadVehicle() {
        this.getParentVehicle().setFloor(this);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
    }

    /**
     * 1.12 Entity#getMountedYOffset
     */
    public double getMountedYOffset() {
        return (double) this.getBbHeight() + 0.25D;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return this.attackEntityFrom(source, amount);
    }

    /**
     * 1.12 Entity#attackEntityFrom
     */
    public boolean attackEntityFrom(DamageSource par1, float par2) {
        if (this.getParentVehicle() == null || this.getParentVehicle().isRemoved()) {
            if (!this.level().isClientSide) {
                this.setDead();
            }
            return true;
        }
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        // 1.12 processInitialInteract true: handled (no arm swing) -> CONSUME
        return this.processInitialInteract(player, hand) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /**
     * 1.12 Entity#processInitialInteract
     */
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        Entity passenger = this.getFirstPassenger();
        if (passenger != null) {
            if (passenger instanceof Player && passenger != player) {
                return true;
            } else if (passenger instanceof Mob) {
                // 1.12 bug kept as a no-op: "passenger.startRiding((Entity) null)" threw a NullPointerException
                //  (Entity#startRiding dereferences its argument), so the mob was never dismounted.
                RTMCore.LOGGER.error("EntityFloor: 1.12 startRiding(null) on {} (NullPointerException in 1.12), ignored", passenger);
                return true;
            }
            return true;
        } else {
            int seatType = this.getSeatType();
            if (!this.level().isClientSide && seatType != 0 && this.isMaintenanceBlocked()) {
                // port addition (BogieMaintenance): no seat of a car with a detached bogie or a lifted body
                if (!player.isShiftKeyDown()) {
                    EntityTrainBase.sendMountBlocked(player);
                }
                return true;
            }
            if (!this.level().isClientSide && seatType != 0) {
                if (NGTUtil.isEquippedItem(player, Items.LEAD)) {
                    double d0 = 7.0D;
                    List<Mob> list = this.level().getEntitiesOfClass(Mob.class,
                            new AABB(this.getX() - d0, this.getY() - d0, this.getZ() - d0, this.getX() + d0, this.getY() + d0, this.getZ() + d0));
                    for (Mob living : list) {
                        if (living.isLeashed() && living.getLeashHolder().equals(player)) {
                            living.dropLeash(true, true); // 1.12 clearLeashed(true, true)
                            living.startRiding(this);
                            return true;
                        }
                    }
                }

                if (!player.isShiftKeyDown()) {
                    player.startRiding(this);
                }
            }
            return true;
        }
    }

    /** port addition (BogieMaintenance): the parent car has a detached bogie or a lifted body (no add-on: never) */
    public boolean isMaintenanceBlocked() {
        return this.getParentVehicle() instanceof EntityTrainBase train && train.isMaintenanceImmobilized();
    }

    /** port addition (BogieMaintenance): nobody sits down on a seat of a car under maintenance (see EntityTrainBase) */
    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return !this.isMaintenanceBlocked() && super.canAddPassenger(passenger);
    }

    public void setSeatType(byte par1) {
        this.getEntityData().set(TYPE, Byte.valueOf(par1));
    }

    public byte getSeatType() {
        return this.getEntityData().get(TYPE);
    }

    @Override
    protected void checkInsideBlocks() {
        // 1.12 doBlockCollisions: empty
    }

    // 1.12 getBrightnessForRender: the vehicle brightness (RenderSeat uses the vehicle light level)

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
        this.updatePassenger(passenger);
    }

    /**
     * 1.12 EntityFloor#updatePassenger: Entity#updatePassenger (y = posY + getMountedYOffset() + passenger
     * getYOffset()) + turning the player with the train
     */
    public void updatePassenger(Entity passenger) {
        if (this.hasPassenger(passenger)) {
            passenger.setPos(this.getX(), this.getY() + this.getMountedYOffset() + EntityVehicleBase.getLegacyYOffset(passenger), this.getZ());
        }

        if (!this.hasPassenger(passenger)) return;

        EntityVehicleBase<?> vehicle = this.getParentVehicle();

        if (!(passenger instanceof Player) || !(vehicle instanceof EntityTrainBase))
            return;

        Player player = ((Player) passenger);

        float yaw = Mth.wrapDegrees(vehicle.getYRot() - vehicle.yRotO);
        float pitch = Mth.wrapDegrees(vehicle.getXRot() - vehicle.xRotO);

        player.yBodyRot -= yaw;
        player.setYRot(player.getYRot() - yaw);
        player.setXRot(player.getXRot() - pitch);
    }
}
