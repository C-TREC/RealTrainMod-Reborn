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

package jp.ngt.rtm.entity;

import jp.ngt.ngtlib.entity.EntityCustom;
import jp.ngt.ngtlib.network.PacketNBT;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.ScriptExecuter;
import jp.ngt.rtm.modelpack.modelset.ModelSetMachine;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 1.12 EntityInstalledObject (bumping post, ATC, train detector).
 * <p>
 * Name mapping: 1.12 {@code getCollisionBoundingBox() = box} (solid for other entities) is 1.20
 * {@link #canBeCollidedWith()}; 1.12 {@code canBeCollidedWith} (ray trace target) is 1.20 {@link #isPickable()}.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class EntityInstalledObject extends EntityCustom implements IResourceSelector {
    private ResourceState<ModelSetMachine> state = new ResourceState<>(this.getSubType(), this);
    private ScriptExecuter executer = new ScriptExecuter();

    public float rotationRoll;

    public EntityInstalledObject(EntityType<?> type, Level world) {
        super(type, world);
    }

    /** 1.12 Entity#shouldRenderInPass */
    public boolean shouldRenderInPass(int pass) {
        return pass >= 0;
    }

    @Override
    protected void defineSynchedData() {
        // 1.12 entityInit: empty
    }

    @Override
    public void syncData() {
        this.updateResourceState();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        this.readEntityFromNBT(nbt);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        this.writeEntityToNBT(nbt);
    }

    protected void readEntityFromNBT(CompoundTag nbt) {
        this.state.readFromNBT(nbt.getCompound("State"));
        this.rotationRoll = nbt.getFloat("RotationRoll");
    }

    protected void writeEntityToNBT(CompoundTag nbt) {
        nbt.put("State", this.state.writeToNBT());
        nbt.putFloat("RotationRoll", this.rotationRoll);
    }

    @Override
    public boolean canBeCollidedWith() {
        return true; // 1.12 getCollisionBoundingBox() = getEntityBoundingBox()
    }

    @Override
    public boolean isPushable() {
        return false; // 1.12 canBePushed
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
        super.onUpdate();

        if (!this.level().isClientSide) {
            this.executer.execScript(this);
        }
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
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectEntityModel, player.level(), this.getId(), 0, 0);
            }
            return true;
        }
        return true;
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
            if (par1.getEntity() instanceof Player) {
                if (!this.level().isClientSide) {
                    this.markHurt();
                    Player entityplayer = (Player) par1.getEntity();
                    if (!entityplayer.getAbilities().instabuild) {
                        this.dropItems();
                    }
                    // 1.12 World#playSound(x, y, z, ..., distanceDelay) is client only (empty on the server world),
                    // so this break sound never played; 1.20 Level#playLocalSound is the same no-op on the server.
                    this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), SoundEvents.STONE_BREAK,
                            SoundSource.BLOCKS, 1.0F, 1.0F, true);
                    this.setDead();
                }
                return true;
            }
            return false;
        }
    }

    protected abstract void dropItems();

    @Override
    public void move(MoverType type, net.minecraft.world.phys.Vec3 movement) {
    }

    @Override
    public void push(double par1, double par3, double par5) {
        // 1.12 addVelocity: empty
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int par9, boolean teleport) {
        // 1.12 setPositionAndRotationDirect (client): setPosition + setRotation
        this.setPos(x, y, z);
        this.setYRot(yaw % 360.0F);
        this.setXRot(pitch % 360.0F);
    }

    /*=====================================================================================*/

    @Override
    public ResourceState<ModelSetMachine> getResourceState() {
        return this.state;
    }

    @Override
    public void updateResourceState() {
        if (this.level() == null || !this.level().isClientSide) {
            PacketNBT.sendToClient(this);
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getId(), jp.ngt.rtm.network.PacketSelectResource.ENTITY_Y, 0}; // port: was -1
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        this.updateResourceState();
        return true;
    }

    protected abstract ResourceType getSubType();
}
