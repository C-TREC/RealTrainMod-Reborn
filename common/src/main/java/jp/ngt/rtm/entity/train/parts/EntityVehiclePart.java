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

import jp.ngt.ngtlib.entity.EntityCustom;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import tw.com.c_trec.rtmr.entity.util.EntityLookup;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.core.Rotations;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * port: 1.12 {@code getVehicle()} (the parent vehicle) clashes with the 1.20 {@code Entity#getVehicle()} (the entity
 * this one rides, used by vanilla to decide riding / ticking), so it is {@link #getParentVehicle()} here. Pack
 * scripts calling {@code getVehicle()} on a vehicle part are linked to it by
 * {@code tw.com.c_trec.rtmr.compat.script.LegacyMappings}.
 */
public abstract class EntityVehiclePart extends EntityCustom {
    private static final EntityDataAccessor<Integer> TRAIN_ID = SynchedEntityData.<Integer>defineId(EntityVehiclePart.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Rotations> POS = SynchedEntityData.<Rotations>defineId(EntityVehiclePart.class, EntityDataSerializers.ROTATIONS);

    protected boolean isIndependent;
    private EntityVehicleBase parent;
    private UUID unloadedParent;
    public boolean needsUpdatePos;

    private LivingEntity rider;

    public EntityVehiclePart(EntityType<?> type, Level par1) {
        super(type, par1);
    }

    public EntityVehiclePart(EntityType<?> type, Level par1, EntityVehicleBase par2, float[] par3Pos) {
        this(type, par1);
        this.setVehicle(par2);
        this.setPartPos(par3Pos[0], par3Pos[1], par3Pos[2]);
        this.updatePartPos(par2);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(TRAIN_ID, Integer.valueOf(0));
        this.entityData.define(POS, new Rotations(0.0F, 0.0F, 0.0F));
    }

    @Override
    public void syncData() {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        this.writeEntityToNBT(nbt);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        this.readEntityFromNBT(nbt);
    }

    protected void writeEntityToNBT(CompoundTag nbt) {
        nbt.putBoolean("Independent", this.isIndependent);
        Vec3 v3 = this.getPartVec();
        nbt.putFloat("vecX", (float) v3.getX());
        nbt.putFloat("vecY", (float) v3.getY());
        nbt.putFloat("vecZ", (float) v3.getZ());
        if (this.getParentVehicle() != null) {
            long l0 = 0L;
            long l1 = 0L;
            UUID uuid = this.getParentVehicle().getUUID();
            if (uuid != null) {
                l0 = uuid.getMostSignificantBits();
                l1 = uuid.getLeastSignificantBits();
            }
            nbt.putLong("trainUUID_Most", l0);
            nbt.putLong("trainUUID_Least", l1);
        }
    }

    protected void readEntityFromNBT(CompoundTag nbt) {
        this.isIndependent = nbt.getBoolean("Independent");
        float vX = nbt.getFloat("vecX");
        float vY = nbt.getFloat("vecY");
        float vZ = nbt.getFloat("vecZ");
        this.setPartPos(vX, vY, vZ);
        if (nbt.contains("trainUUID_Most", 4) && nbt.contains("trainUUID_Least", 4)) {
            long l0 = nbt.getLong("trainUUID_Most");
            long l1 = nbt.getLong("trainUUID_Least");
            if (l0 != 0L && l1 != 0L) {
                UUID uuid = new UUID(l0, l1);
                if (!this.loadTrainFromUUID(uuid)) {
                    this.unloadedParent = uuid;
                }
            }
        }
    }

    private boolean loadTrainFromUUID(UUID uuid) {
        // 1.12: linear search of world.loadedEntityList
        Entity entity = EntityLookup.findLoaded(this.level(), uuid);
        if (entity instanceof EntityVehicleBase) {
            this.setVehicle((EntityVehicleBase) entity);
            this.onLoadVehicle();
            return true;
        }
        return false;
    }

    public abstract void onLoadVehicle();

    @Override
    public boolean canCollideWith(Entity par1) {
        return false; // 1.12 getCollisionBox(entity) == null
    }

    @Override
    public boolean canBeCollidedWith() {
        return true; // 1.12 getCollisionBoundingBox() = the entity box (solid)
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved(); // 1.12 canBeCollidedWith
    }

    @Override
    protected Entity.MovementEmission getMovementEmission() {
        return Entity.MovementEmission.NONE; // 1.12 canTriggerWalking false
    }

    @Override
    public void onUpdate() {
        if (!this.level().isClientSide) {
            if (this.tickCount > 100 && !this.isIndependent) {
                EntityVehicleBase parent = this.getParentVehicle();
                if (parent == null || parent.isRemoved()) {
                    this.setDead();
                    return;
                }
            }
            if (this.getFirstPassenger() != null) {
                if (this.rider == null && this.getFirstPassenger() instanceof LivingEntity) {
                    this.rider = (LivingEntity) this.getFirstPassenger();
                }
            } else if (this.rider != null) {
                this.onDismount(this.rider);
                this.rider = null;
            }
        }

        if (this.isIndependent) {
            this.xo = this.getX();
            this.yo = this.getY();
            this.zo = this.getZ();
            this.xRotO = this.getXRot();
            this.yRotO = this.getYRot();
        } else {
            if (this.unloadedParent != null) {
                if (this.loadTrainFromUUID(this.unloadedParent)) {
                    this.unloadedParent = null;
                }
            }

            super.onUpdate();

            EntityVehicleBase vehicle = this.getParentVehicle();
            if (vehicle != null) {
                this.updatePartPos(vehicle);
            }
        }
    }

    public void onDismount(Entity rider) {
        if (this.getParentVehicle() != null) {
            this.getParentVehicle().fixRiderPosOnDismount(rider, this);
        }
    }

    /**
     * port: 1.12 EntityLivingBase#dismountEntity searched a free spot from the passenger position; the passenger is
     * moved beside the vehicle by {@link #onDismount} on the next update (as in 1.12). With RTMConfig#dismountInPlace a
     * player stays here (the seat) unless the spot is inside blocks (see EntityVehicleBase#fixRiderPosOnDismount).
     */
    @Override
    public net.minecraft.world.phys.Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
    }

    public void updatePartPos(EntityVehicleBase vehicle) {
        Vec3 v3 = this.getPartVec();
        v3 = v3.rotateAroundZ(-vehicle.rotationRoll);
        v3 = v3.rotateAroundX(vehicle.getXRot());
        v3 = v3.rotateAroundY(vehicle.getYRot());
        // port addition: + the add-on lift offset of a train (BogieMaintenance; 0 = as before)
        this.setPos(vehicle.getX() + v3.getX(), vehicle.getY() + v3.getY() + vehicle.getLiftOffset(), vehicle.getZ() + v3.getZ());
        this.setRotation(vehicle.getYRot(), vehicle.getXRot());
        this.needsUpdatePos = false;
    }

    /**
     * 1.12 Entity#setRotation: yaw % 360, pitch % 360
     */
    protected void setRotation(float yaw, float pitch) {
        this.setYRot(yaw % 360.0F);
        this.setXRot(pitch % 360.0F);
    }

    @Override
    public void lerpTo(double par1, double par3, double par5, float par7, float par8, int par9, boolean teleport) {
        // 1.12 setPositionAndRotationDirect (client)
        if (this.getParentVehicle() == null || this.getParentVehicle().getSpeed() == 0.0F) {
            this.setPos(par1, par3, par5);
            this.setRotation(par7, par8);
        }
    }

    @Override
    public void lerpMotion(double par1, double par3, double par5) {
        // 1.12 setVelocity (client): empty
    }

    @Override
    public void move(MoverType type, net.minecraft.world.phys.Vec3 movement) {
    }

    @Override
    public void push(double par1, double par3, double par5) {
        // 1.12 addVelocity: empty
    }

    public void setVehicle(EntityVehicleBase vehicle) {
        this.getEntityData().set(TRAIN_ID, Integer.valueOf(vehicle.getId()));
    }

    /**
     * 1.12 EntityVehiclePart#getVehicle (see class comment)
     */
    /** port addition (crosshair pick, tw.com.c_trec.rtmr.client.VehiclePick): an independent part does not follow a vehicle */
    public boolean isIndependentPart() {
        return this.isIndependent;
    }

    public EntityVehicleBase getParentVehicle() {
        if (this.parent == null) {
            int id = this.getEntityData().get(TRAIN_ID);
            Entity entity = this.level().getEntity(id);
            if (entity instanceof EntityVehicleBase) {
                this.parent = (EntityVehicleBase) entity;
            }
        }
        return this.parent;
    }

    public void setPartPos(float x, float y, float z) {
        this.getEntityData().set(POS, new Rotations(x, y, z));
    }

    public Vec3 getPartVec() {
        Rotations ro = this.getEntityData().get(POS);
        return PooledVec3.create(ro.getX(), ro.getY(), ro.getZ());
    }
}
