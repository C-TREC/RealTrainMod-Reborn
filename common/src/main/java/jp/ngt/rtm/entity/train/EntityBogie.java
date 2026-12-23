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

import com.anatawa12.fixRtm.rtm.entity.train.EntityBogieKt;
import jp.apple.appleextended.rail.srbxpatch.FreeEndpointRailResolver;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.protection.Lockable;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMItem;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager.Ticket;
import jp.ngt.rtm.entity.train.util.BogieController.MotionState;
import jp.ngt.rtm.entity.train.util.BogieController.UpdateFlag;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.vehicle.VehicleTrackerEntry;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailSwitchCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.world.IChunkLoader;
import jp.ngt.rtm.world.RTMChunkManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.CrashReportCategory;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

public final class EntityBogie extends Entity implements Lockable, IChunkLoader {
    /** 1.12 new EntityDamageSource("train", train): data/rtm/damage_type/train.json (message id "train") */
    public static final ResourceKey<DamageType> DAMAGE_TRAIN = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(RTMCore.MODID, "train"));

    private Ticket ticket;
    private int prevChunkCoordX = Integer.MIN_VALUE;
    private int prevChunkCoordZ = Integer.MIN_VALUE;
    public static final EntityDataAccessor<Integer> TRAIN_ID = SynchedEntityData.<Integer>defineId(EntityBogie.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Byte> BOGIE_STATE = SynchedEntityData.<Byte>defineId(EntityBogie.class, EntityDataSerializers.BYTE);
    /**
     * true while the bogie is detached from its car's body (the car no longer moves it; it stays where it is). Always
     * false unless an add-on detaches it, see {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance}.
     */
    public static final EntityDataAccessor<Boolean> DETACHED = SynchedEntityData.<Boolean>defineId(EntityBogie.class, EntityDataSerializers.BOOLEAN);
    /** fastest push by entities per tick along the rail (blocks) */
    private static final double MAX_PUSH_PER_TICK = 0.04D;

    private EntityTrainBase parentTrain;
    public boolean isActivated = false;
    public float movingYaw;
    private boolean tracked;

    private TileEntityLargeRailCore currentRailObj;
    private RailMap currentRailMap;
    private final double[] posBuf = new double[3];
    private final float[] rotationBuf = new float[4];
    private int split = -1;
    private static final int SPLITS_PER_METER = 360;
    private int prevPosIndex;
    /** the last getRail found a rail whose core's chunk is not loaded yet (the train holds, see updateBogiePos) */
    private boolean railCoreLoading;
    private float jointDelay;
    private boolean reverbSound;
    private int jointIndex;
    private int existCount;

    public float rotationRoll;
    public float prevRotationRoll;

    @Environment(EnvType.CLIENT)
    private int carPosRotationInc;
    @Environment(EnvType.CLIENT)
    private float carYaw, carPitch, carRoll;
    /** the position target of {@link #lerpTo} and its remaining steps */
    private double detachedX, detachedY, detachedZ;
    private int detachedPosInc;
    /** the pushes of entities this tick (see {@link #push(double, double, double)}) */
    private double pushX, pushZ;

    /** 1.12 Entity#setSize (width, height) */
    private EntityDimensions legacySize;

    public EntityBogie(EntityType<? extends EntityBogie> type, Level world) {
        super(type, world);
        this.noCulling = true; // 1.12 ignoreFrustumCheck
        this.blocksBuilding = true; // 1.12 preventEntitySpawning
        this.setBogieSize(EntityTrainBase.TRAIN_WIDTH, EntityTrainBase.TRAIN_HEIGHT);
    }

    public EntityBogie(Level world) {
        this(RTMEntity.type(EntityBogie.class), world);
    }

    public EntityBogie(Level world, byte id, EntityTrainBase parent) {
        this(world);
        this.setBogieId(id);
        this.parentTrain = parent;
    }

    public void setBogieSize(float width, float height) {
        // 1.12 setSize
        if (this.legacySize == null || this.legacySize.width != width || this.legacySize.height != height) {
            this.legacySize = EntityDimensions.scalable(width, height);
            this.refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return this.legacySize != null ? this.legacySize : super.getDimensions(pose);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(TRAIN_ID, Integer.valueOf(0));
        this.entityData.define(BOGIE_STATE, Byte.valueOf((byte) 0));
        this.entityData.define(DETACHED, Boolean.FALSE);
    }

    /**
     * the bogie is detached from its car's body (see {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance})
     */
    public boolean isDetached() {
        return this.getEntityData().get(DETACHED);
    }

    /** used by BogieMaintenance / BogieController, see {@link #isDetached} */
    public void setDetached(boolean detached) {
        this.getEntityData().set(DETACHED, detached);
        this.pushX = this.pushZ = 0.0D;
        this.prevPosIndex = -1;
    }

    /**
     * this bogie now belongs to that car and slot (BogieMaintenance, when a bogie is attached to another car's slot)
     */
    public void rebind(EntityTrainBase train, int bogieId) {
        this.parentTrain = train;
        this.setTrain(train);
        this.setBogieId(bogieId);
        this.prevPosIndex = -1;
    }

    /**
     * moves the bogie along the rail under it by {@code distance} blocks (positive = the rail's own direction at the
     * bogie, {@link RailMap#getRailRotation}), onto the next rail past the end of this one. The bogie keeps its
     * orientation along the rail.
     *
     * @return false when there is no rail under the bogie or at the target (the bogie does not move)
     */
    public boolean moveAlongRail(double distance) {
        float railYaw = this.getRailYawHere();
        if (Float.isNaN(railYaw)) {
            return false;
        }
        double tx = this.getX() + (double) NGTMath.sin(railYaw) * distance;
        double tz = this.getZ() + (double) NGTMath.cos(railYaw) * distance;
        if (!this.resetRailObj(tx, this.getY(), tz)) {
            return false;
        }
        RailMap rm = this.currentRailMap;
        int index = rm.getNearlestPoint(this.split, tx, tz);
        double[] posZX = rm.getRailPos(this.split, index);
        double py = rm.getRailHeight(this.split, index) + this.getYOffset();
        float yawHere = NGTMath.wrapAngle(rm.getRailRotation(this.split, index));
        float yaw = fixBogieYaw(this.getYRot(), yawHere);
        float pitch = fixBogiePitch(rm.getRailPitch(this.split, index), yawHere, yaw);
        float cant = rm.getCant(this.split, index);
        if (Math.abs(NGTMath.wrapAngle(yawHere - yaw)) > 90.0F) {
            cant *= -1.0F;
        }
        this.placeAt(posZX[1], py, posZX[0], yaw, pitch);
        this.rotationRoll = cant;
        return true;
    }

    /** formation tool: the last rail lookup found a rail whose core is not loaded yet */
    public boolean isRailCoreLoading() {
        return this.railCoreLoading;
    }

    /**
     * the direction of the rail under the bogie (degrees, the RTM yaw of {@link RailMap#getRailRotation}), NaN without
     * a rail
     */
    public float getRailYawHere() {
        if (!this.resetRailObj(this.getX(), this.getY(), this.getZ())) {
            return Float.NaN;
        }
        int index = this.currentRailMap.getNearlestPoint(this.split, this.getX(), this.getZ());
        return NGTMath.wrapAngle(this.currentRailMap.getRailRotation(this.split, index));
    }

    /**
     * used by BogieMaintenance: places the bogie at a position / rotation (a detached bogie, or
     * a bogie being attached to its slot); the next movement searches the rail again
     */
    public void placeAt(double x, double y, double z, float yaw, float pitch) {
        this.setPos(x, y, z);
        this.setRotation(yaw, pitch);
        this.movingYaw = NGTMath.wrapAngle(yaw + (this.isFront() ? 0.0F : 180.0F));
        this.prevPosIndex = -1;
    }

    @Override
    public boolean isPushable() {
        // a detached bogie can be pushed along the rail by players (1.12 / attached: not pushable)
        return !this.isRemoved() && this.isDetached();
    }

    @Override
    public boolean shouldBeSaved() {
        return false; // 1.12 writeToNBTOptional false
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
    }

    @Override
    public boolean canCollideWith(Entity par1) {
        // 1.12 getCollisionBox(entity): null for EntityVehiclePart, the entity box otherwise
        return !(par1 instanceof jp.ngt.rtm.entity.train.parts.EntityVehiclePart) && super.canCollideWith(par1);
    }

    // 1.12 getCollisionBoundingBox() == null: 1.20 canBeCollidedWith() default false

    /**
     * 1.12 Entity#getYOffset
     */
    public double getYOffset() {
        return 0.0D;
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
    public boolean shouldRenderAtSqrDistance(double distance) {
        // 1.12 Entity#isInRangeToRenderDist, renderDistanceWeight 1.0 (bogies did not change it)
        double d0 = this.getBoundingBox().getSize();
        if (Double.isNaN(d0)) {
            d0 = 1.0D;
        }
        d0 = d0 * 64.0D * Entity.getViewScale();
        return distance < d0 * d0;
    }

    public MotionState updateBogiePos(float speed, float trainLength, EntityBogie frontBogie) {
        if (this.updateCollision()) {
            return MotionState.STOP;
        }

        this.movingYaw = NGTMath.wrapAngle(this.getYRot() + (this.isFront() ? 0.0F : 180.0F));

        double px = this.getX() + (double) NGTMath.sin(this.movingYaw) * (double) speed;
        double py = this.getY();
        double pz = this.getZ() + (double) NGTMath.cos(this.movingYaw) * (double) speed;

        if (!this.resetRailObj(px, py, pz)) {
            // the rail ahead has its core in a chunk not loaded yet: the train holds this tick (speed kept)
            // instead of making the server thread wait for that chunk; it goes on once the chunk has loaded
            return this.railCoreLoading ? MotionState.STOP : MotionState.FLY;
        }

        RailMap rm = this.currentRailMap;
        int pIndex = 0;
        if (frontBogie == null || this.prevPosIndex == -1) {
            pIndex = rm.getNearlestPoint(this.split, px, pz);
        } else {
            int indexInc = (int) ((Math.abs(speed) + 0.25F) * SPLITS_PER_METER);
            int indexNeg = this.prevPosIndex - indexInc;
            int indexPos = this.prevPosIndex + indexInc;
            int indexMin = (indexNeg < 0) ? 0 : indexNeg;
            int indexMax = (indexPos > this.split) ? this.split : indexPos;
            double[] fp = frontBogie.getPosBuf();
            double dif = Double.MAX_VALUE;
            double tlSq = trainLength * trainLength;
            for (int i = indexMin; i < indexMax; ++i) {
                double[] pxz = rm.getRailPos(this.split, i);
                double lenTemp = getDistanceSq(pxz[1], py, pxz[0], fp[0], fp[1], fp[2]);
                double difTemp = Math.abs(lenTemp - tlSq);
                if (difTemp < dif) {
                    dif = difTemp;
                    pIndex = i;
                }
            }
        }
        this.prevPosIndex = pIndex;

        double[] posZX = rm.getRailPos(this.split, pIndex);
        py = rm.getRailHeight(this.split, pIndex) + this.getYOffset();
        float railYaw = NGTMath.wrapAngle(rm.getRailRotation(this.split, pIndex));
        float movYaw = this.fixBogieYaw(this.movingYaw, railYaw);
        float yaw = this.fixBogieYaw(this.getYRot(), movYaw);
        float pitch = this.fixBogiePitch(rm.getRailPitch(this.split, pIndex), railYaw, yaw);
        float cant = rm.getCant(this.split, pIndex);
        if (Math.abs(NGTMath.wrapAngle(railYaw - yaw)) > 90.0F) {
            cant *= -1.0F;
        }

        if ((this.getX() == posZX[1]) && (this.getZ() == posZX[0])) {
            return MotionState.MOVE;
        }

        this.posBuf[0] = posZX[1];
        this.posBuf[1] = py;
        this.posBuf[2] = posZX[0];
        this.rotationBuf[0] = yaw;
        this.rotationBuf[1] = pitch;
        this.rotationBuf[2] = movYaw;
        this.rotationBuf[3] = cant;

        if (this.jointDelay > 0.0F) {
            this.jointDelay -= Math.abs(speed);
            if (this.jointDelay <= 0.0F) {
                this.playJointSound();
            }
        }

        return MotionState.MOVE;
    }

    private static double getDistanceSq(double x0, double y0, double z0, double x1, double y1, double z1) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        return dx * dx + dy * dy + dz * dz;
    }

    private boolean resetRailObj(double px, double py, double pz) {
        TileEntityLargeRailCore tileentitylargerailcore = this.getRail(px, py, pz);

        if (tileentitylargerailcore == null) {
            return false;
        } else {
            if (this.currentRailObj != tileentitylargerailcore) {
                TileEntityLargeRailCore previousRail = this.currentRailObj;

                RailMap railMap;
                if (tileentitylargerailcore instanceof TileEntityLargeRailSwitchCore) {
                    TileEntityLargeRailSwitchCore tileentitylargerailswitchcore = (TileEntityLargeRailSwitchCore) tileentitylargerailcore;
                    railMap = tileentitylargerailswitchcore.getSwitch().getNearestPoint(this).getActiveRailMap(this.level());
                } else {
                    railMap = tileentitylargerailcore.getRailMap(this);
                }
                this.currentRailObj = tileentitylargerailcore;
                this.currentRailMap = railMap;
                this.split = (int) (this.currentRailMap.getLength() * SPLITS_PER_METER);
                this.prevPosIndex = -1;
                boolean sameLogicalRail = previousRail != null
                        && previousRail.isSameLogicalRail(tileentitylargerailcore);
                if (!sameLogicalRail) {
                    this.onChangeRail(tileentitylargerailcore);
                } else {
                    this.reverbSound = tileentitylargerailcore.isReberbSound();
                }
            }

            return true;
        }
    }

    private TileEntityLargeRailCore getRail(double px, double py, double pz) {
        this.railCoreLoading = false;
        Object resolved = FreeEndpointRailResolver.resolve(this, px, py, pz);
        if (resolved != null) {
            return (TileEntityLargeRailCore) resolved;
        }

        // 1.12 searched down to y = 0, the bottom of the world; 1.20 worlds start at getMinBuildHeight()
        TileEntityLargeRailBase railObj = TileEntityLargeRailBase.getRailFromCoordinates(this.level(), px, py + 2.0D, pz, this.level().getMinBuildHeight());
        if (railObj != null) {
            if (!railObj.requestCore()) {
                this.railCoreLoading = true; // see updateBogiePos
                return null;
            }
            TileEntityLargeRailCore coreObj = railObj.getRailCore();
            if (coreObj != null) {
                return coreObj;
            }
        }
        return null;
    }

    protected void onChangeRail(TileEntityLargeRailCore newRail) {
        this.reverbSound = newRail.isReberbSound();
        EntityTrainBase train = this.getTrain();
        if (train != null) {
            TrainConfig trainconfig = train.getResourceState().getResourceSet().getConfig();
            if (!trainconfig.muteJointSound) {
                this.jointIndex = 0;
                this.playJointSound();
            }
        }
    }

    protected boolean reverseJointArray() {
        boolean b0 = this.getTrain().getTrainDirection() == 0;
        boolean b1 = this.getBogieId() == 0;
        return b0 ^ b1;
    }

    protected void playJointSound() {
        EntityTrainBase entitytrainbase = this.getTrain();
        TrainConfig trainconfig = entitytrainbase.getResourceState().getResourceSet().getConfig();
        if (!trainconfig.muteJointSound) {
            float f = Math.abs(entitytrainbase.getSpeed()) / trainconfig.maxSpeed[Math.min(4, trainconfig.maxSpeed.length - 1)] * 0.5F + 1.0F;
            // KaizPatchX behavior: sound_Joint / sound_JointReverb, used only when both are
            // set (KaizPatchX EntityBogie.java:342-349)
            String s;
            if (trainconfig.sound_Joint != null && trainconfig.sound_JointReverb != null) {
                s = this.reverbSound ? trainconfig.sound_JointReverb : trainconfig.sound_Joint;
            } else {
                s = this.reverbSound ? "rtm:sounds/train/joint_reverb.ogg" : "rtm:sounds/train/joint.ogg";
            }
            RTMCore.proxy.playSound(this, s, 4.0F, f);

            int i = trainconfig.jointDelay[this.getBogieId()].length;
            if (this.jointIndex < i - 1) {
                int j = this.reverseJointArray() ? i - this.jointIndex - 1 : this.jointIndex;
                ++this.jointIndex;
                int k = this.reverseJointArray() ? i - this.jointIndex - 1 : this.jointIndex;
                float fcur = trainconfig.jointDelay[this.getBogieId()][j];
                float fnex = trainconfig.jointDelay[this.getBogieId()][k];
                this.jointDelay = Math.abs(fnex - fcur);
            }
        }
    }

    public double[] getPosBuf() {
        return this.posBuf;
    }

    /**
     * 1.12 Entity#setRotation: yaw % 360, pitch % 360
     */
    private void setRotation(float yaw, float pitch) {
        this.setYRot(yaw % 360.0F);
        this.setXRot(pitch % 360.0F);
    }

    public void moveBogie(EntityTrainBase train, double x, double y, double z, UpdateFlag flag) {
        this.setPos(x, y, z);
        switch (flag) {
            case ALL:
                this.setRotation(this.rotationBuf[0], this.rotationBuf[1]);
                this.movingYaw = this.rotationBuf[2];
                this.rotationRoll = this.rotationBuf[3];
                break;
            case YAW:
                float movYaw = this.fixBogieYaw(this.movingYaw, train.getYRot());
                float yaw = this.fixBogieYaw(this.getYRot(), movYaw);
                this.setYRot(yaw % 360.0F);
                this.movingYaw = movYaw;
                break;
            case NONE:
                break;
        }
    }

    @Override
    public void tick() {
        this.onUpdate();
    }

    /**
     * 1.12 Entity#onUpdate (bogies are moved by their train: {@link #onBogieUpdate})
     */
    public final void onUpdate() {
        // a bogie still here while its car is unloaded leaves too (see leaveWithCar)
        if (!this.level().isClientSide && this.parentTrain != null && this.parentTrain.isRemoved()
                && (this.parentTrain.getRemovalReason() == RemovalReason.UNLOADED_TO_CHUNK || this.parentTrain.getRemovalReason() == RemovalReason.UNLOADED_WITH_PLAYER)) {
            this.leaveWithCar();
            return;
        }
        if (!this.level().isClientSide && !this.tracked) {
            this.tracked = VehicleTrackerEntry.trackingVehicle(this);
        }

        if (!this.level().isClientSide) {
            this.updateChunks();
            if (this.currentRailObj != null) {
                this.currentRailObj.colliding = true;
            } else {
                this.resetRailObj(this.getX(), this.getY(), this.getZ());
            }
            if (this.pushX != 0.0D || this.pushZ != 0.0D) {
                this.applyPush();
            }
        }

        ++this.existCount;
        if (this.existCount > 100 && this.getTrain() == null) {
            if (!this.level().isClientSide) {
                this.setDead();
            }
        }
    }

    /** the pushes of this tick, along the rail, at most MAX_PUSH_PER_TICK */
    private void applyPush() {
        double px = this.pushX, pz = this.pushZ;
        this.pushX = this.pushZ = 0.0D;
        if (!this.isDetached()) {
            return;
        }
        float railYaw = this.getRailYawHere();
        if (Float.isNaN(railYaw)) {
            return;
        }
        double along = px * NGTMath.sin(railYaw) + pz * NGTMath.cos(railYaw);
        along = Math.max(-MAX_PUSH_PER_TICK, Math.min(MAX_PUSH_PER_TICK, along));
        if (Math.abs(along) > 1.0E-4D) {
            this.moveAlongRail(along);
        }
    }

    public void onBogieUpdate() {
        super.tick(); // 1.12 super.onUpdate() = onEntityUpdate
        this.prevRotationRoll = this.rotationRoll;

        if (this.level().isClientSide) {
            this.updatePosAndRotationClient();

            if (this.level().hasChunkAt(this.blockPosition())) {
                this.checkInsideBlocks(); // 1.12 doBlockCollisions
            }
        }
    }

    /**
     * leaves the level because its car was unloaded (EntityTrainBase#bogiesLeaveWithCar); the car makes new ones when
     * it is loaded again
     */
    public void leaveWithCar() {
        if (this.level().isClientSide || this.isRemoved()) {
            return;
        }
        this.releaseTicket();
        super.remove(RemovalReason.UNLOADED_TO_CHUNK);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED) {
            this.setDead();
        } else {
            super.remove(reason);
        }
    }

    /**
     * 1.12 Entity#setDead (a bogie only dies after 100 ticks, see existCount)
     */
    public void setDead() {
        if (!this.level().isClientSide) {
            this.releaseTicket();
        }
        boolean flag = this.level().isClientSide && this.getTrain() != null && this.getTrain().getVehicleState(TrainState.TrainStateType.ChunkLoader) > 0;
        if (this.existCount > 100 && !flag || (this.level().isClientSide && this.getTrain() == null)) {
            super.remove(RemovalReason.KILLED);
        }
    }

    @Environment(EnvType.CLIENT)
    protected void updatePosAndRotationClient() {
        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();

        if (this.carPosRotationInc > 0) {
            float d0 = 1.0F / (float) this.carPosRotationInc;
            this.setYRot(this.getYRot() + NGTMath.wrapAngle((float) (this.carYaw - (double) this.getYRot())) * d0);
            this.setXRot((float) (this.getXRot() + (this.carPitch - (double) this.getXRot()) * d0));
            this.rotationRoll += (this.carRoll - (double) this.rotationRoll) * d0;
            --this.carPosRotationInc;
        }

        EntityTrainBase train = this.getTrain();
        if (this.isDetached()) {
            // a detached bogie does not follow its car; its own position from the server (lerpTo)
            if (this.detachedPosInc > 0) {
                double d = 1.0D / (double) this.detachedPosInc;
                this.setPos(this.getX() + (this.detachedX - this.getX()) * d, this.getY() + (this.detachedY - this.getY()) * d,
                        this.getZ() + (this.detachedZ - this.getZ()) * d);
                --this.detachedPosInc;
            }
        } else if (train != null) {
            float[][] pos = train.getResourceState().getResourceSet().getConfig().getBogiePos();
            int bogieIndex = this.getBogieId();
            Vec3 v31 = PooledVec3.create(pos[bogieIndex][0], pos[bogieIndex][1], pos[bogieIndex][2]);
            v31 = v31.rotateAroundX(train.getXRot());
            v31 = v31.rotateAroundY(train.getYRot());
            double newX = train.getX() + v31.getX();
            double newY = train.getY() + v31.getY();
            double newZ = train.getZ() + v31.getZ();
            this.setPos(newX, newY, newZ);
        }

        this.setRotation(this.getYRot(), this.getXRot());
        this.setPos(this.getX(), this.getY(), this.getZ());
    }

    @Override
    public boolean hurt(DamageSource par1, float par2) {
        return this.attackEntityFrom(par1, par2);
    }

    /**
     * 1.12 Entity#attackEntityFrom
     */
    public boolean attackEntityFrom(DamageSource par1, float par2) {
        if (this.getTrain() != null && !this.getTrain().isRemoved()) {
            return this.getTrain().attackEntityFrom(par1, par2);
        } else {
            this.setDead();
            return true;
        }
    }

    private boolean updateCollision() {
        double range = this.getBbWidth() * 2.0F;
        List<Entity> list = this.level().getEntities(this,
                new AABB(
                        this.getX() - range, this.getY() - EntityTrainBase.TRAIN_HEIGHT, this.getZ() - range,
                        this.getX() + range, this.getY() + EntityTrainBase.TRAIN_HEIGHT, this.getZ() + range));
        return this.collideWithEntities(list);
    }

    private boolean collideWithEntities(List<Entity> list) {
        EntityTrainBase train = this.getTrain();
        EntityBogie nearestBogie = null;
        double distanceSq = Double.MAX_VALUE;

        for (Entity entity : list) {
            if (entity instanceof EntityBogie) {
                if (this.collideWithBogie((EntityBogie) entity)) {
                    double d0 = this.distanceToSqr(entity);
                    if (d0 < distanceSq) {
                        nearestBogie = (EntityBogie) entity;
                        distanceSq = d0;
                    }
                }
            } else if (isBumpingPost(entity)) {
                this.collideWithBumpingPost(entity);
            } else if (entity instanceof LivingEntity) {
                this.collideWithLiving((LivingEntity) entity);
            }
        }

        if (nearestBogie != null) {
            this.connectBogie(nearestBogie);
            return true;
        }

        return false;
    }

    private static boolean isBumpingPost(Entity entity) {
        return entity instanceof jp.ngt.rtm.entity.EntityBumpingPost;
    }

    private boolean collideWithBogie(EntityBogie bogie) {
        EntityTrainBase train = this.getTrain();
        EntityTrainBase train2 = bogie.getTrain();

        if (this.isDetached() || bogie.isDetached()) {
            // a detached bogie neither couples nor bumps (it is not part of a running car)
            return false;
        }
        if (train2 != null && !train.equals(train2)) {
            if (train.getFormation() != null && train.getFormation().containBogie(bogie)) {
                return false;
            }
            if (!train.inConnectableRange(train2)) {
                return false;
            }
            ;

            RailMap rm0 = TileEntityLargeRailBase.getRailMapFromCoordinates(this.level(), this, this.getX(), this.getY(), this.getZ());
            RailMap rm1 = TileEntityLargeRailBase.getRailMapFromCoordinates(this.level(), bogie, bogie.getX(), bogie.getY(), bogie.getZ());
            if (!(rm0 != null && rm0.canConnect(rm1))) {
                return false;
            }

            if (this.isActivated || bogie.isActivated) {
                return true;
            }

            float speed0 = train.getSpeed();
            float speed1 = train2.getSpeed();
            boolean b0 = train.getTrainDirection() == this.getBogieId();
            boolean b1 = train2.getTrainDirection() == bogie.getBogieId();

            float sp0 = b0 ? speed0 : -speed0;
            float sp1 = b1 ? -speed1 : speed1;
            if (sp0 - sp1 >= 0.0F) {
                train2.setSpeed(b0 ^ b1 ? speed0 : -speed0);
                train.setSpeed(b0 ^ b1 ? speed1 : -speed1);
            }
        }

        return false;
    }

    private void connectBogie(EntityBogie bogie) {
        this.getTrain().connectTrain(this, bogie);
        this.isActivated = false;
        bogie.isActivated = false;
    }

    private boolean collideWithBumpingPost(Entity entity) {
        EntityTrainBase train = this.getTrain();
        double dis = NGTMath.pow((EntityTrainBase.TRAIN_WIDTH / 2.0F) + 0.375F, 2);
        double dsq = this.distanceToSqr(entity);
        if (train.getTrainDirection() == this.getBogieId() && dsq <= dis) {
            train.stopTrain(true);
        }
        return false;
    }

    private boolean collideWithLiving(LivingEntity entity) {
        EntityTrainBase train = this.getTrain();

        if (!entity.equals(train.getFirstPassenger()) && !entity.isPassenger()) {
            float speed = train.getSpeed();
            double dis = NGTMath.pow((this.getBbWidth() / 2.0F) + 0.375F, 2);

            if (speed > 0.0F && this.distanceToSqr(entity) < dis) {
                double d2 = entity.getX() - this.getX();
                double d3 = entity.getZ() - this.getZ();
                double d4 = (d2 * d2 + d3 * d3);
                entity.push(d2 / d4 * 10.0D, 0.3D, d3 / d4 * 10.0D); // 1.12 addVelocity
                DamageSource dmgSource = new DamageSource(
                        this.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TRAIN), train);
                float damage = speed * 7.2F;
                entity.hurt(dmgSource, damage);
            }
        }

        return false;
    }

    /**
     * 1.12 setPositionAndRotationDirect: only the rotation is interpolated, the position follows the train
     */
    @Override
    public void lerpTo(double par1, double par3, double par5, float par7, float par8, int par9, boolean teleport) {
        if (this.level().isClientSide) {
            this.carPosRotationInc = par9;
            this.carYaw = par7;
            this.carPitch = par8;
            // the position, used by a detached bogie (which does not follow its car)
            this.detachedX = par1;
            this.detachedY = par3;
            this.detachedZ = par5;
            this.detachedPosInc = par9;
        }
    }

    @Environment(EnvType.CLIENT)
    public void setRoll(float par1) {
        this.carRoll = par1;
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
        // 1.12 addVelocity is empty. A detached bogie collects the pushes of this tick (server), moved
        // along the rail in onUpdate
        if (!this.level().isClientSide && this.isDetached()) {
            this.pushX += par1;
            this.pushZ += par5;
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        // add-on interaction handlers first (none registered: unchanged)
        InteractionResult hooked = tw.com.c_trec.rtmr.api.train.TrainEvents.fireInteract(player, hand, this.getTrain(), this);
        if (hooked != InteractionResult.PASS) {
            return hooked;
        }
        // 1.12 processInitialInteract true: handled (no arm swing) -> CONSUME
        return this.processInitialInteract(player, hand) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /**
     * 1.12 Entity#processInitialInteract
     */
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        if (this.isDetached()) {
            // a detached bogie is no longer part of its car's body - a click is not
            // forwarded to the car (no driver seat, coupling, model GUI); add-ons handle it in TrainEvents#onInteract.
            // Without an add-on no bogie is ever detached: unchanged.
            return true;
        }
        if (this.getTrain() != null) {
            if (player.isShiftKeyDown()) {
                if (player.level().isClientSide) {
                    tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectEntityModel,
                            player.level(), this.getTrain().getId(), 0, 0);
                }
                return true;
            }
            if (player.level().isClientSide)
                return true;
            if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.DRIVE_TRAIN)) {
                return this.getTrain().interactTrain(this, player);
            }
        } else if (player.getInventory().getSelected() != null && player.getInventory().getSelected().getItem() == RTMItem.paddle) {
            return true;
        }
        return true;
    }

    public void setTrain(EntityTrainBase train) {
        this.getEntityData().set(TRAIN_ID, Integer.valueOf(train.getId()));
    }

    public EntityTrainBase getTrain() {
        if (this.parentTrain != null && this.level().isClientSide && this.parentTrain.getId() != this.getEntityData().get(TRAIN_ID)) {
            // on the client, a bogie that BogieMaintenance attached to another car
            this.parentTrain = null;
        }
        if (this.parentTrain == null || isDead(this.parentTrain)) {
            int id = this.getEntityData().get(TRAIN_ID);
            Entity entity = this.level().getEntity(id);
            if (entity instanceof EntityTrainBase) {
                this.parentTrain = (EntityTrainBase) entity;
            }

            if (this.parentTrain == null || isDead(this.parentTrain)) {
                return null;
            }
        }
        return this.parentTrain;
    }

    /**
     * 1.12 Entity#isDead: a car that left the level with its chunk (UNLOADED_*) was not dead in 1.12 and stays the
     * train of its bogies (its formation keeps moving it, as in 1.12; with isRemoved() the bogies of an unloaded car of
     * a running formation had no train: "Ticking entity" NPE in collideWithBogie)
     */
    private static boolean isDead(Entity entity) {
        Entity.RemovalReason reason = entity.getRemovalReason();
        return reason != null && reason != Entity.RemovalReason.UNLOADED_TO_CHUNK && reason != Entity.RemovalReason.UNLOADED_WITH_PLAYER;
    }

    private byte getBogieState() {
        return this.getEntityData().get(BOGIE_STATE);
    }

    private void setBogieState(int par1) {
        this.getEntityData().set(BOGIE_STATE, Byte.valueOf((byte) par1));
    }

    public boolean isFront() {
        int state = this.getBogieState();
        return (state >> 4) == 1;
    }

    public void setFront(boolean par1) {
        int i = par1 ? 1 : 0;
        int state = this.getBogieState();
        state = (state & 0x0F) | (i << 4);
        this.setBogieState(state);
    }

    public byte getBogieId() {
        int state = this.getBogieState();
        return (byte) ((state & 0x0F) - 1);
    }

    public void setBogieId(int par1) {
        int state = this.getBogieState();
        state = (state & 0xF0) | (par1 + 1);
        this.setBogieState(state);
    }

    public static float fixBogieYaw(float yaw1, float yaw2) {
        float f0 = Math.abs(yaw1 - yaw2);
        f0 = f0 > 180.0F ? 360.0F - f0 : f0;
        return NGTMath.wrapAngle(f0 > 90.0F ? yaw2 + 180.0F : yaw2);
    }

    public static float fixBogiePitch(float railPitch, float railYaw, float bogieYaw) {
        float f0 = Math.abs(bogieYaw - railYaw);
        return NGTMath.wrapAngle(f0 > 45.0F ? -railPitch : railPitch);
    }

    @Override
    public Object getTarget(Level world, int x, int y, int z) {
        return this.getTrain();
    }

    @Override
    public boolean lock(Player player, String code) {
        return true;
    }

    @Override
    public boolean unlock(Player player, String code) {
        return true;
    }

    @Override
    public int getProhibitedAction() {
        return 1;
    }

    /**
     * 1.12 Forge Entity#onRemovedFromWorld on the client
     */
    @Override
    public void onClientRemoval() {
        super.onClientRemoval();
        EntityBogieKt.onRemovedFromWorld(this);
    }

    @Override
    public void fillCrashReportCategory(CrashReportCategory category) {
        super.fillCrashReportCategory(category);
        EntityBogieKt.addEntityCrashInfo(this, category);
    }

    private void updateChunks() {
        if (!this.level().isClientSide) {
            int chunkCoordX = this.chunkPosition().x;
            int chunkCoordZ = this.chunkPosition().z;
            if (this.isChunkLoaderEnable()) {
                if (this.ticket == null || chunkCoordX != this.prevChunkCoordX || chunkCoordZ != this.prevChunkCoordZ) {
                    this.forceChunkLoading();
                }
            } else {
                this.releaseTicket();
            }

            this.prevChunkCoordX = chunkCoordX;
            this.prevChunkCoordZ = chunkCoordZ;
        }
    }

    @Override
    public boolean isChunkLoaderEnable() {
        EntityTrainBase train = this.getTrain();
        return !this.isRemoved() && train != null && train.isChunkLoaderEnable();
    }

    @Override
    public void setChunkTicket(Ticket par1) {
        if (this.ticket != par1) {
            this.releaseTicket();
        }
        this.ticket = par1;
    }

    @Override
    public void forceChunkLoading() {
        this.forceChunkLoading(this.chunkPosition().x, this.chunkPosition().z);
    }

    @Override
    public void forceChunkLoading(int x, int z) {
        if (!this.level().isClientSide) {
            if (this.ticket == null) {
                this.ticket = RTMChunkManager.INSTANCE.getNewTicket(this.level(), ForgeChunkManager.Type.ENTITY);
                if (this.ticket != null) {
                    this.ticket.bindEntity(this);
                }
            }

            if (this.ticket != null) {
                ForgeChunkManager.forceChunk(this.ticket, new ChunkPos(x, z));
            }
        }
    }

    private void releaseTicket() {
        if (this.ticket != null) {
            ForgeChunkManager.releaseTicket(this.ticket);
            this.ticket = null;
        }
    }

    /**
     * 現在このボギーが乗っているレールのコア。
     * まだレールに乗っていない場合は null。
     */
    public TileEntityLargeRailCore getCurrentRailObj() {
        return this.currentRailObj;
    }

    /** read by FreeEndpointRailResolver (1.12: reflection on the private field) */
    public RailMap getCurrentRailMap() {
        return this.currentRailMap;
    }

    /** read by FreeEndpointRailResolver (1.12: reflection on the private field) */
    public int getSplit() {
        return this.split;
    }

    /** read by FreeEndpointRailResolver (1.12: reflection on the private field) */
    public int getPrevPosIndex() {
        return this.prevPosIndex;
    }
}
