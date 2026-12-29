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

import com.anatawa12.fixRtm.rtm.entity.vehicle.EntityVehicleBaseKt;
import jp.ngt.ngtlib.entity.EntityCustom;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.network.PacketNBT;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.parts.EntityFloor;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.ScriptExecuter;
import jp.ngt.rtm.modelpack.cfg.VehicleBaseConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.network.PacketNotice;
import jp.ngt.rtm.network.PacketSetTrainState;
import jp.ngt.rtm.network.PacketVehicleMovement;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.CrashReportCategory;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import tw.com.c_trec.rtmr.render.AnimSmoothing;
import tw.com.c_trec.rtmr.train.DriverHeight;
import tw.com.c_trec.rtmr.train.DriverHeights;

public abstract class EntityVehicleBase<T extends ModelSetVehicleBase> extends EntityCustom implements IResourceSelector {

    public static final int MAX_SEAT_ROTATION = 45;
    public static final int MAX_DOOR_MOVE = 60;
    public static final int MAX_PANTOGRAPH_MOVE = 40;
    public static final float TO_ANGULAR_VELOCITY = (float) (360.0D / Math.PI);
    private static final int RENDER_DELAY_TICKS = 6;
    private static final double DEFAULT_PER_TICK_ALPHA = 0.06D;
    /** 1.12 Entity#renderDistanceWeight set by setRenderDistanceWeight(16.0D) on the client */
    private static final double RENDER_DISTANCE_WEIGHT = 16.0D;
    /** a floor this near to the place of a slot is the floor of that slot: the offsets in it are rounded */
    private static final double FLOOR_TOLERANCE = 1.0E-3D;

    protected int renderDelayTicks = RENDER_DELAY_TICKS;
    protected double perTickAlpha = DEFAULT_PER_TICK_ALPHA;
    /** the positions of the last ticks (tw.com.c_trec.rtmr.train.VehicleInteractReach) */
    public final tw.com.c_trec.rtmr.train.VehicleTrail positionTrail = new tw.com.c_trec.rtmr.train.VehicleTrail();

    private ResourceState<T> state = new ResourceState<>(this.getSubType(), this);
    private ScriptExecuter executer = new ScriptExecuter();

    protected List<EntityFloor> vehicleFloors = new ArrayList<>();
    protected final IUpdateVehicle soundUpdater;
    /** client: the model the sounds were last reset for (updateResourceState) */
    private String soundModelName;

    private boolean floorLoaded;
    /** a slot may be without its floor, or have two: a player who leaves takes his seat along and brings it back */
    private boolean floorsUnchecked;
    /**
     * TrainTrackerEntryを生成したかどうか
     */
    private boolean tracked;
    private LivingEntity rider;

    public float rotationRoll;
    public float prevRotationRoll;

    @Environment(EnvType.CLIENT)
    public int seatRotation;
    @Environment(EnvType.CLIENT)
    public int rollsignAnimation;
    @Environment(EnvType.CLIENT)
    public int rollsignV;

    @Environment(EnvType.CLIENT)
    public int doorMoveL, doorMoveR;
    /** tw.com.c_trec.rtmr.render.VehicleRenderCache's records of this vehicle; client render thread only */
    public Object renderCache;
    /**
     * formation tool, client: a car of a formation screen's preview, never in the level. Its DataMap
     * stays local (no packets), it makes no sounds, it is drawn with a fixed light and without the replay cache.
     */
    public boolean rtmrPreview;

    /** formation tool, client: one animation tick of a preview car (doors, pantographs, rollsign) */
    @Environment(EnvType.CLIENT)
    public void rtmrPreviewTick() {
        this.prevRotationRoll = this.rotationRoll;
        ++this.tickCount;
        this.captureAnimationPrev();
        this.updateAnimation();
    }
    /**
     * the animation values of the previous tick (captureAnimationPrev, before updateAnimation advances them); the
     * getters below interpolate between these and the current ones while the level renders
     * (tw.com.c_trec.rtmr.render.AnimSmoothing)
     */
    private int prevDoorMoveL, prevDoorMoveR, prevPantographF, prevPantographB, prevSeatRotation, prevRollsignAnimation;
    private float prevWheelRotationR, prevWheelRotationL;
    @Environment(EnvType.CLIENT)
    public int pantograph_F, pantograph_B;
    /**
     * an add-on's smooth pantograph movement per pantograph (front, back), RTM's scale
     * 0 = raised .. 1 = lowered. NaN (always, unless an add-on sets it) = RTM's own integer steps. When set, the renderer
     * draws it interpolated between ticks and pantograph_F / _B follow it (rounded) for scripts that read them.
     */
    public final float[] pantographSmooth = {Float.NaN, Float.NaN}, pantographSmoothPrev = {Float.NaN, Float.NaN};
    /**
     * the pantograph target the last animation tick worked out (RTM's wire or an add-on's, the nearer; 0 = raised .. 1
     * = lowered), NaN = no wire over it. Only kept while an add-on provides wires.
     */
    public final float[] pantographTarget = {Float.NaN, Float.NaN};
    @Environment(EnvType.CLIENT)
    public float wheelRotationR, wheelRotationL;

    @Environment(EnvType.CLIENT)
    protected int vehiclePosRotationInc;
    @Environment(EnvType.CLIENT)
    protected double vehicleX, vehicleY, vehicleZ;
    @Environment(EnvType.CLIENT)
    protected float vehicleYaw, vehiclePitch, vehicleRoll;

    private static class Snapshot {
        final long tick;
        final double x, y, z;
        final float yaw, pitch, roll;

        Snapshot(long tick, double x, double y, double z, float yaw, float pitch, float roll) {
            this.tick = tick;
            this.x = x; this.y = y; this.z = z;
            this.yaw = yaw; this.pitch = pitch; this.roll = roll;
        }
    }

    private final ArrayDeque<Snapshot> snapshotBuffer = new ArrayDeque<>();
    private double targetOffset = Double.NaN;
    private double smoothedOffset = Double.NaN;

    public EntityVehicleBase(EntityType<?> type, Level world) {
        super(type, world);
        this.noCulling = true; // 1.12 ignoreFrustumCheck
        this.blocksBuilding = true; // 1.12 preventEntitySpawning
        this.soundUpdater = world != null ? RTMCore.proxy.getSoundUpdater(this) : null;

        // 1.12 added a WeatherEffectDummy on the client so the vehicle rendered even when its chunk was not rendered
        // (weather effects bypassed the chunk check): noCulling + shouldRenderAtSqrDistance cover the frustum / distance
        // part, mixin.client.VehicleChunkRenderMixin the compiled-section check.

        for (TrainStateType type0 : TrainStateType.values()) {
            this.setVehicleState(type0, type0.min);
        }
    }

    @Override
    protected void defineSynchedData() {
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
        nbt.put("State", this.getResourceState().writeToNBT());
    }

    protected void readEntityFromNBT(CompoundTag nbt) {
        this.getResourceState().readFromNBT(nbt.getCompound("State"));

        if (this.level() != null && this.level().isClientSide) {
            this.updateResourceState();
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        // 1.12 Entity#isInRangeToRenderDist with renderDistanceWeight 16 (1.20: times the entity distance setting)
        double d0 = this.getBoundingBox().getSize();
        if (Double.isNaN(d0)) {
            d0 = 1.0D;
        }
        d0 = d0 * 64.0D * RENDER_DISTANCE_WEIGHT * Entity.getViewScale();
        return distance < d0 * d0;
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved(); // 1.12 canBeCollidedWith
    }

    @Override
    public boolean canBeCollidedWith() {
        return false; // 1.12 getCollisionBoundingBox() == null
    }

    @Override
    public boolean canCollideWith(Entity entity) {
        return false; // 1.12 getCollisionBox(entity) == null
    }

    @Override
    protected Entity.MovementEmission getMovementEmission() {
        return Entity.MovementEmission.NONE; // 1.12 canTriggerWalking false
    }

    @Override
    public boolean isPushable() {
        return false; // 1.12 canBePushed
    }

    @Override
    public void syncData() {
        boolean hasFloors = this.floorLoaded;
        this.updateResourceState();
        // only one more player who needs the state: the seats stay, with who sits on them
        this.floorLoaded = hasFloors;
        this.floorsUnchecked = hasFloors;
    }

    public void setFloor(EntityFloor par1) {

        this.vehicleFloors.add(par1);
        this.floorsUnchecked = this.floorLoaded;
    }

    @Override
    public void setDead() {
        // the players tracking this vehicle, taken before super.setDead() removes it from the tracker
        java.util.Collection<net.minecraft.server.level.ServerPlayer> trackers = this.level().isClientSide
                ? java.util.List.of() : java.util.List.copyOf(tw.com.c_trec.rtmr.platform.RtmPlatform.trackingPlayers(this));
        super.setDead();

        if (this.level().isClientSide) {
            ;
        } else {
            for (EntityFloor floor : this.vehicleFloors) {
                if (floor != null) {
                    floor.setDead();
                }
            }


            PacketVehicleMovement delete = new PacketVehicleMovement(this, true);
            for (net.minecraft.server.level.ServerPlayer p : trackers) {
                RTMCore.NETWORK_WRAPPER.sendTo(delete, p); // 1.12 sendToAll (clients without the entity only logged it)
            }
        }
    }

    @Override
    public final void onUpdate() {
        this.onVehicleUpdate();
    }

    /**
     * Entity.onUpdate()を上書き
     */
    public double lastTickPosXPublic, lastTickPosYPublic, lastTickPosZPublic;

    protected void onVehicleUpdate() {
        super.onUpdate();

        this.prevRotationRoll = this.rotationRoll;

        if (this.level().isClientSide) {
            if (this.tickCount == (60 + (this.getId() % 20))) {
                String currentModel = this.getResourceState().getResourceName();
                String defaultModel = this.getSubType().defaultName;
                if (currentModel.equals(defaultModel)) {
                    RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, "requestSync", this));
                }
            }
            if (this.soundUpdater != null) {
                this.soundUpdater.update();
            }

            this.captureAnimationPrev();
            this.updateAnimation();
            this.updatePosAndRotationClient();
        } else {
            if (!this.tracked) {
                this.tracked = VehicleTrackerEntry.trackingVehicle(this);
            }

            if (!this.floorLoaded) {
                this.setupFloors();
                this.floorsUnchecked = false;
            } else if (this.floorsUnchecked) {
                this.floorsUnchecked = !this.addMissingFloors();
            }

            Entity passenger = this.getFirstPassenger();
            if (passenger != null) {
                if (this.rider == null && passenger instanceof LivingEntity) {
                    this.rider = (LivingEntity) passenger;
                }
            } else if (this.rider != null) {

                this.rider = null;
            }

            this.executer.execScript(this);

            this.updateBlockCollisionState();
            this.updateEntityCollisionState();

            this.updateFallState();
            this.updateMovement();
            // where this vehicle was, for the interaction reach of players the client draws it behind
            this.positionTrail.record(this.getX(), this.getY(), this.getZ());
        }
    }

    /** how many ticks behind the server a client draws this vehicle (updatePosAndRotationClient) */
    public int getRenderDelayTicks() {
        return this.renderDelayTicks;
    }

    /**
     * (Server Only)
     */
    protected void updateBlockCollisionState() {
    }

    /**
     * (Server Only)
     */
    protected void updateEntityCollisionState() {
    }

    protected void updateFallState() {
        this.setMotionY(this.getMotionY() - 0.05D);
    }

    protected void updateMovement() {
        this.applyPhysicalEffect();
        this.move(MoverType.SELF, this.getDeltaMovement());
    }

    protected void applyPhysicalEffect() {
        this.setDeltaMovement(this.getMotionX() * 0.9900000095367432D, this.getMotionY() * 0.949999988079071D, this.getMotionZ() * 0.9900000095367432D);
    }

    @Environment(EnvType.CLIENT)
    protected void updatePosAndRotationClient() {
        if (this.snapshotBuffer.isEmpty() || Double.isNaN(this.smoothedOffset)) {
            return;
        }

        if (!Double.isNaN(this.targetOffset)) {
            this.smoothedOffset += (this.targetOffset - this.smoothedOffset) * this.perTickAlpha;
        }

        double renderTickD = (double) this.tickCount + this.smoothedOffset - this.renderDelayTicks;
        long renderTick = (long) Math.floor(renderTickD);

        Snapshot before = null;
        Snapshot after = null;
        Snapshot[] snapshots;
        synchronized (this.snapshotBuffer) {
            snapshots = this.snapshotBuffer.toArray(new Snapshot[0]);
        }

        for (Snapshot s : snapshots) {
            if (s.tick <= renderTick) {
                before = s;
            } else if (after == null) {
                after = s;
                break;
            }
        }

        double posX = this.getX(), posY = this.getY(), posZ = this.getZ();
        float rotationYaw = this.getYRot(), rotationPitch = this.getXRot();
        if (before != null && after != null && after.tick > before.tick) {
            float t = (float) ((renderTickD - before.tick) / (double) (after.tick - before.tick));
            t = Mth.clamp(t, 0.0F, 1.0F);

            posX = before.x + (after.x - before.x) * t;
            posY = before.y + (after.y - before.y) * t;
            posZ = before.z + (after.z - before.z) * t;
            rotationYaw = before.yaw + NGTMath.wrapAngle(after.yaw - before.yaw) * t;
            rotationPitch = before.pitch + (after.pitch - before.pitch) * t;
            this.rotationRoll = before.roll + (after.roll - before.roll) * t;
        } else if (before != null) {
            posX = before.x;
            posY = before.y;
            posZ = before.z;
            rotationYaw = before.yaw;
            rotationPitch = before.pitch;
            this.rotationRoll = before.roll;
        }

        this.setRotation(rotationYaw, rotationPitch);
        this.setPos(posX, posY, posZ);
    }

    /**
     * 1.12 Entity#setRotation(yaw, pitch): yaw % 360, pitch % 360
     */
    protected void setRotation(float yaw, float pitch) {
        this.setYRot(yaw % 360.0F);
        this.setXRot(pitch % 360.0F);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().size() <= 0; // 1.12 canFitPassenger
    }

    @Override
    public LivingEntity getControllingPassenger() {


        return null;
    }

    // 1.12 shouldRiderSit true: 1.20 default (Entity#shouldRiderSit)

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        this.removePassengerFromVehicle(passenger);
    }

    protected void removePassengerFromVehicle(Entity passenger) {
        this.fixRiderPosOnDismount(passenger, this);
    }

    /**
     * 1.12 EntityLivingBase#dismountEntity searched a free spot starting at the passenger position set by
     * {@link #fixRiderPosOnDismount}; the 1.20 equivalent is this hook, so the dismount keeps that position.
     * With RTMConfig#dismountInPlace a player in a train is not moved, so this is the seat (in-place dismount).
     */
    @Override
    public net.minecraft.world.phys.Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
    }

    /**
     * 降りたEntityがハマらないように位置修正する
     * <p>
     * a player getting off a train (driver seat: removePassengerFromVehicle; seat parts: EntityVehiclePart#onDismount)
     * stays where they sat when {@link jp.ngt.rtm.RTMConfig#dismountInPlace} is on (default): the train floor
     * (EntityFloor / model collision parts) holds them. If that spot is inside blocks the 1.12 placement beside the car
     * below is used. Off = 1.12 for players too. Mobs / NPCs (EntityAITravelByTrain) and other vehicles (cars, ships,
     * planes) always get the 1.12 placement.
     * Client side (1.12 also ran this on the client from removePassenger) a player in a train is left alone: the
     * server decides, with its own config value, and 1.20 sends the dismounted player's position right after the
     * passenger change (ServerEntity#sendChanges / ServerEntityMixin), so client and server end at the same spot.
     */
    public void fixRiderPosOnDismount(Entity passenger, Entity ridingEntity) {
        // unloaded with the vehicle: already saved and out of the level, and looking for a free spot would load the
        // chunk that is being unloaded again
        if (passenger.getRemovalReason() == RemovalReason.UNLOADED_TO_CHUNK) {
            return;
        }

        if (passenger instanceof Player && this instanceof jp.ngt.rtm.entity.train.EntityTrainBase) {
            if (this.level().isClientSide || (jp.ngt.rtm.RTMConfig.dismountInPlace && canDismountInPlace(passenger))) {
                return;
            }
        }

        AABB vehicleAABB = null;

        try {
            ModelSetBase set = this.getResourceState().getResourceSet();
            vehicleAABB = set.getCollisionObj().getSizeBox();
        } catch (NullPointerException e) {
        }

        if (vehicleAABB == null) {
            vehicleAABB = new AABB(-1.5D, 0.0D, -2.0D, 1.5D, 3.0D, 2.0D);
        }


        Vec3 vec = PooledVec3.create(ridingEntity.getX() - this.getX(), ridingEntity.getY() - this.getY(), ridingEntity.getZ() - this.getZ());

        vec = vec.rotateAroundY(-this.getYRot());
        float yawDif = NGTMath.wrapAngle(-passenger.getYRot() - this.getYRot());

        double fixX = (yawDif >= 0.0D) ? vehicleAABB.maxX + 0.5D : vehicleAABB.minX - 0.5D;
        vec = PooledVec3.create(fixX, vec.getY(), vec.getZ());
        vec = vec.rotateAroundY(this.getYRot());

        if (vec.length() <= 16.0D) {
            final double maxY = 5.0D;
            double x = this.getX() + vec.getX();
            double y = this.getY() + vec.getY();
            double z = this.getZ() + vec.getZ();
            double newY = this.getDismountY(x, y, z, y + maxY);
            if (newY - y >= maxY) {
                vec = PooledVec3.create(-fixX, vec.getY(), vec.getZ());
                vec = vec.rotateAroundY(this.getYRot());
                x = this.getX() + vec.getX();
                y = this.getY() + vec.getY();
                z = this.getZ() + vec.getZ();
                newY = this.getDismountY(x, y, z, y + maxY);
            }
            // 1.12 setPositionAndUpdate
            passenger.teleportTo(x, y, z);
        }
    }

    /**
     * dismountInPlace: the standing player box at the passenger position (the seat) is free of block
     * collisions (no suffocation / getting stuck). Entities (the train's own floors and collision parts) do not count.
     */
    private static boolean canDismountInPlace(Entity passenger) {
        AABB box = passenger.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(passenger.position()).deflate(1.0E-5D);
        for (net.minecraft.world.phys.shapes.VoxelShape shape : passenger.level().getBlockCollisions(passenger, box)) {
            if (!shape.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private double getDismountY(double x, double y, double z, double maxY) {
        while (y < maxY) {
            if (this.level().isEmptyBlock(BlockPos.containing(x, y, z))) {
                break;
            }
            y += 1.0D;
        }
        return y;
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
        this.updatePassenger(passenger);
    }

    /**
     * 1.12 Entity#updatePassenger
     */
    public void updatePassenger(Entity passenger) {
        if (this.hasPassenger(passenger)) {
            Vec3 vec = this.getRiderPos(passenger);
            vec = vec.rotateAroundZ(-this.rotationRoll);
            vec = vec.rotateAroundX(this.getXRot());
            vec = vec.rotateAroundY(this.getYRot());
            double x = this.getX() + vec.getX();
            double y = this.getY() + vec.getY();
            double z = this.getZ() + vec.getZ();
            passenger.setPos(x, y, z);


            passenger.setYRot(passenger.getYRot() - NGTMath.wrapAngle(this.getYRot() - this.yRotO));
            passenger.setXRot(passenger.getXRot() - NGTMath.wrapAngle(this.getXRot() - this.xRotO));
        }
    }

    public Vec3 getRiderPos(Entity passenger) {
        float[] pos = this.getResourceState().getResourceSet().getConfig().getPlayerPos()[this.getRiderPosIndex()];
        return PooledVec3.create((double) pos[0], (double) pos[1] + this.getDriverYOffset(passenger), (double) pos[2]);
    }

    /** {@link #getLegacyYOffset} of a rider in the driver position; each client places a player at the height that player chose */
    protected double getDriverYOffset(Entity passenger) {
        return passenger instanceof Player player ? DriverHeights.of(player).playerOffset : getLegacyYOffset(passenger);
    }

    /**
     * 1.12 Entity#getYOffset of the passenger (EntityPlayer -0.35, zombie -0.45 (adult), skeleton -0.6,
     * silverfish / endermite 0.1, default 0). Here: 1.20 replaced it with riding attachment points.
     */
    public static double getLegacyYOffset(Entity passenger) {
        if (passenger instanceof Player) {
            return DriverHeight.V1_12_2.playerOffset;
        } else if (passenger instanceof Zombie) {
            return ((Zombie) passenger).isBaby() ? 0.0D : -0.45D;
        } else if (passenger instanceof AbstractSkeleton) {
            return -0.6D;
        } else if (passenger instanceof Silverfish || passenger instanceof Endermite) {
            return 0.1D;
        }
        return 0.0D;
    }

    protected int getRiderPosIndex() {
        return 0;
    }

    // 1.12 applyOrientationToEntity: empty override (1.20 onPassengerTurned default is empty)

    /**
     * vanilla position updates (1.12 setPositionAndRotationDirect from the tracker) are not sent for RTM
     * vehicles (see {@link VehicleTrackerEntry}); PacketVehicleMovement calls the 8 argument version.
     */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int posRotationIncrements, boolean teleport) {
        if (this.level().isClientSide) {
            this.setPositionAndRotationDirect(x, y, z, yaw, pitch, posRotationIncrements, false, -1L);
        }
    }

    @Environment(EnvType.CLIENT)
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int par6, boolean par10, long serverTick) {
        long tickKey = (serverTick >= 0) ? serverTick : this.tickCount;
        synchronized (this.snapshotBuffer) {
            this.snapshotBuffer.addLast(new Snapshot(tickKey, x, y, z, yaw, pitch, this.vehicleRoll));
            while (this.snapshotBuffer.size() > 16) {
                this.snapshotBuffer.removeFirst();
            }
        }

        this.targetOffset = (double) tickKey - (double) this.tickCount;
        if (Double.isNaN(this.smoothedOffset)) {
            this.smoothedOffset = this.targetOffset;
        }
    }

    @Environment(EnvType.CLIENT)
    public void setRollAndSpeed(float speed, float roll) {
        this.setSpeed(speed);
        this.vehicleRoll = roll;
    }

    public float getRoll() {
        return this.rotationRoll;
    }

    public abstract float getSpeed();

    public abstract void setSpeed(float par1);

    @Override
    public void lerpMotion(double par1, double par3, double par5) {
        // 1.12 setVelocity (client): empty
    }

    @Environment(EnvType.CLIENT)
    protected void updateAnimation() {
        ModelSetVehicleBase modelSet = this.getResourceState().getResourceSet();
        VehicleBaseConfig cfg = modelSet.getConfig();
        float speed = this.getSpeed();
        float f0 = speed * TO_ANGULAR_VELOCITY * cfg.wheelRotationSpeed * this.getMoveDir();

        this.wheelRotationR = (this.wheelRotationR + f0) % 360.0F;
        this.wheelRotationL = (this.wheelRotationL + f0) % 360.0F;


        int doorState = this.getVehicleState(TrainStateType.Door);
        boolean doorROpen = (doorState & 1) == 1;
        this.doorMoveR = this.updateDoorAnimation(modelSet, doorROpen, this.doorMoveR);
        boolean doorLOpen = (doorState & 2) == 2;
        this.doorMoveL = this.updateDoorAnimation(modelSet, doorLOpen, this.doorMoveL);


        int pantoState = this.getVehicleState(TrainStateType.Pantograph);

        if (pantoState == TrainState.Pantograph_Down.data) {
            if (this.pantograph_F < MAX_PANTOGRAPH_MOVE) {
                ++this.pantograph_F;
            }
            if (this.pantograph_B < MAX_PANTOGRAPH_MOVE) {
                ++this.pantograph_B;
            }
        } else {
            int[] ia = this.getPantographMaxHeight();

            if (this.pantograph_F > ia[0]) {
                --this.pantograph_F;
            } else if (this.pantograph_F < ia[0]) {
                ++this.pantograph_F;
            }

            if (this.pantograph_B > ia[1]) {
                --this.pantograph_B;
            } else if (this.pantograph_B < ia[1]) {
                ++this.pantograph_B;
            }
        }

        // an add-on drives the pantographs smoothly; the integer values follow for scripts
        if (!Float.isNaN(this.pantographSmooth[0])) {
            this.pantograph_F = Math.round(this.pantographSmooth[0] * MAX_PANTOGRAPH_MOVE);
        }
        if (!Float.isNaN(this.pantographSmooth[1])) {
            this.pantograph_B = Math.round(this.pantographSmooth[1] * MAX_PANTOGRAPH_MOVE);
        }
    }

    /**
     * sets pantograph {@code index}'s smooth movement for this tick (0 = raised .. 1 =
     * lowered); NaN gives it back to RTM's own steps
     */
    public void setPantographSmooth(int index, float movement) {
        if (Float.isNaN(movement)) {
            this.pantographSmooth[index] = Float.NaN;
            this.pantographSmoothPrev[index] = Float.NaN;
            return;
        }
        float now = this.pantographSmooth[index];
        this.pantographSmoothPrev[index] = Float.isNaN(now) ? movement : now;
        this.pantographSmooth[index] = movement;
        if (index == 0) {
            this.pantograph_F = Math.round(movement * MAX_PANTOGRAPH_MOVE);
        } else if (index == 1) {
            this.pantograph_B = Math.round(movement * MAX_PANTOGRAPH_MOVE);
        }
    }

    /** this tick's values become the previous ones (before updateAnimation) */
    private void captureAnimationPrev() {
        this.prevDoorMoveL = this.doorMoveL;
        this.prevDoorMoveR = this.doorMoveR;
        this.prevPantographF = this.pantograph_F;
        this.prevPantographB = this.pantograph_B;
        this.prevSeatRotation = this.seatRotation;
        this.prevRollsignAnimation = this.rollsignAnimation;
        this.prevWheelRotationR = this.wheelRotationR;
        this.prevWheelRotationL = this.wheelRotationL;
    }

    /** an animation value changed in the last tick (doors, pantographs, seats, rollsign, wheels) */
    public boolean isAnimating() {
        return this.prevDoorMoveL != this.doorMoveL || this.prevDoorMoveR != this.doorMoveR || this.prevPantographF != this.pantograph_F
                || this.prevPantographB != this.pantograph_B || this.prevSeatRotation != this.seatRotation
                || this.prevRollsignAnimation != this.rollsignAnimation || this.prevWheelRotationR != this.wheelRotationR
                || this.prevWheelRotationL != this.wheelRotationL;
    }

    /** {@link #isAnimating} without the wheels (an animation of the body itself), for VehicleRenderCache */
    public boolean isBodyAnimating() {
        return this.prevDoorMoveL != this.doorMoveL || this.prevDoorMoveR != this.doorMoveR || this.prevPantographF != this.pantograph_F
                || this.prevPantographB != this.pantograph_B || this.prevSeatRotation != this.seatRotation
                || this.prevRollsignAnimation != this.rollsignAnimation;
    }

    /** the wheels turned in the last tick, for VehicleRenderCache */
    public boolean isWheelTurning() {
        return this.prevWheelRotationR != this.wheelRotationR || this.prevWheelRotationL != this.wheelRotationL;
    }

    // bean getters of the animation fields - scripts reading entity.doorMoveL & co. get these
    // (Nashorn prefers a getter to a field of the same name): the tick value, or while the level renders on the render
    // thread the value between the last two ticks (whole numbers at rest, as before)

    public float getDoorMoveL() {
        return AnimSmoothing.lerp(this.prevDoorMoveL, this.doorMoveL);
    }

    public float getDoorMoveR() {
        return AnimSmoothing.lerp(this.prevDoorMoveR, this.doorMoveR);
    }

    public float getPantograph_F() {
        return AnimSmoothing.lerp(this.prevPantographF, this.pantograph_F);
    }

    public float getPantograph_B() {
        return AnimSmoothing.lerp(this.prevPantographB, this.pantograph_B);
    }

    public float getWheelRotationR() {
        if (this.level().isClientSide) tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.wheelsRead(); // see VehicleRenderCache
        return AnimSmoothing.lerpAngle(this.prevWheelRotationR, this.wheelRotationR);
    }

    public float getWheelRotationL() {
        if (this.level().isClientSide) tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.wheelsRead(); // see VehicleRenderCache
        return AnimSmoothing.lerpAngle(this.prevWheelRotationL, this.wheelRotationL);
    }

    @Environment(EnvType.CLIENT)
    public float getRollsignAnimation() {
        return AnimSmoothing.lerp(this.prevRollsignAnimation, this.rollsignAnimation) / 16.0F;
    }

    @Environment(EnvType.CLIENT)
    public void setRollsignAnimation(int par1) {
        this.rollsignV = par1 * 16;
    }

    /**
     * -1.0~1.0
     */
    @Environment(EnvType.CLIENT)
    public float getSeatRotation() {
        return AnimSmoothing.lerp(this.prevSeatRotation, this.seatRotation) / MAX_SEAT_ROTATION;
    }

    protected int[] getPantographMaxHeight() {
        return new int[]{0, 0};
    }

    protected int updateDoorAnimation(ModelSetVehicleBase modelSet, boolean isOpen, int move) {
        if (isOpen) {
            if (move < MAX_DOOR_MOVE) {
                if (move == 0) {
                    RTMCore.proxy.playSound(this, modelSet.getConfig().sound_DoorOpen, 1.0F, 1.0F);
                }
                ++move;
            }
        } else {
            if (move > 0) {
                if (move == MAX_DOOR_MOVE) {
                    RTMCore.proxy.playSound(this, modelSet.getConfig().sound_DoorClose, 1.0F, 1.0F);
                }
                --move;
            }
        }
        return move;
    }

    /**
     * +1.0 or -1.0
     */
    public float getMoveDir() {
        return 1.0F;
    }

    /**
     * Server Only
     */
    private void setupFloors() {
        for (EntityFloor entity : this.vehicleFloors) {
            if (entity != null) {
                entity.setDead();
            }
        }

        T set = this.getResourceState().getResourceSet();
        this.floorLoaded = true;
        for (int i = 0; i < set.getConfig().getSlotPos().length; ++i) {
            if (!this.addFloor(set.getConfig().getSlotPos()[i])) {
                this.floorLoaded = false;
                break;
            }
        }
    }

    /** the floor of a slot of the model; false when the level does not take it */
    private boolean addFloor(float[] slot) {
        EntityFloor floor = new EntityFloor(this.level(), this, this.floorPos(slot), (byte) slot[3]);
        if (!this.level().addFreshEntity(floor)) return false;
        this.vehicleFloors.add(floor);
        return true;
    }

    private float[] floorPos(float[] slot) {
        // without the add-on lift offset (EntityVehiclePart#updatePartPos adds it; 0 = as before)
        return new float[]{slot[0], slot[1] + (this.getVehicleYOffset() - this.getLiftOffset()), slot[2]};
    }

    /**
     * a floor for every slot of the model that has none; the others stay, with who sits on them. Of two in one place only
     * one stays, the taken one. False when that is still to be done
     */
    private boolean addMissingFloors() {
        T set = this.getResourceState().getResourceSet();
        // the slots of the stand-in for a missing model are not those the floors were made for
        if (set.isDummy()) return false;
        List<EntityFloor> unmatched = new ArrayList<>(this.vehicleFloors);
        for (float[] slot : set.getConfig().getSlotPos()) {
            float[] pos = this.floorPos(slot);
            EntityFloor there = null;
            for (EntityFloor floor : List.copyOf(unmatched)) {
                if (floor.isRemoved() || !isAt(floor, pos)) continue;
                unmatched.remove(floor);
                EntityFloor spare = there == null ? null : floor.isVehicle() ? there : floor;
                if (spare != floor) there = floor;
                if (spare != null && !spare.isVehicle()) spare.setDead();
            }
            if (there == null && !this.addFloor(slot)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isAt(EntityFloor floor, float[] pos) {
        Vec3 vec = floor.getPartVec();
        return Math.abs(vec.getX() - pos[0]) < FLOOR_TOLERANCE && Math.abs(vec.getY() - pos[1]) < FLOOR_TOLERANCE && Math.abs(vec.getZ() - pos[2]) < FLOOR_TOLERANCE;
    }

    /**
     * 1.12 Entity#getName returned the String {@code getResourceState().getName()}; 1.20 getName returns a
     * Component, so the same text is wrapped.
     */
    @Override
    public Component getName() {
        return Component.literal(this.getResourceState().getName());
    }

    @Override
    public ResourceState<T> getResourceState() {
        return this.state;
    }

    /**
     * KaizPatchX EntityVehicleBase#getModelName. Not in 1.12 AppleExtended; pack scripts
     * written for KaizPatchX (e.g. the 10010 TIMS script reading the car kinds of a formation) call it.
     */
    public String getModelName() {
        return this.getResourceState().getResourceName();
    }

    @Override
    public void updateResourceState() {
        if (this.level() == null || !this.level().isClientSide) {
            PacketNBT.sendToClient(this);
            this.floorLoaded = false;
        }

        if (this.level().isClientSide) {
            // KaizPatchX behavior: the client stops the sounds only when the model changed (KaizPatchX
            // getModelSet -> onModelChanged). 1.12 stopped them on every state the server sent, and the server sends
            // the state to every player whenever one more player starts seeing the car: the playing sounds of the
            // others stopped and did not come back.
            String model = this.getResourceState().getResourceName();
            if (!model.equals(this.soundModelName)) {
                this.soundModelName = model;
                this.soundUpdater.onModelChanged();
            }
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getId(), jp.ngt.rtm.network.PacketSelectResource.ENTITY_Y, 0}; // 1.12: -1
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }

    protected abstract ResourceType getSubType();

    @Environment(EnvType.CLIENT)
    protected boolean useInteriorLight() {
        return false;
    }

    // 1.12 getBrightnessForRender: super (the interior light branch was commented out)

    /**
     * 描画位置、座席位置に使用
     */
    public float getVehicleYOffset() {
        return 0.0F;
    }


    public Formation getFormation() {
        return null;
    }


    @Deprecated
    public byte getTrainStateData(int id) {
        return this.getVehicleState(TrainState.getStateType(id));
    }

    @Deprecated
    public void setTrainStateData(int id, byte data) {
        this.setVehicleState(TrainState.getStateType(id), data);
    }

    public byte getVehicleState(TrainStateType type) {
        byte state = type.clap((byte) this.getResourceState().getDataMap().getInt(type.toString()), this);
        if (state != 0 && (type == TrainStateType.Light || type == TrainStateType.InteriorLight) && this.isLightPowerCut()) {
            // without control power the lights read as off (renderers and pack scripts); the switch position itself is
            // kept and comes back with the power
            return 0;
        }
        return state;
    }

    /** true = an add-on cut the control power (lights off); trains override it */
    protected boolean isLightPowerCut() {
        return false;
    }

    /** the add-on lift offset of the body, included in getVehicleYOffset; trains override it */
    public float getLiftOffset() {
        return 0.0F;
    }

    /**
     * the render Y offset of the body for a frame (EntityTrainBase interpolates the add-on lift offset);
     * the default is {@link #getVehicleYOffset}
     */
    public float getRenderYOffset(float partialTicks) {
        return this.getVehicleYOffset();
    }

    public void setVehicleState(TrainStateType type, byte data) {
        this.getResourceState().getDataMap().setInt(type.toString(), type.clap(data, this), 3);
    }


    @Environment(EnvType.CLIENT)
    public void syncVehicleState(TrainStateType type, byte data) {
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketSetTrainState(this, type, data));
    }

    public VehicleNGTO getNGTO() {
        return null;
    }

    /**
     * 1.12 Forge Entity#onRemovedFromWorld on the client (removeWeatherEffectDummy: no dummy in the port)
     */
    @Override
    public void onClientRemoval() {
        super.onClientRemoval();
        EntityVehicleBaseKt.onRemovedFromWorld(this);
    }

    @Override
    public void fillCrashReportCategory(CrashReportCategory category) {
        super.fillCrashReportCategory(category);
        EntityVehicleBaseKt.addEntityCrashInfo(this, category);
    }
}
