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

import tw.com.c_trec.rtmr.entity.train.PantographTargets;

import com.anatawa12.fixRtm.network.NetworkHandler;
import com.anatawa12.fixRtm.network.RequestFormation;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.renderer.NGTParticle;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.*;
import tw.com.c_trec.rtmr.*;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager.Ticket;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager.Type;
import jp.ngt.rtm.electric.WireManager;
import jp.ngt.rtm.entity.train.util.*;
import jp.ngt.rtm.entity.train.util.BogieController.MotionState;
import jp.ngt.rtm.entity.train.util.BogieController.UpdateFlag;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.item.ItemTrain;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.network.PacketNotice;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.world.IChunkLoader;
import jp.ngt.rtm.world.RTMChunkManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public abstract class EntityTrainBase extends EntityVehicleBase<ModelSetTrain> implements IChunkLoader {
    private static final EntityDataAccessor<Integer> BOGIE_ID0 = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BOGIE_ID1 = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> TRAIN_SPEED = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> CAB_DIRECTION = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.BOOLEAN);
    /** AppleExtended ReplaySyncManager SYNC_MODEL_TRAIN (registered only with ReplayMod), see ReplaySyncManager */
    public static final EntityDataAccessor<String> REPLAY_SYNC_MODEL = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.STRING);
    /**
     * one compound per add-on namespace, saved with the car ("AddonData") and synced to the clients. Empty unless an
     * add-on writes to it, see {@link tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData}.
     */
    private static final EntityDataAccessor<CompoundTag> ADDON_DATA = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.COMPOUND_TAG);
    /**
     * the body held this far above its normal position by an add-on's supports (render, collision, riders);
     * 0 = normal. See {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance#setLift}.
     */
    private static final EntityDataAccessor<Float> RTMR_LIFT = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.FLOAT);
    /**
     * true = an add-on cut the control power of this car (lights, doors, on-board signalling do not work);
     * false (default) = powered. See {@link tw.com.c_trec.rtmr.api.train.TrainPowerHooks}.
     */
    private static final EntityDataAccessor<Boolean> RTMR_NO_CONTROL_POWER = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.BOOLEAN);
    /**
     * add-on data per bogie slot ("0" / "1" -> namespace -> compound), moved along with the bogie entity when it is
     * attached to another car. See {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance#setBogieData}.
     */
    private static final EntityDataAccessor<CompoundTag> RTMR_BOGIE_DATA = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.COMPOUND_TAG);
    /**
     * the effective command of the formation while an automatic system takes part (ControlResult#pack: notch, power /
     * brake ratio, EB); 0 = none, the lever is the effective notch.
     * Set by the control car on the server, copied to every car of the formation, synced to the clients.
     */
    private static final EntityDataAccessor<Integer> RTMR_CONTROL = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.INT);
    /** the channel deciding the effective command ("" = the driver's lever) */
    private static final EntityDataAccessor<String> RTMR_CONTROL_SOURCE = SynchedEntityData.defineId(EntityTrainBase.class, EntityDataSerializers.STRING);
    /** highest lift offset an add-on can set (blocks) */
    public static final float MAX_LIFT = 8.0F;

    public static final short MAX_AIR_COUNT = 2880;
    public static final short MIN_AIR_COUNT = 2480;
    public static final float TRAIN_WIDTH = 2.75F;
    public static final float TRAIN_HEIGHT = 1.1875F;

    public final BogieController bogieController = new BogieController();
    private Formation formation;

    public int brakeCount = 72;
    public int atsCount;
    public boolean onRail = true;

    public int brakeAirCount = MAX_AIR_COUNT;
    public boolean complessorActive;

    private float wave;
    /** 1.12 Entity#setSize (width, height); null = the type size */
    private EntityDimensions legacySize;

    /** the value of RTMR_LIFT (both sides) and its value of the previous tick (client) */
    private float liftOffset;
    private float prevLiftOffset;
    /** null until an add-on detaches a bogie of this car */
    private tw.com.c_trec.rtmr.entity.train.ext.CarMaintenanceState maintenance;
    /** requests pushed on this car; null until the first one */
    private tw.com.c_trec.rtmr.train.control.ControlRequests rtmrControlRequests;
    /** control car: this tick's effective command, null = the lever */
    private tw.com.c_trec.rtmr.train.control.ControlResult rtmrControlResult;
    /** control car: arbitration bookkeeping, null while no automatic system takes part */
    private tw.com.c_trec.rtmr.train.control.ControlRuntime rtmrControlRuntime;
    /** RTM's ATS braked (protection EB until stopped + lever EB); saved */
    private boolean rtmrAtsLatched;
    /** while a variable acceleration script runs for one notch of a stepless command */
    private int rtmrScriptNotch = Integer.MIN_VALUE;

    public EntityTrainBase(EntityType<?> type, Level world) {
        super(type, world);
        this.setSize(TRAIN_WIDTH, TRAIN_HEIGHT);
        this.noPhysics = true; // 1.12 noClip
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

    public void spawnTrain(Level world) {
        world.addFreshEntity(this);
        this.formation = FormationManager.getInstance().createNewFormation(this);
        // add-on callbacks (TrainEvents#onSpawned)
        tw.com.c_trec.rtmr.api.train.TrainEvents.fireSpawned(this);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(BOGIE_ID0, Integer.valueOf(0));
        this.entityData.define(BOGIE_ID1, Integer.valueOf(0));
        this.entityData.define(TRAIN_SPEED, 0.0f);
        this.entityData.define(CAB_DIRECTION, false);

        jp.apple.appleextended.compat.ReplaySyncManager.registerData(this);
        this.entityData.define(ADDON_DATA, new CompoundTag());
        this.entityData.define(RTMR_LIFT, 0.0F);
        this.entityData.define(RTMR_NO_CONTROL_POWER, Boolean.FALSE);
        this.entityData.define(RTMR_BOGIE_DATA, new CompoundTag());
        this.entityData.define(RTMR_CONTROL, 0);
        this.entityData.define(RTMR_CONTROL_SOURCE, "");
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (RTMR_LIFT.equals(key)) {
            // the lifted body box
            this.liftOffset = this.getEntityData().get(RTMR_LIFT);
            this.setBoundingBox(this.makeBoundingBox());
        }
    }

    @Override
    protected net.minecraft.world.phys.AABB makeBoundingBox() {
        net.minecraft.world.phys.AABB box = super.makeBoundingBox();
        // a lifted body (0 = the box as before)
        return this.liftOffset != 0.0F ? box.move(0.0D, this.liftOffset, 0.0D) : box;
    }

    /**
     * how far an add-on's supports hold the body above its normal position (blocks, 0 = normal), see
     * {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance#getLift}
     */
    @Override
    public float getLiftOffset() {
        return this.liftOffset;
    }

    /** see {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance#setLift} */
    public void setLiftOffset(float lift) {
        float value = Float.isNaN(lift) ? 0.0F : Math.max(0.0F, Math.min(MAX_LIFT, lift));
        if (value != 0.0F) {
            tw.com.c_trec.rtmr.entity.train.ext.CarMaintenanceState.used = true;
        }
        this.getEntityData().set(RTMR_LIFT, value);
        this.liftOffset = value;
        this.setBoundingBox(this.makeBoundingBox());
    }

    /** the lift offset interpolated between the last two ticks */
    public float getRenderLiftOffset(float partialTicks) {
        return this.prevLiftOffset + (this.liftOffset - this.prevLiftOffset) * partialTicks;
    }

    @Override
    public float getRenderYOffset(float partialTicks) {
        // TRAIN_HEIGHT + the interpolated lift (0: getVehicleYOffset as before)
        return TRAIN_HEIGHT + this.getRenderLiftOffset(partialTicks);
    }

    /** see {@link tw.com.c_trec.rtmr.api.train.TrainPowerHooks#hasControlPower} */
    public boolean isControlPowerCut() {
        return this.getEntityData().get(RTMR_NO_CONTROL_POWER);
    }

    /** see {@link tw.com.c_trec.rtmr.api.train.TrainPowerHooks#setControlPower} */
    public void setControlPowerCut(boolean cut) {
        this.getEntityData().set(RTMR_NO_CONTROL_POWER, cut);
    }

    @Override
    protected boolean isLightPowerCut() {
        return this.isControlPowerCut();
    }

    /** see {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance#getBogieData} */
    public CompoundTag getBogieAddonData(int slot) {
        CompoundTag all = this.getEntityData().get(RTMR_BOGIE_DATA);
        String key = Integer.toString(slot);
        return all.contains(key, 10) ? all.getCompound(key).copy() : new CompoundTag();
    }

    /** all namespaces of a slot, see {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance#setBogieData} */
    public void setBogieAddonData(int slot, CompoundTag tag) {
        CompoundTag current = this.getEntityData().get(RTMR_BOGIE_DATA);
        String key = Integer.toString(slot);
        if (tag == null || tag.isEmpty()) {
            if (!current.contains(key)) {
                return;
            }
            CompoundTag all = current.copy();
            all.remove(key);
            this.getEntityData().set(RTMR_BOGIE_DATA, all);
        } else if (!tag.equals(current.get(key))) {
            CompoundTag all = current.copy();
            all.put(key, tag.copy());
            this.getEntityData().set(RTMR_BOGIE_DATA, all);
        }
    }

    /**
     * server = the saved state, client = the synced flag of the bogie entity (see
     * {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance#isDetached})
     */
    public boolean isBogieDetached(int slot) {
        if (!this.level().isClientSide) {
            return this.maintenance != null && this.maintenance.isDetached(slot);
        }
        EntityBogie bogie = this.bogieController.getBogie(this, slot);
        return bogie != null && bogie.isDetached();
    }

    /** x, y, z, yaw, pitch of the detached bogie of the slot, null when attached */
    public double[] getDetachedBogiePos(int slot) {
        return this.maintenance == null ? null : this.maintenance.getPos(slot);
    }

    /** the last position of the detached bogie of the slot */
    public void noteDetachedBogiePos(int slot, EntityBogie bogie) {
        if (this.maintenance != null && this.maintenance.isDetached(slot)) {
            this.maintenance.setPos(slot, bogie.getX(), bogie.getY(), bogie.getZ(), bogie.getYRot(), bogie.getXRot());
        }
    }

    /** marks the slot detached at the bogie's position, or attached */
    public void setBogieDetachedState(int slot, EntityBogie bogie, boolean detached) {
        if (detached) {
            if (this.maintenance == null) {
                this.maintenance = new tw.com.c_trec.rtmr.entity.train.ext.CarMaintenanceState();
            }
            this.maintenance.setDetached(slot, bogie.getX(), bogie.getY(), bogie.getZ(), bogie.getYRot(), bogie.getXRot());
        } else if (this.maintenance != null) {
            this.maintenance.setAttached(slot);
        }
    }

    /**
     * this car has a detached bogie or a lifted body (server; the client knows the lift and the bogie flags), see
     * {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance#isImmobilized}
     */
    public boolean isMaintenanceImmobilized() {
        return this.liftOffset != 0.0F || this.isBogieDetached(0) || this.isBogieDetached(1);
    }

    /**
     * a copy of the compound of the namespace (empty when there is none). See
     * {@link tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData}.
     */
    public CompoundTag getAddonData(String namespace) {
        CompoundTag all = this.getEntityData().get(ADDON_DATA);
        return all.contains(namespace, 10) ? all.getCompound(namespace).copy() : new CompoundTag();
    }

    /**
     * replaces the compound of the namespace (null or empty removes it). On the server it
     * is saved with the car and synced to the clients. See {@link tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData}.
     */
    public void setAddonData(String namespace, CompoundTag tag) {
        CompoundTag current = this.getEntityData().get(ADDON_DATA);
        if (tag == null || tag.isEmpty()) {
            if (!current.contains(namespace)) {
                return;
            }
            CompoundTag all = current.copy();
            all.remove(namespace);
            this.getEntityData().set(ADDON_DATA, all);
        } else if (!tag.equals(current.get(namespace))) {
            CompoundTag all = current.copy();
            all.put(namespace, tag.copy());
            this.getEntityData().set(ADDON_DATA, all);
        }
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);

        CompoundTag entryData = new CompoundTag();
        this.writeFormationData(entryData);
        if (!entryData.isEmpty()) {
            nbt.put("FormationEntry", entryData);
        } else {
            nbt.remove("FormationEntry");
        }

        nbt.putInt("trainDir", this.getTrainDirection());
        nbt.putBoolean("cabDir", this.getEntityData().get(CAB_DIRECTION));
        CompoundTag addonData = this.getEntityData().get(ADDON_DATA);
        if (!addonData.isEmpty()) {
            nbt.put("AddonData", addonData.copy());
        }
        // add-on extension points: written only when an add-on used them
        if (this.maintenance != null && this.maintenance.anyDetached()) {
            for (int i = 0; i < 2; ++i) {
                EntityBogie bogie = this.bogieController.getBogieIfPresent(i);
                if (bogie != null && !bogie.isRemoved() && bogie.isDetached()) {
                    this.noteDetachedBogiePos(i, bogie);
                }
            }
            nbt.put("RTMR_Maintenance", this.maintenance.save());
        }
        if (this.liftOffset != 0.0F) {
            nbt.putFloat("RTMR_Lift", this.liftOffset);
        }
        if (this.isControlPowerCut()) {
            nbt.putBoolean("RTMR_NoControlPower", true);
        }
        CompoundTag bogieData = this.getEntityData().get(RTMR_BOGIE_DATA);
        if (!bogieData.isEmpty()) {
            nbt.put("RTMR_BogieData", bogieData.copy());
        }
        if (this.rtmrAtsLatched) {
            nbt.putBoolean("RTMR_AtsEB", true);
        }
    }

    private void writeFormationData(CompoundTag nbt) {
        if (this.formation == null) {
            return;
        }

        FormationEntry entry = this.formation.getEntry(this);
        if (entry != null) {
            nbt.putLong("FormationId", this.formation.id);
            nbt.putByte("EntryPos", entry.entryId);
            nbt.putByte("EntryDir", entry.dir);
            // KaizPatchX also saves the formation size, used to rebuild a formation missing from rtm_formations.dat
            // (readFormationData)
            nbt.putInt("FormationSize", this.formation.size());
        }
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        jp.apple.appleextended.compat.ReplaySyncManager.patchMetadata(this, nbt);
        // read before the resource state, whose update can already spawn the bogies
        if (nbt.contains("RTMR_Maintenance", 10)) {
            this.maintenance = tw.com.c_trec.rtmr.entity.train.ext.CarMaintenanceState.load(nbt.getCompound("RTMR_Maintenance"));
        }
        super.readEntityFromNBT(nbt);

        if (nbt.contains("FormationEntry", 10)) {
            this.readFormationData(nbt.getCompound("FormationEntry"));
        } else {
            this.formation = FormationManager.getInstance().createNewFormation(this);
        }

        if (this.level().isClientSide) {
            // the state read above has it already; setting it would send it to the server, where the car may run the
            // other way by now
            this.formation.takeDirection(this);
        } else {
            this.setTrainDirection(nbt.getInt("trainDir"));
        }
        this.getEntityData().set(CAB_DIRECTION, nbt.getBoolean("cabDir"));
        if (nbt.contains("AddonData", 10)) {
            this.getEntityData().set(ADDON_DATA, nbt.getCompound("AddonData").copy());
        }
        // add-on extension points (RTMR_Maintenance: above)
        if (nbt.contains("RTMR_Lift")) {
            this.setLiftOffset(nbt.getFloat("RTMR_Lift"));
        }
        if (nbt.contains("RTMR_NoControlPower")) {
            this.setControlPowerCut(nbt.getBoolean("RTMR_NoControlPower"));
        }
        if (nbt.contains("RTMR_BogieData", 10)) {
            this.getEntityData().set(RTMR_BOGIE_DATA, nbt.getCompound("RTMR_BogieData").copy());
        }
        this.rtmrAtsLatched = nbt.getBoolean("RTMR_AtsEB");
    }

    private void readFormationData(CompoundTag nbt) {
        if (nbt == null || nbt.isEmpty() || !nbt.contains("FormationId")) {
            this.formation = FormationManager.getInstance().createNewFormation(this);
            return;
        }

        long fid = nbt.getLong("FormationId");
        int entryPos = nbt.getByte("EntryPos") & 0xFF;
        byte entryDir = nbt.getByte("EntryDir");

        if (fid <= 0L) {
            this.formation = FormationManager.getInstance().createNewFormation(this);
            return;
        }

        Formation fm = FormationManager.getInstance().getFormation(fid);
        if (fm == null) {
            // KaizPatchX behavior: a formation missing from the saved data is rebuilt from
            // the car's entry (id, position, direction, FormationSize), so the cars of a formation reload coupled
            // (KaizPatchX EntityTrainBase#readFormationData). AppleExtended made a new one-car formation. Entries
            // KaizPatchX could not rebuild (no FormationSize, e.g. AppleExtended saves, or a position outside it:
            // KaizPatchX throws there) keep the one-car formation.
            int size = nbt.getInt("FormationSize");
            if (entryPos < size) {
                this.formation = FormationManager.getInstance().createNewFormation(this, fid, (byte) entryPos, entryDir, size);
            } else {
                this.formation = FormationManager.getInstance().createNewFormation(this);
            }
            if (!NGTUtil.isServer()) {
                NetworkHandler.sendPacketServer(
                        new RequestFormation(fid));
            }
            return;
        }

        if (entryPos < 0 || entryPos >= fm.size()) {
            this.formation = FormationManager.getInstance().createNewFormation(this);
            return;
        }

        this.formation = fm;
        fm.setTrain(this, entryPos, entryDir);
    }

    // 1.12 getParts() == null, getCollisionBox(entity) == null: 1.20 defaults (no parts, no collision)

    /**
     * 1.12 Entity#getYOffset (riding offset of this entity)
     */
    public double getYOffset() {
        return 0.0D;
    }

    /**
     * the server unloaded this car with its chunk (or with the player riding it):
     * its bogies leave the level with it. Bogies are not saved, and the 1.20 entity storage unloads only saved entities
     * with a chunk (1.12 unloaded every entity of the chunk); a bogie in a chunk still loaded stayed anyway (its car
     * counts as its train while unloaded, EntityBogie#getTrain). Left behind, it would be sent to players without its
     * car (drawn as the missing-model box), and the car loaded again would make new bogies next to it, more each time.
     * Called from the entity unload event (TrainTickHandler).
     */
    public void bogiesLeaveWithCar() {
        Entity.RemovalReason reason = this.getRemovalReason();
        if (this.level().isClientSide || (reason != Entity.RemovalReason.UNLOADED_TO_CHUNK && reason != Entity.RemovalReason.UNLOADED_WITH_PLAYER)) {
            return;
        }
        for (int i = 0; i < 2; ++i) {
            EntityBogie bogie = this.bogieController.getBogieIfPresent(i);
            if (bogie != null) {
                bogie.leaveWithCar();
            }
        }
    }

    @Override
    public void setDead() {
        super.setDead();

        if (!this.level().isClientSide) {
            this.releaseTicket();
            this.bogieController.setDead(this);

            try {
                this.formation.onRemovedTrain(this);
            } catch (IndexOutOfBoundsException e) {
                e.printStackTrace();
            }
            // add-on callbacks (TrainEvents#onRemoved)
            tw.com.c_trec.rtmr.api.train.TrainEvents.fireRemoved(this);
        }
    }

    @Override
    public void onVehicleUpdate() {
        jp.apple.appleextended.compat.ReplaySyncManager.syncModel(this, false);
        this.prevLiftOffset = this.liftOffset; // render interpolation of the lift
        if (!this.level().isClientSide) {
            // the effective command of this tick (nothing to do without automatic systems)
            tw.com.c_trec.rtmr.train.control.ControlTicker.tick(this);
        }

        this.updateSpeed();

        if (this.existBogies()) {
            this.bogieController.updateBogies(this);
        }

        super.onVehicleUpdate();

        if (this.level().isClientSide) {
            this.spawnSmoke();
        } else {
            this.updateChunks();
            // no on-board signalling without control power (default: powered)
            if (!this.isControlPowerCut()) {
                this.updateATS();
            }
        }
    }

    @Override
    protected void updateFallState() {
        if (this.onRail) {
            this.setMotionY(0.0D);
        } else {
            super.updateFallState();
        }
    }

    @Override
    protected void updateMovement() {
        if (this.formation != null && this.formation.isFrontCar(this)) {
            this.formation.updateTrainMovement();
        }
    }

    public void updateTrainMovement(MotionState state) {
        if (state == MotionState.FLY) {
            if (this.onRail) {
                float speed = this.getSpeed() * this.getMoveDir();
                Vec3 vec3 = PooledVec3.create(0.0D, 0.0D, speed);
                vec3 = vec3.rotateAroundX(this.getXRot() + 15.0F);
                vec3 = vec3.rotateAroundY(this.getYRot());
                this.setDeltaMovement(vec3.getX(), vec3.getY(), vec3.getZ());
                this.onRail = false;
                this.noPhysics = false;
                this.setSpeed(0.0F);
            }
        } else if (state == MotionState.MOVE) {
            if (!this.onRail) {
                this.setDeltaMovement(0.0D, 0.0D, 0.0D);
                this.onRail = true;
                this.noPhysics = true;
            }
        }

        if (!this.onRail) {
            super.updateMovement();
            this.bogieController.updateBogiePos(this, 0, UpdateFlag.NONE);
            this.bogieController.updateBogiePos(this, 1, UpdateFlag.NONE);
        }
    }

    @Override
    protected void applyPhysicalEffect() {
        double d0 = 0.99D;
        this.setDeltaMovement(this.getMotionX() * d0, this.getMotionY() * d0, this.getMotionZ() * d0);

        float f0 = 0.125F;

        float rotationPitch = this.getXRot();
        if (rotationPitch > 0.0F) {
            rotationPitch -= f0;
        } else if (rotationPitch < 0.0F) {
            rotationPitch += f0;
        }

        if (Math.abs(rotationPitch) < f0) {
            rotationPitch = 0.0F;
        }
        this.setXRot(rotationPitch);

        this.getBogie(0).setXRot(this.getXRot());
        this.getBogie(1).setXRot(this.getXRot() * -1.0F);
    }

    public void updateRoll(float par1) {
        TrainConfig cfg = this.getResourceState().getResourceSet().getConfig();
        float f0 = -cfg.rolling;
        float pendulum = NGTMath.wrapAngle((this.getYRot() - this.yRotO) * f0);
        if (this.getTrainDirection() == 1) {
            pendulum *= -1.0F;
        }
        float roll = par1 + pendulum;
        this.wave = (float) ((this.wave + this.getSpeed() * cfg.rollSpeedCoefficient) % (2.0D * Math.PI));
        float sw = (NGTMath.getSin(this.wave) + NGTMath.getSin(this.wave * cfg.rollVariationCoefficient)) * 0.5F;
        this.rotationRoll = roll + sw * cfg.rollWidthCoefficient;
    }

    protected void updateATS() {
        if (this.atsCount > 0) {
            ++this.atsCount;
            if (this.atsCount >= 100) {
                // RTM's ATS brakes through the protection channel "rtm:ats" (EB) instead of moving the lever to EB
                // (1.12: stopTrain(false)); released once the train stands and the driver put the lever to EB
                if (this.formation != null) {
                    this.rtmrAtsLatched = true;
                }
                this.atsCount = 0;
            }
        }
    }

    @Override
    protected void updateBlockCollisionState() {
        int minY = NGTMath.floor(this.getY()) - 3;
        TileEntityLargeRailBase rail = TileEntityLargeRailBase.getRailFromCoordinates(this.level(), this.getX(), this.getY() + 1.0D, this.getZ(), minY);
        // a core in a chunk not loaded yet keeps the last signal until it has loaded (reading it would make the
        // server thread wait for that chunk)
        if (rail != null && rail.requestCore()) {
            TileEntityLargeRailCore railCore = rail.getRailCore();
            if (railCore != null) {
                int signal = railCore.getSignal();
                this.setSignal(signal);
            }
        }

        this.checkInsideBlocks(); // 1.12 doBlockCollisions
    }

    @Environment(EnvType.CLIENT)
    protected void spawnSmoke() {
        ModelSetTrain modelsettrain = this.getResourceState().getResourceSet();
        if (modelsettrain.getConfig().smoke != null) {
            float f = this.getSpeed();
            int i = this.getEffectiveNotch(); // the effective command (= the lever without automatic systems)
            RandomSource random = this.level().random;

            for (int j = 0; j < (modelsettrain.getConfig()).smoke.length; ++j) {
                Vec3 vec3 = PooledVec3.create(((Number) (modelsettrain.getConfig()).smoke[j][0]).doubleValue(), ((Number) (modelsettrain.getConfig()).smoke[j][1]).doubleValue(), ((Number) (modelsettrain.getConfig()).smoke[j][2]).doubleValue());
                vec3 = vec3.rotateAroundX(this.getXRot());
                vec3 = vec3.rotateAroundY(this.getYRot());
                double d0 = ((Number) (modelsettrain.getConfig()).smoke[j][4]).doubleValue();
                double d1 = ((Number) (modelsettrain.getConfig()).smoke[j][5]).doubleValue();
                int k = f > 0.05F ? (int) d1 : (i > 0 ? (int) d0 + 3 : (int) d0);
                ParticleOptions enumparticletypes = NGTParticle.getParticle((String) (modelsettrain.getConfig()).smoke[j][3]);

                for (int l = 0; l < k; ++l) {
                    double d2 = this.getX() + vec3.getX() + (double) random.nextFloat() * 0.5D - 0.25D;
                    double d3 = this.getY() + vec3.getY() + (double) this.getVehicleYOffset();
                    double d4 = this.getZ() + vec3.getZ() + (double) random.nextFloat() * 0.5D - 0.25D;
                    double d5 = 0.0625D;
                    if ((modelsettrain.getConfig()).smoke.length == 7) {
                        d5 = ((Number) (modelsettrain.getConfig()).smoke[j][6]).doubleValue();
                    }

                    double d6 = (random.nextDouble() * 2.0D - 1.0D) * d5;
                    double d7 = (random.nextDouble() * 2.0D - 1.0D) * d5;
                    this.level().addParticle(enumparticletypes, d2, d3, d4, d6, 0.25D, d7);
                }
            }
        }
    }

    @Environment(EnvType.CLIENT)
    @Override
    protected void updateAnimation() {
        super.updateAnimation();

        if (this.getTrainDirection() == 0 && this.seatRotation > -MAX_SEAT_ROTATION) {
            --this.seatRotation;
        }

        if (this.getTrainDirection() == 1 && this.seatRotation < MAX_SEAT_ROTATION) {
            ++this.seatRotation;
        }

        this.setRollsignAnimation(this.getVehicleState(TrainStateType.Destination));

        if (this.rollsignAnimation > this.rollsignV) {
            --this.rollsignAnimation;
        } else if (this.rollsignAnimation < this.rollsignV) {
            ++this.rollsignAnimation;
        }

        if (this.getResourceState().type == RTMResource.TRAIN_EC && !this.rtmrPreview) { // RTMR: a preview car has no compressor sound
            if (this.complessorActive) {
                ++this.brakeAirCount;
                if (this.brakeAirCount >= MAX_AIR_COUNT) {
                    this.complessorActive = false;
                    // KaizPatchX behavior: sound_CpFin when set (KaizPatchX EntityTrainBase.java:356)
                    String soundCpFin = this.getResourceState().getResourceSet().getConfig().sound_CpFin;
                    RTMCore.proxy.playSound(this, soundCpFin != null ? soundCpFin : RTMSound.CP_FIN, 1.0F, 1.0F);
                }
            } else {
                if (this.brakeAirCount < MIN_AIR_COUNT) {
                    this.complessorActive = true;
                }
            }
        }
    }

    private static final int[] PANTO_POS_ZERO = new int[]{0, 0};

    @Override
    protected int[] getPantographMaxHeight() {
        int[] ia;
        ModelSetTrain modelSet = this.getResourceState().getResourceSet();
        // RTM's own wire per pantograph (its movement and its distance to the pantograph head), only kept when an
        // add-on provides wires too
        boolean providers = PantographTargets.hasProviders();
        float[] oldMove = providers ? new float[]{Float.NaN, Float.NaN} : null;
        double[] oldGap = providers ? new double[]{Double.NaN, Double.NaN} : null;
        if (modelSet.getConfig().pantoPos != null) {
            ia = new int[modelSet.getConfig().pantoPos.length];
            for (int i = 0; i < ia.length; ++i) {
                float[] fa = modelSet.getConfig().pantoPos[i];
                if (fa[3] > 0.0F) {
                    double trainY = this.getY() + this.getVehicleYOffset();
                    Vec3 vec = PooledVec3.create(fa[0], fa[3], fa[1]);
                    vec = vec.rotateAroundX(this.getXRot());
                    vec = vec.rotateAroundY(this.getYRot());
                    double y = WireManager.INSTANCE.getWireY(this.getX() + vec.getX(), trainY + vec.getY(), this.getZ() + vec.getZ());
                    ia[i] = (int) (((y - trainY) - fa[3]) / (fa[2] - fa[3]) * MAX_PANTOGRAPH_MOVE);
                    if (providers && i < 2 && trainY + vec.getY() != y) {
                        int now = i == 0 ? this.pantograph_F : this.pantograph_B;
                        double head = trainY + vec.getY() - (fa[3] - fa[2]) * now / (double) MAX_PANTOGRAPH_MOVE;
                        oldMove[i] = (float) (((y - trainY) - fa[3]) / (fa[2] - fa[3]));
                        oldGap[i] = Math.abs(y - head);
                    }

                    long time = this.level().getDayTime() % 24000;
                    // 1.12 Biome#isSnowyBiome (enableSnow) -> 1.20 snow precipitation at the train position
                    if ((trainY + vec.getY() != y) && this.getSpeed() != 0.0F && (time >= 11615 && time <= 22925)
                            && this.level().getBiome(this.blockPosition()).value().getPrecipitationAt(this.blockPosition()) == Biome.Precipitation.SNOW) {
                        RandomSource rand = this.level().random;
                        if (rand.nextInt(20) == 0) {
                            for (int k = 0; k < 5; ++k) {
                                NGTParticle.INSTANCE.spawnParticle(this.level(), RTMParticle.PARTICLE_SPARK, false,
                                        this.getX() + vec.getX(), y, this.getZ() + vec.getZ(),
                                        rand.nextGaussian() * 0.0625D, -0.25D, rand.nextGaussian() * 0.0625D, ia);
                            }
                        }
                    }
                }
            }
        } else {
            ia = PANTO_POS_ZERO;
        }
        if (providers) {
            ia = this.mergePantographTargets(ia, oldMove, oldGap);
        }
        return ia;
    }

    /**
     * the add-ons' wires and RTM's own wire, the nearer one per pantograph; the merged target is
     * also kept as a float in {@link #pantographTarget} (NaN: no wire over that pantograph)
     */
    private int[] mergePantographTargets(int[] ia, float[] oldMove, double[] oldGap) {
        int[] out = java.util.Arrays.copyOf(ia, Math.max(ia.length, 2));
        for (int i = 0; i < 2; ++i) {
            PantographTargets.Target t = PantographTargets.query(this, i);
            if (t != null && (Double.isNaN(oldGap[i]) || t.gap() <= oldGap[i])) {
                float m = Math.max(0.0F, Math.min(1.0F, t.movement()));
                out[i] = Math.round(m * MAX_PANTOGRAPH_MOVE);
                this.pantographTarget[i] = m;
            } else {
                this.pantographTarget[i] = oldMove[i];
            }
        }
        return out;
    }

    @Environment(EnvType.CLIENT)
    public float getCouplerYaw(int dir) {
        EntityTrainBase conTrain = this.getConnectedTrain(dir);
        if (conTrain == null) {
            return 0.0F;
        } else {
            float dif = NGTMath.getAngleD(this.getZ(), this.getX(), conTrain.getZ(), conTrain.getX());
            float angle = NGTMath.wrapAngle(dif - (this.getYRot() + (dir == 0 ? 0.0F : 180.0F)));
            return angle + (Math.abs(angle) > 90.0F ? 180.0F : 0.0F);
        }
    }

    /** RTM: the brake release sound on every car of the formation (server); strong = released to N or power */
    public void rtmrPlayFormationBrakeRelease(boolean isStrong) {
        Arrays.stream(getFormation().entries)
                .filter(Objects::nonNull)
                .map(entry -> entry.train)
                .filter(Objects::nonNull)
                .forEach(train -> train.playBrakeReleaseSound(isStrong));
    }

    protected void playBrakeReleaseSound(boolean isStrong) {
        ModelSetTrain modelSet = this.getResourceState().getResourceSet();
        String sound = isStrong ? modelSet.getConfig().sound_BrakeRelease : modelSet.getConfig().sound_BrakeRelease2;
        if (sound != null) {
            RTMCore.proxy.playSound(this, sound, 1.0F, 1.0F);
        }
    }

    protected void updateSpeed() {
        if (!this.onRail) {
            return;
        }

        // a formation with a detached bogie or a lifted body does not move
        if (tw.com.c_trec.rtmr.entity.train.ext.CarMaintenanceState.used && this.isControlCar() && !this.level().isClientSide
                && this.formation != null && tw.com.c_trec.rtmr.api.train.BogieMaintenance.isImmobilized(this.formation)) {
            if (this.getSpeed() != 0.0F) {
                this.setSpeed(0.0F);
            }
            return;
        }

        // the effective command; the lever unless an automatic system takes part (getEffectiveNotch() == getNotch()
        // then, as before)
        int i = this.getEffectiveNotch();
        float f = this.getSpeed();

        // 1.12: an empty "if (passenger == null || !(passenger instanceof EntityPlayer || passenger instanceof EntityMotorman))"

        boolean flag = true;

        if (i < 0) {
            int max = i < 0 ? i * -18 : 0;
            if (this.brakeCount < max) {
                ++this.brakeCount;
                if (this.level().isClientSide) {
                    --this.brakeAirCount;
                }
            } else if (this.brakeCount > max) {
                this.brakeCount -= (this.brakeCount - max > 1) ? 2 : 1;
            }
        } else if (i >= 0) {
            if (this.brakeCount > 0) {
                if (f <= 0.0F) {
                    flag = false;
                }
                this.brakeCount -= 2;
            } else if (this.brakeCount < 0) {
                this.brakeCount = 0;
            }
        }

        if (this.isControlCar() && flag && !this.level().isClientSide) {
            ModelSetTrain modelsettrain = this.getResourceState().getResourceSet();
            float f1 = EnumNotch.getAcceleration(i, Math.abs(f), modelsettrain.getConfig(), this);
            // add-on traction / brake factors (none: f1 untouched). The call above stays
            // as it is: RealityCatenary's TractionMixin redirects it
            f1 = tw.com.c_trec.rtmr.api.train.TrainPowerHooks.applyForceFactor(this, i, Math.abs(f), f1);
            byte dir = this.getVehicleState(TrainState.TrainStateType.Role);
            if ((dir == TrainState.Role_Back.data && f > 0) || (dir == TrainState.Role_Front.data && f < 0)) {
                f1 = Math.abs(f1);
            }
            if (dir == TrainState.Role_Back.data) {
                f1 *= -1;
            }
            if (i >= 0) {
                float f2;
                if (this.getXRot() == 0.0F) {
                    float f3 = -modelsettrain.getConfig().deccelerations[0];
                    f2 = f > 0.0F ? f3 : (f < 0.0F ? -f3 : 0.0F);
                } else {
                    float f5 = 0.0125F;
                    float f4 = this.getTrainDirection() == 0 ? f5 : -f5;
                    f2 = NGTMath.sin(this.getXRot()) * f4;
                }

                f = f + (f1 - f2);
            } else {
                f = f + f1;
            }

            this.setSpeed(f);
        }
    }

    /**
     * 1.12 Entity#setPositionAndRotation, overridden by trains: position and rotation only (no prev values)
     */
    public void setPositionAndRotation(double x, double y, double z, float yaw, float pitch) {
        this.setPos(x, y, z);
        this.setRotation(yaw, pitch);
    }

    @Override
    protected void setRotation(float yaw, float pitch) {
        this.setYRot(NGTMath.wrapAngle(yaw));
        this.setXRot(NGTMath.wrapAngle(pitch));
    }

    @Override
    public void move(MoverType type, net.minecraft.world.phys.Vec3 movement) {
        if (!this.onRail) {
            super.move(type, movement);
        }
    }

    @Override
    public void push(double par1, double par3, double par5) {
        // 1.12 addVelocity: empty
    }

    public double getDefaultDistanceToConnectedTrain(EntityTrainBase par1) {
        ModelSetVehicleBase<TrainConfig> modelSet0 = this.getResourceState().getResourceSet();
        ModelSetVehicleBase<TrainConfig> modelSet1 = par1.getResourceState().getResourceSet();
        if (modelSet0 != null && modelSet1 != null) {
            double d0 = modelSet0.getConfig().trainDistance;
            double d1 = modelSet1.getConfig().trainDistance;
            return d0 + d1;
        }
        return 20.25D;
    }

    public boolean inConnectableRange(EntityTrainBase par1) {
        double d0 = this.getDefaultDistanceToConnectedTrain(par1);
        return this.distanceToSqr(par1) <= d0 * d0;
    }

    @Override
    public Vec3 getRiderPos(Entity passenger) {
        // + the lift offset of BogieMaintenance (0 = as before)
        return super.getRiderPos(passenger).add(0.0D, this.getMountedYOffset() + this.liftOffset, 0.0D);
    }

    @Override
    protected int getRiderPosIndex() {
        return this.getCabDirection();
    }

    /**
     * 1.12 Entity#getMountedYOffset
     */
    public double getMountedYOffset() {
        return (double) (this.getBbHeight() + 1.1875F - 0.93F);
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
                Player player = (Player) par1.getEntity();
                if (!this.level().isClientSide && PermissionManager.INSTANCE.hasPermission(player, RTMCore.EDIT_VEHICLE)
                        && !tw.com.c_trec.rtmr.api.train.TrainEvents.fireBreak(player, this)) { // add-on break handlers
                    if (!player.getAbilities().instabuild) {
                        int damage = 0;
                        ModelSetTrain model = this.getResourceState().getResourceSet();
                        if (model != null) {
                            String type = model.getConfig().getSubType();
                            damage = type.equals("DC") ? 0 : (type.equals("EC") ? 1 : (type.equals("CC") ? 2 : 3));
                        }
                        this.spawnAtLocation(ItemUtil.create(RTMItem.itemtrain, 1, damage), 0.0F);
                    }
                    this.setDead();
                }
                return true;
            }
        }
        return false;
    }

    protected boolean interactTrain(EntityBogie bogie, Player player) {
        if (this.getFirstPassenger() != null && !this.getFirstPassenger().equals(player)) {
            return true;
        }

        if (!this.level().isClientSide) {
            ItemStack itemstack = player.getInventory().getSelected();
            if (!itemstack.isEmpty()) {
                if (itemstack.getItem() == RTMItem.crowbar) {
                    this.concatenation(bogie, player);
                } else if (tw.com.c_trec.rtmr.item.flattening.ItemFlattening.isFamily(itemstack, RTMItem.itemMotorman)) {
                    if (this.isMaintenanceImmobilized()) {
                        sendMountBlocked(player); // see canAddPassenger
                    } else {
                        this.mountMotorman(bogie, player, itemstack);
                    }
                } else if (itemstack.getItem() == RTMItem.paddle) {
                    NGTLog.sendChatMessage(player, "UUID:" + this.getUUID().toString() + "(bogie, found train)");
                }
            } else {
                int id1 = bogie.getBogieId();
                if (id1 >= 0) {
                    if (this.isMaintenanceImmobilized()) {
                        sendMountBlocked(player); // see canAddPassenger
                    } else {
                        this.mountEntityToTrain(player, id1);
                    }
                }
            }
        }
        return true;
    }

    /**
     * nobody gets on a car with a detached bogie or a lifted body (riders already on
     * board stay; forced mounts such as loading a saved rider are not affected). Without an add-on: as before.
     */
    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return !this.isMaintenanceImmobilized() && super.canAddPassenger(passenger);
    }

    /** the action bar hint when a mount is refused for maintenance */
    public static void sendMountBlocked(Player player) {
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.rtm.maintenance.no_mount"), true);
    }

    protected void concatenation(EntityBogie bogie, Player player) {
        int id1 = bogie.getBogieId();
        if (id1 >= 0) {
            if (this.getConnectedTrain(id1) == null) {
                if (bogie.isActivated) {
                    if (this.getNotch() == 0) {
                        this.setTrainDirection(id1);
                        this.setNotch(1);
                        NGTLog.sendChatMessage(player, "message.train.start_auto_concatenation");
                    } else {
                        NGTLog.sendChatMessage(player, "message.train.already_concatenation_mode");
                    }
                } else {
                    bogie.isActivated = true;
                    NGTLog.sendChatMessage(player, "message.train.concatenation_mode");
                }
            } else {
                this.formation.onDisconnectedTrain(this, id1);
                NGTLog.sendChatMessage(player, "message.train.deconcatenation");
            }
        }
    }

    protected void mountMotorman(EntityBogie bogie, Player player, ItemStack stack) {
        int id1 = bogie.getBogieId();
        if (id1 >= 0) {
            jp.ngt.rtm.entity.npc.EntityMotorman motorman = new jp.ngt.rtm.entity.npc.EntityMotorman(this.level(), player);
            motorman.moveTo(this.getX(), this.getY(), this.getZ(), 0.0F, 0.0F);
            if (this.level().addFreshEntity(motorman)) {
                this.mountEntityToTrain(motorman, id1);
                stack.shrink(1);
            }
        }
    }

    private void mountEntityToTrain(Entity entity, int direction) {
        if (this.isControlCar()) {
            this.setTrainDirection(direction);
            if (this.formation != null && this.formation.size() > 1) {
                byte data = this.getVehicleState(TrainState.TrainStateType.Role);
                byte newData = this.getCabDirection() == this.getTrainDirection() ? data : (byte) (data ^ 2);
                this.setTrainStateData_NoSync(TrainState.TrainStateType.Role, newData);
            }
        }

        setCabDirection(direction);
        entity.startRiding(this);
    }

    @Override
    protected void removePassengerFromVehicle(Entity passenger) {
        // a driver gets off from the 1.12.2 height, where the server has every driver, whatever DriverHeight the client
        // uses: the floor holds only feet within a step of it, and the 1.7.10 height can be out of that reach
        double lowered = getLegacyYOffset(passenger) - this.getDriverYOffset(passenger);
        if (lowered != 0.0D) {
            passenger.setPos(passenger.getX(), passenger.getY() + lowered, passenger.getZ());
        }
        Entity entity = this.getBogie(this.getTrainDirection());
        if (entity == null || this.distanceToSqr(entity) > 15.0D * 15.0D) {
            entity = this;
        }
        this.fixRiderPosOnDismount(passenger, entity);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        // add-on interaction handlers first (none registered: unchanged)
        InteractionResult hooked = tw.com.c_trec.rtmr.api.train.TrainEvents.fireInteract(player, hand, this, null);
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
        if (player.isShiftKeyDown()) {
            if (this.level().isClientSide) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectEntityModel, player.level(), this.getId(), 0, 0);
            }
            return true;
        }

        if (NGTUtil.isEquippedItem(player, RTMItem.paddle)) {
            if (!this.level().isClientSide) {
                NGTLog.sendChatMessage(player, "UUID:" + this.getUUID().toString() + "(train)");
            }
            return true;
        }
        return false;
    }

    @Override
    public void updateResourceState() {
        jp.apple.appleextended.compat.ReplaySyncManager.syncModel(this, true);

        super.updateResourceState();
        this.updateTrainSize();
    }

    private void updateTrainSize() {
        TrainConfig cfg = this.getResourceState().getResourceSet().getConfig();
        float[][] bogiePos = cfg.getBogiePos();
        float hBogieZ = Math.abs(bogiePos[0][2] - bogiePos[1][2]) * 0.5F;
        float td2 = (float) (cfg.trainDistance / 3.0D * 2.0D);
        float width = hBogieZ < td2 ? hBogieZ : td2;
        if (width < TRAIN_WIDTH) {
            this.setSize(width, TRAIN_HEIGHT);
            if (this.existBogies()) {
                this.getBogie(0).setBogieSize(width, TRAIN_HEIGHT);
                this.getBogie(1).setBogieSize(width, TRAIN_HEIGHT);
            }
        }
    }

    public void connectTrain(EntityBogie par1, EntityBogie par2) {
        if (!this.level().isClientSide && par2.getTrain() != null) {
            int i = par1.getBogieId();
            int j = par2.getBogieId();
            if (i >= 0 && j >= 0 && this.getConnectedTrain(i) == null && par2.getTrain().formation != null) {
                this.formation.connectTrain(this, par2.getTrain(), i, j, par2.getTrain().formation);
                RTMCore.proxy.playSound(par1, "block.anvil.place", 2.0F, 1.0F);
                Player entityplayer = null;
                if (this.getFirstPassenger() instanceof Player) {
                    entityplayer = (Player) this.getFirstPassenger();
                } else if (par2.getTrain().getFirstPassenger() instanceof Player) {
                    entityplayer = (Player) par2.getTrain().getFirstPassenger();
                }

                if (entityplayer != null) {
                    NGTLog.sendChatMessage(entityplayer, "message.train.concatenated");
                }
            }
        }
    }

    @Override
    public float getSpeed() {
        return this.getEntityData().get(TRAIN_SPEED);
    }

    @Override
    public void setSpeed(float par1) {
        if (!this.level().isClientSide && this.isControlCar() && this.formation != null) {
            this.formation.setSpeed(par1);
        }
    }

    public void setSpeed_NoSync(float par1) {
        this.getEntityData().set(TRAIN_SPEED, par1);
    }

    public void stopTrain(boolean changeSpeed) {
        if (this.formation != null) {
            this.setEmergencyBrake();
            if (changeSpeed) {
                this.setSpeed(0.0F);
            }
        }
    }

    public boolean isControlCar() {
        byte role = this.getVehicleState(TrainState.TrainStateType.Role);
        return role == TrainState.Role_Front.data || role == TrainState.Role_Back.data;
    }

    public boolean existBogies() {
        return this.getBogie(0) != null && this.getBogie(1) != null;
    }

    public int getBogieEntityId(int bogieId) {
        EntityDataAccessor<Integer> key = bogieId == 0 ? BOGIE_ID0 : BOGIE_ID1;
        return this.getEntityData().get(key);
    }

    public void setBogieEntityId(int bogieId, int entityId) {
        EntityDataAccessor<Integer> key = bogieId == 0 ? BOGIE_ID0 : BOGIE_ID1;
        this.getEntityData().set(key, Integer.valueOf(entityId));
    }

    public EntityBogie getBogie(int bogieId) {
        return this.bogieController.getBogie(this, bogieId);
    }

    public EntityTrainBase getConnectedTrain(int par1) {
        if (this.formation != null) {
            FormationEntry entry = this.formation.getEntry(this);
            if (entry == null) {
                return null;
            }
            int pos = entry.entryId;
            int dif = (par1 == 0) ? -1 : 1;
            if (entry.dir == 1) {
                dif *= -1;
            }
            pos += dif;
            if (pos < 0 || pos >= this.formation.size()) {
                return null;
            }
            FormationEntry connected = this.formation.get(pos);
            if (connected != null) {
                return connected.train;
            }
        }
        return null;
    }

    @Override
    public Formation getFormation() {
        return this.formation;
    }

    public void setFormation(Formation par1) {
        this.formation = par1;
    }

    public int getCabDirection() {
        return this.getEntityData().get(CAB_DIRECTION) ? 1 : 0;
    }

    private void setCabDirection(int direction) {
        this.getEntityData().set(CAB_DIRECTION, direction != 0);
    }

    public int getTrainDirection() {
        return this.getVehicleState(TrainState.TrainStateType.Direction);
    }

    public void setTrainDirection(int par1) {
        par1 = TrainState.TrainStateType.Direction.clap((byte) par1, this);
        if (this.formation == null) {
            this.setTrainDirection_NoSync((byte) par1);
        } else {
            this.formation.setTrainDirection((byte) par1, this);
        }
    }

    public void setTrainDirection_NoSync(byte par1) {
        super.setVehicleState(TrainStateType.Direction, par1);
        int id2 = 1 - par1;
        if (id2 < 2) {
            if (this.existBogies()) {
                this.getBogie(par1).setFront(true);
                this.getBogie(id2).setFront(false);
            }
        }
    }

    public int getNotch() {
        return this.getVehicleState(TrainStateType.Notch);
    }

    // ---- automatic systems (docs/en_us/train-control.md) ----

    /**
     * The notch the train runs by (both sides): the lever ({@link #getNotch}) unless an automatic system (ATS / ATC / ATO
     * ...) takes part, then the car notch of the effective command (between two notches: braking rounds to the
     * stronger notch, power down, at least P1). Pack scripts that compute their own physics read this instead of
     * getNotch() to follow the automatic systems.
     */
    public int getEffectiveNotch() {
        if (this.rtmrScriptNotch != Integer.MIN_VALUE) {
            return this.rtmrScriptNotch;
        }
        int packed = this.getEntityData().get(RTMR_CONTROL);
        return packed == 0 ? this.getNotch() : tw.com.c_trec.rtmr.train.control.ControlResult.notchOf(packed);
    }

    /** effective traction, 0..1 of the car's highest power notch */
    public float getPowerRatio() {
        int packed = this.getEntityData().get(RTMR_CONTROL);
        if (packed != 0) {
            return tw.com.c_trec.rtmr.train.control.ControlResult.powerRatioOf(packed);
        }
        int notch = this.getNotch();
        int max = this.getResourceState().getResourceSet().getConfig().getPowerNotchCount();
        return notch > 0 && max > 0 ? Math.min(1.0F, (float) notch / max) : 0.0F;
    }

    /** effective service brake, 0..1 of the car's highest service brake; 1 under EB */
    public float getBrakeRatio() {
        int packed = this.getEntityData().get(RTMR_CONTROL);
        if (packed != 0) {
            return tw.com.c_trec.rtmr.train.control.ControlResult.brakeRatioOf(packed);
        }
        int notch = this.getNotch();
        if (notch >= 0) {
            return 0.0F;
        }
        tw.com.c_trec.rtmr.train.control.CarProfile p = this.getResourceState().getResourceSet().getConfig().getControlProfile();
        if (notch <= p.emergencyNotch) {
            return 1.0F;
        }
        return p.serviceBrakes > 0 ? Math.min(1.0F, (float) -notch / p.serviceBrakes) : 0.0F;
    }

    /** true under the emergency brake (the lever's or an automatic system's) */
    public boolean isEffectiveEmergencyBrake() {
        int packed = this.getEntityData().get(RTMR_CONTROL);
        if (packed != 0) {
            return tw.com.c_trec.rtmr.train.control.ControlResult.emergencyOf(packed);
        }
        int eb = this.getResourceState().getResourceSet().getConfig().getEmergencyNotch();
        return eb < 0 && this.getNotch() <= eb;
    }

    /** the channel deciding the effective command ("" = the driver's lever) */
    public String getControlSource() {
        return this.getEntityData().get(RTMR_CONTROL) != 0 ? this.getEntityData().get(RTMR_CONTROL_SOURCE) : "";
    }

    /** true while any automatic system takes part */
    public boolean isControlActive() {
        return this.getEntityData().get(RTMR_CONTROL) != 0;
    }

    /**
     * pack scripts (server): a request of the script's channel for its own formation (TrainControl): {@code steps} are
     * the automatic steps (default +35 power .. -34 brake, -35 EB), {@code kind} PROTECTION / AUTOMATIC / ASSIST, the
     * request lasts {@code ttl} ticks (&lt;= 0: until released). The channel is named after the pack. A misuse is
     * reported once and ignored.
     */
    public boolean requestControl(String channel, String kind, int steps, int ttl) {
        return tw.com.c_trec.rtmr.train.control.ControlTicker.scriptRequest(this, channel, kind,
                tw.com.c_trec.rtmr.api.train.TrainControl.Command.steps(steps), ttl);
    }

    /** pack scripts: as {@link #requestControl}, as ratios: brake &gt; 0 = service brake 0..1, else power 0..1 */
    public boolean requestControlRatio(String channel, String kind, float power, float brake, int ttl) {
        return tw.com.c_trec.rtmr.train.control.ControlTicker.scriptRequest(this, channel, kind, brake > 0.0F
                ? tw.com.c_trec.rtmr.api.train.TrainControl.Command.brake(brake)
                : tw.com.c_trec.rtmr.api.train.TrainControl.Command.power(power), ttl);
    }

    /** pack scripts: as {@link #requestControl}, a notch of this car itself (its EB notch = EB) */
    public boolean requestControlNotch(String channel, String kind, int notch, int ttl) {
        return tw.com.c_trec.rtmr.train.control.ControlTicker.scriptRequest(this, channel, kind,
                tw.com.c_trec.rtmr.api.train.TrainControl.Command.carNotch(notch), ttl);
    }

    /** pack scripts: an emergency brake on a PROTECTION channel */
    public boolean requestControlEmergency(String channel, int ttl) {
        return tw.com.c_trec.rtmr.train.control.ControlTicker.scriptRequest(this, channel, "PROTECTION",
                tw.com.c_trec.rtmr.api.train.TrainControl.Command.emergency(), ttl);
    }

    /** pack scripts: removes the script channel's request */
    public void releaseControl(String channel) {
        tw.com.c_trec.rtmr.train.control.ControlTicker.scriptRelease(this, channel);
    }

    /** RTM (EnumNotch, server): the control car's effective command of this tick, null = the lever */
    public tw.com.c_trec.rtmr.train.control.ControlResult getControlResult() {
        return this.rtmrControlResult;
    }

    /** RTM (ControlPhysics): getEffectiveNotch() returns {@code notch} until set back; returns the previous value */
    public int setScriptNotch(int notch) {
        int prev = this.rtmrScriptNotch;
        this.rtmrScriptNotch = notch;
        return prev;
    }

    /** RTM (ControlTicker) */
    public void rtmrSetControlResult(tw.com.c_trec.rtmr.train.control.ControlResult result) {
        this.rtmrControlResult = result;
    }

    /** RTM (ControlTicker) */
    public int rtmrControlPacked() {
        return this.getEntityData().get(RTMR_CONTROL);
    }

    /** RTM (ControlTicker, server): the synced effective command (only sent when it changes) */
    public void rtmrSetControlSync(int packed, String source) {
        if (this.getEntityData().get(RTMR_CONTROL) != packed) {
            this.getEntityData().set(RTMR_CONTROL, packed);
        }
        String s = source != null ? source : "";
        if (!this.getEntityData().get(RTMR_CONTROL_SOURCE).equals(s)) {
            this.getEntityData().set(RTMR_CONTROL_SOURCE, s);
        }
    }

    /** RTM (ControlTicker) */
    public tw.com.c_trec.rtmr.train.control.ControlRequests rtmrControlRequests(boolean create) {
        if (this.rtmrControlRequests == null && create) {
            this.rtmrControlRequests = new tw.com.c_trec.rtmr.train.control.ControlRequests();
        }
        return this.rtmrControlRequests;
    }

    /** RTM (ControlTicker) */
    public tw.com.c_trec.rtmr.train.control.ControlRuntime rtmrControlRuntime(boolean create) {
        if (this.rtmrControlRuntime == null && create) {
            this.rtmrControlRuntime = new tw.com.c_trec.rtmr.train.control.ControlRuntime(this.getNotch());
        }
        return this.rtmrControlRuntime;
    }

    /** RTM (ControlTicker) */
    public void rtmrDropControlRuntime() {
        this.rtmrControlRuntime = null;
    }

    /** RTM: RTM's ATS holds the emergency brake (protection channel "rtm:ats") */
    public boolean rtmrIsAtsLatched() {
        return this.rtmrAtsLatched;
    }

    /** RTM (ControlTicker) */
    public void rtmrSetAtsLatched(boolean latched) {
        this.rtmrAtsLatched = latched;
    }

    @Environment(EnvType.CLIENT)
    public void syncNotch(int notchInc) {
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, "notch:" + notchInc, this));
        jp.ngt.rtm.entity.npc.macro.MacroRecorder.INSTANCE.recNotch(this.level(), notchInc);
    }

    /** a train controller's lever: the notch itself, not a step from the one this client last heard of */
    @Environment(EnvType.CLIENT)
    public void syncLeverNotch(int notch) {
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, PacketNotice.LEVER_NOTCH + notch, this));
    }

    public boolean addNotch(Entity driver, int par2) {
        if (par2 != 0) {
            int i = this.getNotch();
            if (this.setNotch(i + par2)) {
                // KaizPatchX behavior: sound_Notch when set (KaizPatchX EntityTrainBase.java:1024)
                String customNotchSound = this.getResourceState().getResourceSet().getConfig().sound_Notch;
                RTMCore.proxy.playSound(driver, customNotchSound != null ? customNotchSound : "rtm:sounds/train/lever.ogg", 1.0F, 1.0F);
                return true;
            }
        }

        return false;
    }

    public boolean setNotch(int par1) {
        if (this.isControlCar() && this.getResourceState().getResourceSet().getConfig().isNotchInRange(par1)) {
            int i = this.getNotch();
            if (i != par1) {
                super.setVehicleState(TrainState.TrainStateType.Notch, (byte) par1);

                // while an automatic system took part last tick, the release sound follows the effective command
                // instead (ControlTicker#tick); otherwise as before
                if (i < 0 && par1 - i > 0 && !this.level().isClientSide && this.rtmrControlResult == null) {
                    this.rtmrPlayFormationBrakeRelease(par1 >= 0);
                }
                return true;
            }
        }

        return false;
    }

    public void setEmergencyBrake() {
        int prevNotch = this.getNotch();
        int EB_NOTCH = -(this.getResourceState().getResourceSet().getConfig().deccelerations.length - 1);
        if (prevNotch != EB_NOTCH) {
            this.setVehicleState(TrainState.TrainStateType.Notch, (byte) EB_NOTCH);
        }
    }

    public int getSignal() {
        return this.getVehicleState(TrainStateType.Signal);
    }

    public void setSignal(int par1) {
        int signal = this.getSignal();
        if (par1 > 0 && signal != -1) {
            this.setSignal2(par1);

            if (par1 == 1 && this.getSpeed() > 0.0F && !this.isControlPowerCut()) { // control power
                ++this.atsCount;
            }
        }
    }

    public void setSignal2(int par1) {
        if (par1 == -1) {
            this.atsCount = 0;
        }

        super.setVehicleState(TrainStateType.Signal, (byte) par1);
    }

    @Override
    public void setVehicleState(TrainStateType type, byte data) {
        // a notch is clamped to the car's own range (KaizPatchX); AppleExtended wrapped
        // every state at -8..5, so E259's EB (-9) became P5 and P6 became EB. Other states wrap as before
        byte b = type == TrainStateType.Notch ? type.clap(data, this)
                : data < type.min ? type.max : (data > type.max ? type.min : data);
        if (type == TrainStateType.Door && this.isControlPowerCut()) {
            // the doors cannot be opened / closed without control power
            return;
        }
        if (this.formation != null) {
            this.formation.setTrainStateData(type, b, this);
        }
    }

    public void setTrainStateData_NoSync(TrainStateType type, byte data) {
        super.setVehicleState(type, data);
    }

    /**
     * 1.7.10 / KaizPatchX script API (KaizPatchX EntityTrainBase.java:1102).
     * KaizPatchX behavior: script-callable alias
     */
    public TrainState getTrainState(int id) {
        return TrainState.getState(id, this.getTrainStateData(id));
    }

    /**
     * 1.7.10 / KaizPatchX script API (KaizPatchX EntityTrainBase.java:1116): asks the server to set the state
     * (PacketSetTrainState), same as {@link #syncVehicleState}.
     * KaizPatchX behavior: script-callable alias
     */
    @Environment(EnvType.CLIENT)
    public void syncTrainStateData(int id, byte data) {
        this.syncVehicleState(TrainState.getStateType(id), data);
    }

    @Environment(EnvType.CLIENT)
    @Override
    protected boolean useInteriorLight() {
        return this.getVehicleState(TrainStateType.InteriorLight) > 0;
    }

    @Override
    public float getMoveDir() {
        int i = this.getTrainDirection();
        if (this.getBogie(i) != null) {
            boolean b0 = this.getBogie(i).isFront();
            return ((i == 0 && b0) || (i == 1 && !b0)) ? 1.0F : -1.0F;
        }
        return 1.0F;
    }

    @Override
    public float getVehicleYOffset() {
        // + the lift offset of BogieMaintenance (render, collision objects, pantographs; 0 = as before)
        return TRAIN_HEIGHT + this.liftOffset;
    }

    @Override
    public ItemStack getPickResult() {
        return ItemTrain.convertFormationAsItem(this);
    }

    private Ticket ticket;
    private final Set<ChunkPos> loadedChunks = new LinkedHashSet<>();
    private int prevChunkCoordX = Integer.MIN_VALUE;
    private int prevChunkCoordZ = Integer.MIN_VALUE;
    private int prevChunkLoaderRadius = Integer.MIN_VALUE;

    private void updateChunks() {
        if (this.isChunkLoaderEnable()) {
            this.forceChunkLoading();
        } else {
            this.releaseTicket();
        }

        this.prevChunkCoordX = this.chunkPosition().x;
        this.prevChunkCoordZ = this.chunkPosition().z;
        this.prevChunkLoaderRadius = this.getVehicleState(TrainState.TrainStateType.ChunkLoader);
    }

    @Override
    public boolean isChunkLoaderEnable() {
        return this.getVehicleState(TrainStateType.ChunkLoader) > 0;
    }

    private void releaseTicket() {
        this.loadedChunks.clear();
        if (this.ticket != null) {
            ForgeChunkManager.releaseTicket(this.ticket);
            this.ticket = null;
        }
    }

    private boolean requestTicket() {
        Ticket ticket = RTMChunkManager.INSTANCE.getNewTicket(this.level(), Type.ENTITY);
        if (ticket != null) {
            ticket.getModData();
            ticket.bindEntity(this);
            this.setChunkTicket(ticket);
            return true;
        } else {
            NGTLog.debug("[RTM] Failed to get ticket (Chunk Loader)");
            return false;
        }
    }

    @Override
    public void setChunkTicket(Ticket par1) {
        if (this.ticket != par1) {
            ForgeChunkManager.releaseTicket(this.ticket);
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
            int chunkLoaderRadius = this.getVehicleState(TrainState.TrainStateType.ChunkLoader);
            boolean radiusChanged = chunkLoaderRadius != this.prevChunkLoaderRadius;
            boolean moved = x != this.prevChunkCoordX || z != this.prevChunkCoordZ;

            if (this.ticket == null && !this.requestTicket()) {
                return;
            }

            if (!radiusChanged && !moved && !this.loadedChunks.isEmpty()) {
                return;
            }

            this.setupChunks(x, z);

            int chunkLoadSquareRadius = chunkLoaderRadius * 2 + 1;
            this.ticket.setChunkListDepth(Math.min(chunkLoadSquareRadius * chunkLoadSquareRadius, ForgeChunkManager.getMaxChunkDepthFor("rtm")));

            for (ChunkPos chunkpos : this.loadedChunks) {
                ForgeChunkManager.forceChunk(this.ticket, chunkpos);
            }

            ChunkPos chunkpos1 = new ChunkPos(x, z);
            ForgeChunkManager.forceChunk(this.ticket, chunkpos1);
        }
    }

    private void setupChunks(int xChunk, int zChunk) {
        int rad = this.getVehicleState(TrainStateType.ChunkLoader);
        RTMChunkManager.INSTANCE.getChunksAround(this.loadedChunks, xChunk, zChunk, rad);
    }
}
