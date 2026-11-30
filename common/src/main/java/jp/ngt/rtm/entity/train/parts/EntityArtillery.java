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
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.RTMSound;
import jp.ngt.rtm.entity.EntityBullet;
import jp.ngt.rtm.entity.FirearmController;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.item.ItemAmmunition;
import jp.ngt.rtm.item.ItemAmmunition.BulletType;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.FirearmConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetFirearm;
import jp.ngt.rtm.network.PacketNotice;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 1.12 bugs kept: loading a shell plays its sound with the client-only World#playSound on the server (silent).
 */
public class EntityArtillery extends EntityCargoWithModel<ModelSetFirearm> {
    public static final EntityDataAccessor<Integer> AMMO = SynchedEntityData.<Integer>defineId(EntityArtillery.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Float> B_PITCH = SynchedEntityData.<Float>defineId(EntityArtillery.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> B_YAW = SynchedEntityData.<Float>defineId(EntityArtillery.class, EntityDataSerializers.FLOAT);

    private int recoilCount;
    private int ammoCount;

    public final FirearmController controller = new FirearmController();

    public EntityArtillery(EntityType<? extends EntityArtillery> type, Level par1) {
        super(type, par1);
        this.setSize(3.0F, 2.5F);
    }

    public EntityArtillery(Level par1) {
        this(RTMEntity.type(EntityArtillery.class), par1);
    }

    public EntityArtillery(Level par1, ItemStack itemStack, int x, int y, int z) {
        super(RTMEntity.type(EntityArtillery.class), par1, itemStack, x, y, z);
    }

    public EntityArtillery(Level par1, EntityVehicleBase par2, ItemStack par3, float[] par4Pos, byte id) {
        super(RTMEntity.type(EntityArtillery.class), par1, par2, par3, par4Pos, id);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(AMMO, Integer.valueOf(-1));
        this.entityData.define(B_PITCH, Float.valueOf(0.0F));
        this.entityData.define(B_YAW, Float.valueOf(0.0F));
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        super.readEntityFromNBT(nbt);
        this.setBarrelYaw(nbt.getFloat("barrelYaw"));
        this.setBarrelPitch(nbt.getFloat("barrelPitch"));
        this.setAmmo(nbt.getInt("ammo"));
    }

    @Override
    protected void readCargoFromNBT(CompoundTag nbt) {
        super.readCargoFromNBT(nbt);
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);
        nbt.putFloat("barrelYaw", this.getBarrelYaw());
        nbt.putFloat("barrelPitch", this.getBarrelPitch());
        nbt.putInt("ammo", this.hasAmmo());
    }

    @Override
    protected void writeCargoToNBT(CompoundTag nbt) {
        super.writeCargoToNBT(nbt);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();

        if (this.recoilCount > 0) {
            --this.recoilCount;
        }

        if (this.ammoCount > 0) {
            if (this.recoilCount <= 0) {
                BulletType type = BulletType.getBulletType(this.hasAmmo());
                boolean b = this.level().isClientSide ? this.fireOnClient(type) : this.fireOnServer(type);
                this.recoilCount = this.getResourceState().getResourceSet().getConfig().rateOfFire;
                --this.ammoCount;
            }
        } else {
            if (!this.level().isClientSide && this.ammoCount == 0 && this.hasAmmo() >= 0) {
                this.setAmmo(-1);
            }
        }

        if (this.getPassengers().isEmpty()) {
            this.controller.onUpdate(this);
        } else {
            Entity ridden = this.getPassengers().get(0);
            float yaw = NGTMath.wrapAngle(-ridden.getYRot() - this.getYRot());
            this.setBarrelYaw(yaw);
            this.setBarrelPitch(ridden.getXRot());
        }
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
        this.updatePassenger(passenger);
    }

    /** 1.12 Entity#updatePassenger */
    public void updatePassenger(Entity passenger) {
        if (this.hasPassenger(passenger)) {
            FirearmConfig cfg = this.getResourceState().getResourceSet().getConfig();
            Vec3 v31 = PooledVec3.create(cfg.playerPos[0], cfg.playerPos[1], cfg.playerPos[2]);
            v31 = v31.rotateAroundX(this.getXRot());
            v31 = v31.rotateAroundY(this.getYRot());
            Vec3 v32 = v31.add(this.getX(), this.getY(), this.getZ());
            passenger.setPos(v32.getX(), v32.getY() + EntityVehicleBase.getLegacyYOffset(passenger), v32.getZ());
        }
    }

    /** 1.12 RTMTickHandlerClient (render tick end) while the player rides this artillery */
    public void updateYawAndPitch(Player player) {
        FirearmConfig cfg = this.getResourceState().getResourceSet().getConfig();
        float speed = 0.0F;
        float riderYaw = NGTMath.wrapAngle(-player.getYRot() - this.getYRot());
        float yaw = this.getBarrelYaw();

        {
            speed = cfg.rotationSpeedY;
            yaw += (riderYaw - yaw) * speed;

            if (yaw > cfg.yaw[0]) {
                yaw = cfg.yaw[0];
            }

            if (yaw < cfg.yaw[1]) {
                yaw = cfg.yaw[1];
            }

            player.setYRot(-yaw - this.getYRot());
            player.yRotO = player.getYRot();
        }

        float riderPitch = player.getXRot();
        float pitch = this.getBarrelPitch();

        {
            speed = cfg.rotationSpeedX;
            pitch += (riderPitch - pitch) * speed;

            if (pitch > -cfg.pitch[1]) {
                pitch = -cfg.pitch[1];
            }

            if (pitch < -cfg.pitch[0]) {
                pitch = -cfg.pitch[0];
            }

            player.setXRot(pitch);
            player.xRotO = pitch;
        }
    }

    @Override
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        if (super.processInitialInteract(player, hand)) {
            return true;
        }

        if (this.isVehicle()) { // 1.12 isBeingRidden
            return true;
        } else {
            ItemStack itemstack = player.getInventory().getSelected();
            if (itemstack != null) {
                int type = this.getAmmoType(ItemUtil.getMetadata(itemstack));
                if (itemstack.getItem() instanceof ItemAmmunition && type >= 0) {
                    if (!this.level().isClientSide) {
                        if (this.hasAmmo() < 0 || this.hasAmmo() == type) {
                            if (-this.ammoCount < this.getResourceState().getResourceSet().getConfig().magazineSize) {
                                this.setAmmo(type);
                                SoundEvent sound = SoundEvents.GRASS_PLACE;
                                // 1.12 World#playSound(x, y, z, ..., distanceDelay): client only, silent on the server
                                this.level().playLocalSound(this.getX(), this.getY(), this.getZ(),
                                        sound, SoundSource.BLOCKS, 1.0F, 0.8F, false);
                                itemstack.shrink(1);
                                --this.ammoCount;
                            }
                        }
                    }
                    return true;
                } else if (itemstack.getItem() == RTMItem.paddle) {
                    if (!this.level().isClientSide) {
                        if (this.hasAmmo() >= 0) {
                            this.fire(player, BulletType.getBulletType(this.hasAmmo()), -this.ammoCount);
                        }
                    }
                    return true;
                }
            }

            if (!this.level().isClientSide) {
                player.startRiding(this);
            }
            return true;
        }
    }

    public void onFireKeyDown(Player player) {
        for (int i = 0; i < player.getInventory().items.size(); ++i) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack != null && tw.com.c_trec.rtmr.item.flattening.ItemFlattening.isFamily(stack, RTMItem.bullet)) {
                int type = this.getAmmoType(ItemUtil.getMetadata(stack));
                if (type >= 0) {
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                        if (stack.getCount() <= 0) {
                            player.getInventory().setItem(i, ItemStack.EMPTY);
                        }
                    }

                    if (!this.level().isClientSide) {
                        this.fire(player, BulletType.getBulletType(type), 1);
                    }
                    return;
                }
            }
        }
    }

    public boolean fire(@Nullable Player player, BulletType type, int count) {
        if (player != null && !PermissionManager.INSTANCE.hasPermission(player, RTMCore.USE_CANNON)) {
            return false;
        }

        this.setAmmo(type.id);
        int max = this.getResourceState().getResourceSet().getConfig().magazineSize;
        if (count > max) {
            count = max;
        }
        this.ammoCount = count;
        RTMCore.NETWORK_WRAPPER.sendToAll(new PacketNotice(PacketNotice.Side_CLIENT, "fire," + count, this));
        return true;
    }

    /** client: PacketNotice "fire,count" */
    public void onFirePacket(String msg) {
        this.ammoCount = Integer.valueOf(msg.split(",")[1]);
    }

    protected boolean fireOnServer(BulletType type) {
        FirearmConfig cfg = this.getResourceState().getResourceSet().getConfig();
        Vec3 vMuzzle = PooledVec3.create(cfg.muzzlePos[0] - cfg.modelPartsX.pos[0], cfg.muzzlePos[1] - cfg.modelPartsX.pos[1], cfg.muzzlePos[2] - cfg.modelPartsX.pos[2]);
        vMuzzle = vMuzzle.rotateAroundX(-this.getBarrelPitch());
        vMuzzle = vMuzzle.add(cfg.modelPartsX.pos[0] - cfg.modelPartsY.pos[0], cfg.modelPartsX.pos[1] - cfg.modelPartsY.pos[1], cfg.modelPartsX.pos[2] - cfg.modelPartsY.pos[2]);
        vMuzzle = vMuzzle.rotateAroundY(this.getBarrelYaw());
        vMuzzle = vMuzzle.add(cfg.modelPartsY.pos[0] - cfg.modelPartsN.pos[0], cfg.modelPartsY.pos[1] - cfg.modelPartsN.pos[1], cfg.modelPartsY.pos[2] - cfg.modelPartsN.pos[2]);
        vMuzzle = vMuzzle.rotateAroundY(this.getYRot());
        vMuzzle = vMuzzle.add(this.getX(), this.getY(), this.getZ());

        Vec3 vBolt = PooledVec3.create(cfg.modelPartsBarrel.pos[0] - cfg.modelPartsX.pos[0], cfg.modelPartsBarrel.pos[1] - cfg.modelPartsX.pos[1], cfg.modelPartsBarrel.pos[2] - cfg.modelPartsX.pos[2]);
        vBolt = vBolt.rotateAroundX(-this.getBarrelPitch());
        vBolt = vBolt.add(cfg.modelPartsX.pos[0] - cfg.modelPartsY.pos[0], cfg.modelPartsX.pos[1] - cfg.modelPartsY.pos[1], cfg.modelPartsX.pos[2] - cfg.modelPartsY.pos[2]);
        vBolt = vBolt.rotateAroundY(this.getBarrelYaw());
        vBolt = vBolt.add(cfg.modelPartsY.pos[0] - cfg.modelPartsN.pos[0], cfg.modelPartsY.pos[1] - cfg.modelPartsN.pos[1], cfg.modelPartsY.pos[2] - cfg.modelPartsN.pos[2]);
        vBolt = vBolt.rotateAroundY(this.getYRot());
        vBolt = vBolt.add(this.getX(), this.getY(), this.getZ());

        double mX = vMuzzle.getX() - vBolt.getX();
        double mY = vMuzzle.getY() - vBolt.getY();
        double mZ = vMuzzle.getZ() - vBolt.getZ();

        EntityBullet entity = new EntityBullet(this.level(), this, type, vMuzzle.getX(), vMuzzle.getY(), vMuzzle.getZ(), mX, mY, mZ);
        this.level().addFreshEntity(entity);

        return true;
    }

    /** client side of a shot: sound / particles */
    protected boolean fireOnClient(BulletType type) {
        FirearmConfig cfg = this.getResourceState().getResourceSet().getConfig();
        Vec3 vMuzzle = PooledVec3.create(cfg.muzzlePos[0] - cfg.modelPartsX.pos[0], cfg.muzzlePos[1] - cfg.modelPartsX.pos[1], cfg.muzzlePos[2] - cfg.modelPartsX.pos[2]);
        vMuzzle = vMuzzle.rotateAroundX(-this.getBarrelPitch());
        vMuzzle = vMuzzle.add(cfg.modelPartsX.pos[0] - cfg.modelPartsY.pos[0], cfg.modelPartsX.pos[1] - cfg.modelPartsY.pos[1], cfg.modelPartsX.pos[2] - cfg.modelPartsY.pos[2]);
        vMuzzle = vMuzzle.rotateAroundY(this.getBarrelYaw());
        vMuzzle = vMuzzle.add(cfg.modelPartsY.pos[0] - cfg.modelPartsN.pos[0], cfg.modelPartsY.pos[1] - cfg.modelPartsN.pos[1], cfg.modelPartsY.pos[2] - cfg.modelPartsN.pos[2]);
        vMuzzle = vMuzzle.rotateAroundY(this.getYRot());
        vMuzzle = vMuzzle.add(this.getX(), this.getY(), this.getZ());

        if (type == BulletType.rocket) {
            this.level().playLocalSound(vMuzzle.getX(), vMuzzle.getY(), vMuzzle.getZ(),
                    SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 1.0F, 1.0F, false);
        } else if (type == BulletType.cannon_40cm || type == BulletType.cannon_Atomic) {
            for (int i = 0; i < 6; ++i) {
                double xRand = this.level().random.nextDouble() * 2.0D - 1.0D;
                double yRand = this.level().random.nextDouble() * 2.0D - 1.0D;
                double zRand = this.level().random.nextDouble() * 2.0D - 1.0D;
                this.level().addParticle(ParticleTypes.EXPLOSION, vMuzzle.getX() + xRand, vMuzzle.getY() + yRand, vMuzzle.getZ() + zRand, 0.0D, 0.0D, 0.0D);
                this.level().playLocalSound(vMuzzle.getX() + xRand, vMuzzle.getY() + yRand, vMuzzle.getZ() + zRand,
                        SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 1.0F, 1.0F, false);
            }
        } else {
            RTMCore.proxy.playSound(this, RTMSound.GUN, RTMConfig.gunSoundVol, 1.0F);
        }

        return true;
    }

    public float getRecoil() {
        return (float) this.recoilCount / (float) this.getResourceState().getResourceSet().getConfig().rateOfFire;
    }

    public float getBarrelYaw() {
        return this.entityData.get(B_YAW);
    }

    public void setBarrelYaw(float par1) {
        if (!this.level().isClientSide) {
            par1 = Mth.wrapDegrees(par1);
            FirearmConfig cfg = this.getResourceState().getResourceSet().getConfig();
            if (par1 > cfg.yaw[0]) {
                par1 = cfg.yaw[0];
            }

            if (par1 < cfg.yaw[1]) {
                par1 = cfg.yaw[1];
            }
            this.entityData.set(B_YAW, par1);
        }
    }

    public float getBarrelPitch() {
        return this.entityData.get(B_PITCH);
    }

    public void setBarrelPitch(float par1) {
        if (!this.level().isClientSide) {
            par1 = Mth.wrapDegrees(par1);
            FirearmConfig cfg = this.getResourceState().getResourceSet().getConfig();
            if (par1 > -cfg.pitch[1]) {
                par1 = -cfg.pitch[1];
            }

            if (par1 < -cfg.pitch[0]) {
                par1 = -cfg.pitch[0];
            }
            this.entityData.set(B_PITCH, par1);
        }
    }

    public void setAmmo(int par1) {
        this.entityData.set(AMMO, Integer.valueOf(par1));
    }

    public int hasAmmo() {
        return this.entityData.get(AMMO);
    }

    public int getAmmoType(int par1) {
        int i0 = par1 / 4;
        if (par1 % 4 == 0 && (i0 == 0 || i0 == 5)) {
            return i0;
        }
        return -1;
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.FIREARM;
    }

    @Override
    public void updateResourceState() {
        super.updateResourceState();
        this.setBarrelYaw(0.0F);
        this.setBarrelPitch(0.0F);
    }

    @Override
    protected ItemStack getItem() {
        return ItemUtil.create(RTMItem.itemCargo, 1, 1);
    }
}
