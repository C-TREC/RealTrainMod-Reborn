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

package jp.ngt.rtm.entity.vehicle;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.cfg.VehicleConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicle;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * Cars, ships, planes and lifts (1.12 EntityVehicle).
 * <p>
 * Name mapping: 1.12 {@code onGround} = 1.20 {@link #onGround()}, {@code inWater} = {@code wasTouchingWater},
 * {@code stepHeight} = {@link #maxUpStep()}, {@code moveStrafing / moveForward} of the rider = {@code xxa / zza}
 * (set on the server from the rider's input packet as in 1.12). The synced on-ground flag (1.12 protected
 * {@code setOnGround}) is {@link #setOnGroundSync} because 1.20 {@code Entity#setOnGround} is the physics flag.
 */
public abstract class EntityVehicle extends EntityVehicleBase<ModelSetVehicle> {
    private static final EntityDataAccessor<Byte> ON_GROUND = SynchedEntityData.defineId(EntityVehicle.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(EntityVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED2 = SynchedEntityData.defineId(EntityVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MOV_FOR = SynchedEntityData.defineId(EntityVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MOV_STR = SynchedEntityData.defineId(EntityVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<CompoundTag> NGTO = SynchedEntityData.defineId(EntityVehicle.class, EntityDataSerializers.COMPOUND_TAG);

    /** 1.12 EntityVehicle constructor setSize(2.0F, 2.0F) (also the registered type size, RTMEntity) */
    public static final float DEFAULT_SIZE = 2.0F;

    protected double speed;
    public float vibration;
    private float prevPitchDif, prevRollDif;
    public float accelerationStrafe, accelerationForward;//SUからの参照用
    private int accelerationDecCount;
    private VehicleNGTO vngto;

    public final VehicleController controller = new VehicleController();

    /** 1.12 Entity#setSize (width, height); null = the type size */
    private EntityDimensions legacySize;

    //rivate final List aabbList = new ArrayList();

    public EntityVehicle(EntityType<?> type, Level world) {
        super(type, world);
        this.setSize(DEFAULT_SIZE, DEFAULT_SIZE);

        if (world.isClientSide) {
            this.seatRotation = -MAX_SEAT_ROTATION;
        }
    }

    /**
     * 1.12 Entity#setSize
     */
    protected void setSize(float width, float height) {
        if (this.legacySize == null || this.legacySize.width != width || this.legacySize.height != height) {
            this.legacySize = EntityDimensions.scalable(width, height);
            this.refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return this.legacySize != null ? this.legacySize : super.getDimensions(pose);
    }

    /**
     * 1.12 Entity#stepHeight
     */
    protected void setStepHeight(float par1) {
        this.setMaxUpStep(par1);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(ON_GROUND, Byte.valueOf((byte) 0));
        this.entityData.define(SPEED, Float.valueOf(0.0F));
        this.entityData.define(SPEED2, Float.valueOf(0.0F));
        this.entityData.define(MOV_FOR, Float.valueOf(0.0F));
        this.entityData.define(MOV_STR, Float.valueOf(0.0F));
        this.entityData.define(NGTO, new CompoundTag());
    }

    /**
     * 1.12 getCollisionBox(entity): {@code entity.canBePushed() ? null : entity.getEntityBoundingBox()}, i.e. this
     * vehicle moving collides with the boxes of entities that cannot be pushed (and, as every 1.12 entity, with the
     * solid boxes of the others: 1.20 canBeCollidedWith). Passengers of the same vehicle are skipped as in 1.12.
     */
    @Override
    public boolean canCollideWith(Entity entity) {
        return (entity.canBeCollidedWith() || !entity.isPushable()) && !this.isPassengerOfSameVehicle(entity);
    }

    /**
     * 1.12 Entity#getMountedYOffset
     */
    public double getMountedYOffset() {
        return 0.0D;
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        super.readEntityFromNBT(nbt);
        this.setNGTO(VehicleNGTO.readFromNBT(nbt.getCompound("NGTO"), false));
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);
        if (this.getNGTO() != null) {
            nbt.put("NGTO", this.getNGTO().writeToNBT());
        }
    }

    @Override
    public void onVehicleUpdate() {
        super.onVehicleUpdate();

        this.updateVibration();

        if (this.level().isClientSide) {
            //NGTLog.debug("" + this.getAccelerationForward());
        } else {
            if (this.getFirstPassenger() == null) {
                this.controller.onUpdate(this);
            }

            //Packet送信しまくり
            //this.updateResourceState();//座席更新

            this.setOnGroundSync(this.onGround());
            this.setSpeed((float) this.speed);
            this.setSpeed2((float) this.speed);
            this.setAccelerationForward(this.accelerationForward);
            this.setAccelerationStrafe(this.accelerationStrafe);

            this.updateRotation();
            this.setRotation(this.getYRot(), this.getXRot());
        }
    }

    @Override
    protected void updateFallState() {
        if (this.onGround()) {
            this.setMotionY(0.0D);
        } else {
            super.updateFallState();
        }
    }

    @Override
    protected void updateMovement() {
        if (this.accelerationDecCount > 0) {
            //livingの加速度判定が5tick毎なので、livingの加速度が0の場合でもこちらの加速度が直ちに0にならないように
            float f0 = (float) (this.accelerationDecCount - 1) / (float) this.accelerationDecCount;
            this.accelerationForward *= f0;
            this.accelerationStrafe *= f0;
        }

        if (this.shouldUpdateMotion()) {
            if (this.getFirstPassenger() != null && this.getFirstPassenger() instanceof LivingEntity) {
                LivingEntity living = (LivingEntity) this.getFirstPassenger();
                this.updateMotion(living, living.xxa, living.zza);
            }
        }

        super.updateMovement();
    }

    @Override
    protected void applyPhysicalEffect() {
        VehicleConfig cfg = this.getResourceState().getResourceSet().getConfig();

        if (!this.shouldUpdateMotion()) {
            if (this.onGround()) {
                this.speed *= cfg.getFriction(this.onGround());
                this.setMotionX(this.getMotionX() * 0.9D);
                this.setMotionZ(this.getMotionZ() * 0.9D);
                if (cfg.hoveringSpeed == 0.0F || this.getMotionY() < 0.0D) {
                    this.setMotionY(0.0D);
                }
            } else {
                this.speed *= 0.9999D;

                super.applyPhysicalEffect();

                if (cfg.hoveringSpeed != 0.0F) {
                    this.setMotionX(this.getMotionX() * 0.9D);
                    this.setMotionZ(this.getMotionZ() * 0.9D);
                }
            }
        }
    }

    protected void updateVibration() {
        double dxz = this.getMotionX() * this.getMotionX() + this.getMotionZ() * this.getMotionZ();

        // KaizPatchX behavior (user decision 2026-11-11): the JSON `vibration` (VehicleConfig) has no effect; the field
        // alternates like K EntityVehicle#updateVibration (0 / 0.025 moving / 0.01 stopped).
        // AppleExtended: float[] v = cfg.vibration; this.vibration = dxz > 0.0D ? v[1] : v[0];
        if (this.vibration > 0.0F) {
            this.vibration = 0.0F;
        } else {
            this.vibration = dxz > 0.0D ? 0.025F : 0.01F;
        }
    }

    /**
     * プレーヤーの操作を反映するか
     */
    protected boolean shouldUpdateMotion() {
        return this.onGround();
    }

    @Override
    protected void updateBlockCollisionState() {
        int x = NGTMath.floor(this.getX());
        // port: 1.12 (int) minY; floor is the same for y >= 0 (the only 1.12 heights) and correct below 0
        int y = NGTMath.floor(this.getBoundingBox().minY);
        int z = NGTMath.floor(this.getZ());
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = this.level().getBlockState(pos);
        // 1.12 Blocks.AIR (1.20 air / cave_air / void_air), Material#isLiquid (water / lava)
        boolean isAir = state.isAir();
        boolean isLiquid = state.liquid();
        // (1.12 also tested state.getBoundingBox(world, pos) == null, which no block returned)
        if (isAir || isLiquid) {
            pos = pos.below();
            state = this.level().getBlockState(pos);
            this.wasTouchingWater = isLiquid;
        }

		/*AxisAlignedBB aabb = null;
		if(block instanceof BlockLargeRailBase)
		{
			this.aabbList.clear();
			block.addCollisionBoxesToList(this.worldObj, x, y, z,
					AxisAlignedBB.getBoundingBox(0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D), this.aabbList, this);
			if(!this.aabbList.isEmpty())
			{
				aabb = (AxisAlignedBB)this.aabbList.get(0);
			}
		}
		else
		{
			aabb = block.getCollisionBoundingBoxFromPool(this.worldObj, x, y, z);
		}
		this.onGround = (aabb == null) ? false : (this.boundingBox.minY - aabb.maxY <= 0.0625D);*/
    }

    @Override
    protected void updateEntityCollisionState() {
        // 1.12 AxisAlignedBB#expand grew the positive side only (= 1.20 expandTowards); kept
        List<Entity> list = this.level().getEntities(this, this.getBoundingBox().expandTowards(0.25D, 0.25D, 0.25D));
        if (list != null && !list.isEmpty()) {
            for (int k = 0; k < list.size(); ++k) {
                Entity entity = list.get(k);
                if (entity != this.getFirstPassenger() && entity.isPushable()) {
                    this.applyEntityCollision(entity);
                }
            }
        }
    }

    protected void updateMotion(LivingEntity entity, float moveStrafe, float moveForward) {
        VehicleConfig cfg = this.getResourceState().getResourceSet().getConfig();

        this.speed += moveForward * cfg.getAcceleration(this.onGround());
        float maxSpeed = cfg.getMaxSpeed(this.onGround());
        float f0 = (float) (moveStrafe * cfg.getYawCoefficient(this.onGround()));
        f0 *= cfg.changeYawOnStopping ? ((this.speed >= 0.0F) ? 1.0F : -1.0F) : (this.speed / maxSpeed);
        float maxYaw = cfg.getMaxYaw(this.onGround());
        f0 = (f0 > maxYaw) ? maxYaw : ((f0 < -maxYaw) ? -maxYaw : f0);
        // a car with maxSpeed 0 (the script tools of SuperRailBuilder3 / SRBX / NGTO Builder) turns by 0 / 0 = NaN every
        // tick: 1.12 stored the NaN yaw (sent to clients as 0, the tool scripts set it to 0 again); 1.20 Entity#setYRot
        // refuses a non-finite yaw and logs an error each time. Leave the yaw as it is, without the log.
        if (Float.isFinite(f0)) {
            this.setYRot(this.getYRot() + f0);
        }

        this.speed = (this.speed > maxSpeed) ? maxSpeed : ((this.speed < -maxSpeed) ? -maxSpeed : this.speed);

        Vec3 vec = this.getMotionVec();
        this.setMotionX(vec.getX());
        this.setMotionZ(vec.getZ());
        if (moveForward == 0.0F) {
            this.speed *= cfg.getFriction(this.onGround());
        }

        if (Math.abs(this.speed) < 0.001D) {
            this.speed = 0.0D;
            this.setMotionX(0.0D);
            this.setMotionZ(0.0D);
        }

        this.accelerationForward = moveForward;
        this.accelerationStrafe = moveStrafe;
        this.accelerationDecCount = 5;
    }

    protected Vec3 getMotionVec() {
        VehicleConfig cfg = this.getResourceState().getResourceSet().getConfig();
        float maxSpeed = cfg.getMaxSpeed(this.onGround());
        //滑り再現:1.0~0.0
        float f0 = (float) (1.0D - (this.speed / maxSpeed));
        float f1 = this.yRotO + (NGTMath.wrapAngle(this.getYRot() - this.yRotO) * f0);
        float yaw2 = (this.onGround() || this.wasTouchingWater) ? f1 : this.getYRot();
        Vec3 vec = PooledVec3.create(0.0D, 0.0D, this.speed);
        vec = vec.rotateAroundY(yaw2);
        return vec;
    }

    /**
     * ブロック高さからPitchとRollを設定
     */
    protected void updateRotation() {
        float prevPitch = this.getXRot();
        float prevRoll = this.rotationRoll;
        float pitch = this.getXRot();
        float roll = this.rotationRoll;

        if (this.onGround()) {
            if (this.getMotionX() != 0.0D || this.getMotionZ() != 0.0D) {
                double hFront = this.getBlockHeight(this.getYRot());
                double hBack = this.getBlockHeight(this.getYRot() + 180.0F);
                double hLeft = this.getBlockHeight(this.getYRot() + 90.0F);
                double hRight = this.getBlockHeight(this.getYRot() - 90.0F);
                pitch = (float) NGTMath.toDegrees(Math.atan2(hFront - hBack, this.getBbWidth()));
                roll = (float) NGTMath.toDegrees(Math.atan2(hLeft - hRight, this.getBbWidth()));
                //NGTLog.debug("" + hFront + "," + hBack + "," + hLeft + "," + hRight);
            } else {
                pitch *= 0.75F;
                roll *= 0.75F;
            }
        } else {
            pitch *= 0.75F;
            roll *= 0.75F;
        }

        if (Math.abs(pitch) < 0.01F) {
            pitch = 0.0F;
        }

        if (Math.abs(roll) < 0.01F) {
            roll = 0.0F;
        }

        float pitchDif = pitch - prevPitch;
        pitch = prevPitch + (pitchDif + this.prevPitchDif) * 0.5F;
        this.prevPitchDif = pitch - prevPitch;

        float rollDif = roll - prevRoll;
        roll = prevRoll + (rollDif + this.prevRollDif) * 0.5F;
        this.prevRollDif = roll - prevRoll;

        this.setXRot(pitch);
        this.rotationRoll = roll;
    }

    private double getBlockHeight(float yaw) {
        float rad = NGTMath.toRadians(yaw);
        double r = (double) this.getBbWidth() * 0.5D;
        int blockX = NGTMath.floor(this.getX() + (double) Mth.sin(rad) * r);
        int blockZ = NGTMath.floor(this.getZ() + (double) Mth.cos(rad) * r);
        int blockY = NGTMath.floor(this.getY()) + (int) this.maxUpStep();
        BlockPos pos = new BlockPos(blockX, blockY, blockZ);
        BlockState state = null;
        AABB aabb = null;
        // port: 1.12 searched down to y > 0 (its lowest height); 1.20 worlds go down to the minimum build height
        for (; blockY > this.level().getMinBuildHeight(); --blockY) {
            state = this.level().getBlockState(pos);
            //aabb = state.getCollisionBoundingBox(this.world, pos);
            aabb = getLegacyCollisionBox(this.level(), state, pos);//レール関係
            if (aabb != null) {
                double y = aabb.maxY;
                if (state.getBlock() instanceof BlockLargeRailBase) {
                    y -= BlockLargeRailBase.AABB_ADD_Y;
                }
                return y + (double) blockY - 1;
            }
            pos = pos.below();
        }
        return this.getY();
    }

    /**
     * 1.12 {@code Block#getCollisionBoundingBox(state, world, pos)} (block-local box, null = no collision): the 1.20
     * collision shape bounds. 1.12 BlockLargeRailBase passed (0, 0, 0) instead of pos to its box lookup (so its box
     * is the full block, or the rail at the world origin), plus AABB_ADD_Y when the rail at pos does not allow
     * crossing; that bug is kept.
     */
    public static AABB getLegacyCollisionBox(Level level, BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof BlockLargeRailBase) {
            BlockLargeRailBase rail = (BlockLargeRailBase) state.getBlock();
            AABB box = rail.getBoundingBox(state, level, BlockPos.ZERO);
            double add = rail.preventMobMovement(level, pos) ? BlockLargeRailBase.AABB_ADD_Y : 0.0D;
            return box.setMaxY(box.maxY + add);
        }
        VoxelShape shape = state.getCollisionShape(level, pos);
        return shape.isEmpty() ? null : shape.bounds();
    }

    @Override
    public Vec3 getRiderPos(Entity passenger) {
        Vec3 vec = super.getRiderPos(passenger);
        if (this.getNGTO() != null) {
            VehicleNGTO obj = this.getNGTO();
            vec = PooledVec3.create(obj.riderPosX * obj.scale, obj.riderPosY * obj.scale, obj.riderPosZ * obj.scale);
        }
        return vec;
    }

    // 1.12 updateFallState(y, onGround, state, pos): super only (1.20 checkFallDamage)

    /**
     * 1.12 fall(distance, damageMultiplier): empty (no fall damage, no landing effects of the block)
     */
    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    /**
     * キー入力
     */
    public void setUpDown(int par1) {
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
        if (player.isShiftKeyDown()) {
            if (this.level().isClientSide) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdSelectEntityModel, player.level(), this.getId(), 0, 0);
            }
            return true;
        }

        if (this.getFirstPassenger() instanceof Player && this.getFirstPassenger() != player) {
            return true;
        } else {
            if (!this.level().isClientSide) {
                player.startRiding(this);
            }
            return true;
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return this.attackEntityFrom(source, amount);
    }

    /**
     * 1.12 Entity#attackEntityFrom
     */
    public boolean attackEntityFrom(DamageSource source, float par2) {
        if (!this.level().isClientSide && source.getEntity() instanceof Player) {
            Player player = (Player) source.getEntity();
            if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.EDIT_VEHICLE)) {
                this.setDead();

                if (!player.getAbilities().instabuild) {
                    this.spawnAtLocation(this.getVehicleItem(), 0.5F);
                }
            }
        }
        return true;
    }

    protected abstract ItemStack getVehicleItem();

    /**
     * 1.12 applyEntityCollision (called by entities colliding with this vehicle; 1.20 push(Entity))
     */
    @Override
    public void push(Entity entity) {
        this.applyEntityCollision(entity);
    }

    public void applyEntityCollision(Entity entity) {
        if (!this.level().isClientSide) {
            if (entity != this.getFirstPassenger() && (entity instanceof LivingEntity)) {
                double dxz = this.getMotionX() * this.getMotionX() + this.getMotionZ() * this.getMotionZ();
                if (dxz > 0.0D) {
                    VehicleConfig cfg = this.getResourceState().getResourceSet().getConfig();
                    float strength = (float) (dxz / cfg.getMaxSpeed(this.onGround()));
                    if (strength > 0.5F) {
                        entity.hurt(this.damageSources().thorns(this), strength);
                    }
                }
            }
        }
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void setRollAndSpeed(float speed, float roll) {
        //SpeedはDMで同期
        this.vehicleRoll = roll;
    }

    @Override
    public float getSpeed() {
        return this.entityData.get(SPEED);
    }

    @Override
    public void setSpeed(float par1) {
        this.entityData.set(SPEED, par1);
    }

    protected float getSpeed2() {
        return this.entityData.get(SPEED2);
    }

    protected void setSpeed2(float par1) {
        this.entityData.set(SPEED2, par1);
    }

    public boolean isOnGround() {
        return this.entityData.get(ON_GROUND) == 1;
    }

    /**
     * 1.12 EntityVehicle#setOnGround (synced flag; the name is the 1.20 physics setter)
     */
    protected void setOnGroundSync(boolean par1) {
        byte value = (byte) (par1 ? 1 : 0);
        this.entityData.set(ON_GROUND, value);
    }

    public float getAccelerationForward() {
        return this.entityData.get(MOV_FOR);
    }

    public void setAccelerationForward(float par1) {
        this.entityData.set(MOV_FOR, par1);
    }

    public float getAccelerationStrafe() {
        return this.entityData.get(MOV_STR);
    }

    public void setAccelerationStrafe(float par1) {
        this.entityData.set(MOV_STR, par1);
    }

    @Override
    public VehicleNGTO getNGTO() {
        if (this.vngto == null) {
            //ngto使わない場合はダミーが入る
            this.vngto = VehicleNGTO.readFromNBT(this.entityData.get(NGTO), false);
        }
        return this.vngto;
    }

    public void setNGTO(VehicleNGTO ngto) {
        if (ngto != null) {
            this.entityData.set(NGTO, ngto.writeToNBT());
        }
    }

    @Override
    public void updateResourceState() {
        super.updateResourceState();

        VehicleConfig cfg = this.getResourceState().getResourceSet().getConfig();
        this.setSize(cfg.getSize()[0], cfg.getSize()[1]);
    }
}
