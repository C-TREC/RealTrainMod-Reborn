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

import tw.com.c_trec.rtmr.entity.EntityBulletClient;
import tw.com.c_trec.rtmr.entity.LegacyBlockMaterial;

import jp.ngt.ngtlib.NGTCore;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMEntity;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import jp.ngt.rtm.item.ItemAmmunition.BulletType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Optional;

/**
 * 参考 : 初速 拳銃:340m/s, 徹甲弾:1800m/s ･･･ここでの処理とは関係ない
 * <p>
 * port notes (1.12 EntityArrow -> 1.20 {@link AbstractArrow}; the 1.12 update is reproduced, AbstractArrow#tick is not
 * used):
 * <ul>
 * <li>1.12 {@code shootingEntity} is the {@link #shootingEntity} field (server only, as 1.12: the spawn packet does
 * not carry the shooter, see {@link #getAddEntityPacket}); it is also set as the 1.20 owner on the server.</li>
 * <li>1.12 kept the hit block position in shorts xTile/yTile/zTile starting at (-1, -1, -1), which was always air in
 * 1.12 (y < 0). 1.20 worlds have blocks there, so "no tile yet" is tracked by {@link #hasTile}.</li>
 * <li>1.12 Material checks: {@link LegacyBlockMaterial}.</li>
 * <li>NBT "inTile" is the 1.12 numeric block id (byte) of the landing block ({@link LegacyBlocks}); blocks that did
 * not exist in 1.12 are written as 0 (air). port: "inTileName" (the 1.20.4 block id) is saved beside it and read first:
 * 1.12 kept any landing block through save / load by its world id, the 1.12 id table alone loses modded blocks
 * (RTM rails...) and the flattened ones (lime wool read back as white wool), which made bullets stuck in them fall out
 * after a reload. The world converter writes it for old bullets (inTile through the world's Forge id table).</li>
 * </ul>
 * 1.12 bugs kept: the ground check tests the block-local collision box against the world position (so it only fires
 * near the world origin); the landing block of a hit is taken from the previous tile; the cached bullet type is only
 * filled once read; {@code onHitEntity} tests the cached type (null before the first {@link #getBulletType()} of a
 * landing); the atomic bullet replaces the block whatever its hardness ({@code if (...) ;}); the explosion sound of
 * the atomic bullet never plays (client-only playSound called on the server).
 */
public class EntityBullet extends AbstractArrow {
    private static final EntityDataAccessor<Byte> BREAKABLE = SynchedEntityData.<Byte>defineId(EntityBullet.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> AMMO_TYPE = SynchedEntityData.<Byte>defineId(EntityBullet.class, EntityDataSerializers.BYTE);

    private static final int LIFE_ON_GROUND = 400;
    private static final int LIFE_IN_AIR = 1200;

    private BulletType type;

    /** 1.12 EntityArrow#shootingEntity */
    public Entity shootingEntity;

    private int tileX = -1;
    private int tileY = -1;
    private int tileZ = -1;
    /** port: false while (tileX, tileY, tileZ) is the 1.12 initial (-1, -1, -1) (always air in 1.12) */
    private boolean hasTile;
    private Block landingBlock;
    private boolean inGround;
    private int ticksInGround;
    private int ticksInAir;

    public EntityBullet(EntityType<? extends EntityBullet> type, Level world) {
        super(type, world);
        // 1.12 setBulletSize(): the type is not known yet here, so always setSize(0.05F, 0.05F) (the registered size)
        // 1.12 client: setRenderDistanceWeight(10.0D) (AbstractArrow#shouldRenderAtSqrDistance uses the same factor)
    }

    public EntityBullet(Level world) {
        this(RTMEntity.type(EntityBullet.class), world);
    }

    //EntityArtillery
    public EntityBullet(Level world, Entity shooter, BulletType type, double x, double y, double z, double mX, double mY, double mZ) {
        this(world);
        this.setShooter(shooter);
        this.setBulletType(type);
        this.setPos(x, y, z);

        float speed = (type == BulletType.rocket) ? 1.25F : 10.0F;
        this.setDeltaMovement(mX, mY, mZ);
        this.shoot(mX, mY, mZ, speed, 0.0F);
    }

    //ItemGun
    public EntityBullet(Level world, LivingEntity shooter, float speed, BulletType type) {
        this(world);
        this.setShooter(shooter);
        this.setBulletType(type);

        this.setLocationAndAngles(shooter.getX(), shooter.getY() + (double) shooter.getEyeHeight(), shooter.getZ(), shooter.getYRot(), shooter.getXRot());
        float yawRad = NGTMath.toRadians(this.getYRot());
        float pitchRad = NGTMath.toRadians(this.getXRot());
        double mX = (double) (-Mth.sin(yawRad) * Mth.cos(pitchRad));
        double mZ = (double) (Mth.cos(yawRad) * Mth.cos(pitchRad));
        double mY = (double) (-Mth.sin(pitchRad));
        this.setDeltaMovement(mX, mY, mZ);
        this.shoot(mX, mY, mZ, speed, 1.0F);
    }

    //ItemGun(NPC)
    public EntityBullet(Level world, LivingEntity shooter, LivingEntity target, float speed, BulletType type) {
        this(world);
        this.setShooter(shooter);
        this.setBulletType(type);

        double posY = shooter.getY() + (double) shooter.getEyeHeight() - 0.10000000149011612D;
        this.setPosRaw(this.getX(), posY, this.getZ()); // 1.12: this.posY = ... (field only)
        double d0 = target.getX() - shooter.getX();
        double d1 = target.getBoundingBox().minY + (double) (target.getBbHeight() / 3.0F) - posY;
        double d2 = target.getZ() - shooter.getZ();
        double distance = NGTMath.firstSqrt(d0 * d0 + d2 * d2);

        if (distance >= 1.0E-7D) {
            float f2 = (float) (NGTMath.toDegrees(Math.atan2(d2, d0))) - 90.0F;
            float f3 = (float) (-(NGTMath.toDegrees(Math.atan2(d1, distance))));
            double d4 = d0 / distance;
            double d5 = d2 / distance;
            this.setLocationAndAngles(shooter.getX() + d4, posY, shooter.getZ() + d5, f2, f3);
            this.shoot(d0, d1, d2, speed, 1.0F);
        }
    }

    private void setShooter(Entity shooter) {
        this.shootingEntity = shooter;
        this.setOwner(shooter);
    }

    /** 1.12 Entity#setLocationAndAngles: position (and previous position) + yaw / pitch, previous rotation unchanged */
    private void setLocationAndAngles(double x, double y, double z, float yaw, float pitch) {
        this.setPosRaw(x, y, z);
        this.xo = x;
        this.yo = y;
        this.zo = z;
        this.xOld = x;
        this.yOld = y;
        this.zOld = z;
        this.setYRot(yaw);
        this.setXRot(pitch);
        this.setPos(x, y, z);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(BREAKABLE, Byte.valueOf((byte) 0));
        this.entityData.define(AMMO_TYPE, Byte.valueOf((byte) -1));
    }

    /** 1.12 (FML entity spawn packet): the client does not know the shooter */
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this, 0);
    }

    //保存しないようにしようとしたが、無理だった
    /*@Override
    public boolean writeToNBTOptional(NBTTagCompound nbt)
    {
    	return false;
    }*/

    @Override
    public void addAdditionalSaveData(CompoundTag nbt) {
        this.writeEntityToNBT(nbt);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag nbt) {
        this.readEntityFromNBT(nbt);
    }

    public void writeEntityToNBT(CompoundTag nbt) {
        nbt.putShort("xTile", (short) this.tileX);
        nbt.putShort("yTile", (short) this.tileY);
        nbt.putShort("zTile", (short) this.tileZ);
        nbt.putShort("life", (short) this.ticksInGround);
        nbt.putByte("inTile", (byte) getLegacyId(this.landingBlock));
        if (this.landingBlock != null) {
            nbt.putString("inTileName", net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(this.landingBlock).toString());
        }
        nbt.putByte("inGround", (byte) (this.inGround ? 1 : 0));
        nbt.putByte("canBreak", (byte) (this.getCanBreakBlock() ? 1 : 0));
        nbt.putByte("bulletType", this.getBulletType().id);
    }

    public void readEntityFromNBT(CompoundTag nbt) {
        this.tileX = nbt.getShort("xTile");
        this.tileY = nbt.getShort("yTile");
        this.tileZ = nbt.getShort("zTile");
        this.hasTile = !(this.tileX == -1 && this.tileY == -1 && this.tileZ == -1);
        this.ticksInGround = nbt.getShort("life");
        net.minecraft.resources.ResourceLocation name = nbt.contains("inTileName", net.minecraft.nbt.Tag.TAG_STRING)
                ? net.minecraft.resources.ResourceLocation.tryParse(nbt.getString("inTileName")) : null;
        if (name != null) {
            this.landingBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(name); // unknown: air
        } else {
            LegacyBlocks.LegacyBlock legacy = LegacyBlocks.byId(nbt.getByte("inTile") & 255);
            this.landingBlock = legacy != null ? legacy.getBlock() : Blocks.AIR;
        }
        this.inGround = nbt.getByte("inGround") == 1;
        this.setCanBreakBlock(nbt.getByte("canBreak") == 1);
        this.setBulletType(BulletType.getBulletType(nbt.getByte("bulletType")));
    }

    /** 1.12 Block.getIdFromBlock (null: 0) */
    private static int getLegacyId(Block block) {
        if (block == null) {
            return 0;
        }
        LegacyBlocks.LegacyBlock legacy = LegacyBlocks.blockOf(block.defaultBlockState());
        return legacy != null ? legacy.id : 0;
    }

    @Override
    public void shoot(double par1, double par3, double par5, float par7, float par8) {
        double f2 = Math.sqrt(par1 * par1 + par3 * par3 + par5 * par5);
        double d0 = (double) par7 / f2;
        par1 *= d0;
        par3 *= d0;
        par5 *= d0;
        this.setDeltaMovement(par1, par3, par5);
        float f3 = (float) NGTMath.firstSqrt(par1 * par1 + par5 * par5);
        this.setYRot((float) (NGTMath.toDegrees(Math.atan2(par1, par5))));
        this.yRotO = this.getYRot();
        this.setXRot((float) (NGTMath.toDegrees(Math.atan2(par3, f3))));
        this.xRotO = this.getXRot();
        this.ticksInGround = 0;

        if (this.shootingEntity != null) {
            double recoilCoe = 0.01D;
            this.shootingEntity.setDeltaMovement(this.shootingEntity.getDeltaMovement().subtract(par1 * recoilCoe, par3 * recoilCoe, par5 * recoilCoe));
            this.shootingEntity.hurtMarked = true; // 1.12 velocityChanged
        }
    }

    /** 1.12 setPositionAndRotationDirect (client) */
    @Override
    public void lerpTo(double par1, double par3, double par5, float par7, float par8, int par9, boolean teleport) {
        this.setPos(par1, par3, par5);
        this.setYRot(par7 % 360.0F);
        this.setXRot(par8 % 360.0F);
    }

    /** 1.12 setVelocity (client) */
    @Override
    public void lerpMotion(double par1, double par3, double par5) {
        this.setDeltaMovement(par1, par3, par5);

        if (this.xRotO == 0.0F && this.yRotO == 0.0F) {
            float f = (float) NGTMath.firstSqrt(par1 * par1 + par5 * par5);
            this.setYRot((float) (NGTMath.toDegrees(Math.atan2(par1, par5))));
            this.setXRot((float) (NGTMath.toDegrees(Math.atan2(par3, (double) f))));
            this.xRotO = this.getXRot();
            this.yRotO = this.getYRot();
            this.setLocationAndAngles(this.getX(), this.getY(), this.getZ(), this.getYRot(), this.getXRot());
            this.ticksInGround = 0;
        }
    }

    private BlockState getTileState() {
        return this.hasTile ? this.level().getBlockState(new BlockPos(this.tileX, this.tileY, this.tileZ)) : Blocks.AIR.defaultBlockState();
    }

    @Override
    public void tick() {
        this.onUpdate();
    }

    /** 1.12 EntityBullet#onUpdate */
    public void onUpdate() {
        this.baseTick(); // 1.12 onEntityUpdate

        if (this.level().isClientSide) {
            EntityBulletClient.updateClient(this);
        }

        Vec3 motion = this.getDeltaMovement();
        double motionX = motion.x;
        double motionY = motion.y;
        double motionZ = motion.z;

        if (this.xRotO == 0.0F && this.yRotO == 0.0F) {
            float f = (float) NGTMath.firstSqrt(motionX * motionX + motionZ * motionZ);
            this.setYRot((float) (NGTMath.toDegrees(Math.atan2(motionX, motionZ))));
            this.yRotO = this.getYRot();
            this.setXRot((float) (NGTMath.toDegrees(Math.atan2(motionY, (double) f))));
            this.xRotO = this.getXRot();
        }

        BlockPos pos = new BlockPos(this.tileX, this.tileY, this.tileZ);
        BlockState state = this.getTileState();
        if (!state.isAir()) {
            // 1.12 bug kept: getCollisionBoundingBox is block local (0..1), compared with the world position
            VoxelShape shape = state.getCollisionShape(this.level(), pos);
            if (!shape.isEmpty()) {
                AABB aabb = shape.bounds();
                if (aabb.contains(new Vec3(this.getX(), this.getY(), this.getZ()))) {
                    this.inGround = true;
                }
            }
        }

        if (this.inGround) {
            if (state.getBlock() == this.landingBlock) {
                ++this.ticksInGround;
                if (!this.level().isClientSide && this.ticksInGround >= LIFE_ON_GROUND) {
                    this.setDead();
                }
                this.onLanding(this.tileX, this.tileY, this.tileZ);
            } else {
                this.inGround = false;
                this.ticksInGround = 0;
                this.ticksInAir = 0;
            }
        } else {
            ++this.ticksInAir;
            if (!this.level().isClientSide && this.ticksInAir >= LIFE_IN_AIR) {
                this.setDead();
            }

            Vec3 vecPos = new Vec3(this.getX(), this.getY(), this.getZ());
            Vec3 vec3 = new Vec3(this.getX() + motionX, this.getY() + motionY, this.getZ() + motionZ);
            // 1.12 rayTraceBlocks(from, to, stopOnLiquid false, ignoreBlockWithoutBoundingBox true, false)
            BlockHitResult blockHit = this.level().clip(new ClipContext(vecPos, vec3, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            boolean blockHitFound = blockHit.getType() != HitResult.Type.MISS;
            Vec3 hitVec = blockHitFound ? blockHit.getLocation() : null;
            vec3 = new Vec3(this.getX() + motionX, this.getY() + motionY, this.getZ() + motionZ);

            if (blockHitFound)//ブロックをすり抜けないように
            {
                vec3 = new Vec3(hitVec.x, hitVec.y, hitVec.z);
            }

            Entity hitEntity = null;
            // 1.12 AxisAlignedBB#expand(1, 1, 1): grows towards +x, +y, +z only
            List<Entity> list = this.level().getEntities(this,
                    this.getBoundingBox().move(motionX, motionY, motionZ).expandTowards(1.0D, 1.0D, 1.0D));
            if (!list.isEmpty()) {
                Vec3 vecPos2 = new Vec3(this.getX(), this.getY(), this.getZ());
                double d0 = 0.0D;
                for (Entity entity : list) {
                    boolean flag = true;
                    if (entity.equals(this.shootingEntity))//撃った人には当たらないように
                    {
                        flag = false;
                    }

                    if (entity.isPickable() && flag) { // 1.12 canBeCollidedWith
                        AABB aabb = entity.getBoundingBox().expandTowards(0.5D, 0.5D, 0.5D);
                        Optional<Vec3> mop1 = aabb.clip(vecPos2, vec3);
                        if (mop1.isPresent()) {
                            double d1 = vecPos2.distanceTo(mop1.get());
                            if (d1 < d0 || d0 == 0.0D) {
                                hitEntity = entity;
                                d0 = d1;
                            }
                        }
                    }
                }
            }

            boolean hitBlock = false;
            if (hitEntity != null) {
                // 1.12 new RayTraceResult(hitEntity)
                this.onHitEntity(hitEntity);
            } else if (blockHitFound) {
                hitBlock = true;
                this.tileX = blockHit.getBlockPos().getX();
                this.tileY = blockHit.getBlockPos().getY();
                this.tileZ = blockHit.getBlockPos().getZ();
                this.hasTile = true;
                this.landingBlock = state.getBlock(); // 1.12: the state of the previous tile
                this.inGround = true;

                if (this.landingBlock != Blocks.AIR) {
                    state.entityInside(this.level(), pos, this); // 1.12 onEntityCollidedWithBlock(world, pos, state, this)
                }
            }

            double posX, posY, posZ;
            if (hitBlock) {
                posX = hitVec.x;
                posY = hitVec.y;
                posZ = hitVec.z;
            } else {
                posX = this.getX() + motionX;
                posY = this.getY() + motionY;
                posZ = this.getZ() + motionZ;
            }
            this.setPosRaw(posX, posY, posZ);

            float f2 = (float) NGTMath.firstSqrt(motionX * motionX + motionZ * motionZ);
            float rotationYaw = (float) (NGTMath.toDegrees(Math.atan2(motionX, motionZ)));
            float rotationPitch = (float) NGTMath.toDegrees(Math.atan2(motionY, (double) f2));

            this.yRotO = Mth.wrapDegrees(this.yRotO);
            this.xRotO = Mth.wrapDegrees(this.xRotO);

            this.setXRot(this.xRotO + Mth.wrapDegrees(rotationPitch - this.xRotO) * 0.2F);
            this.setYRot(this.yRotO + Mth.wrapDegrees(rotationYaw - this.yRotO) * 0.2F);

            double d3 = 0.999D;
            if (this.isInWater()) {
                for (int l = 0; l < 4; ++l) {
                    double d4 = 0.25F;
                    this.level().addParticle(ParticleTypes.BUBBLE, posX - motionX * d4, posY - motionY * d4, posZ - motionZ * d4, motionX, motionY, motionZ);
                }
                d3 = 0.9D;
            }

            BulletType type = this.getBulletType();
            if (type == BulletType.cannon_40cm || type == BulletType.cannon_Atomic) {
                motionX *= d3;
                motionZ *= d3;
                motionY -= 0.025D;
            } else if (type == BulletType.rocket)//X,Zは加速,Yはゆるく落下
            {
                double len = Math.sqrt(motionX * motionX + motionZ * motionZ);
                double accXZ = 0.125D * (1.0D - (len / 10.0D));
                double accY = -0.01D;
                //加速:速度10に達するまで x 向き x XZ成分抽出
                motionX += accXZ * (motionX >= 0.0D ? 1.0D : -1.0D) * (Math.abs(motionX) / len);
                motionZ += accXZ * (motionZ >= 0.0D ? 1.0D : -1.0D) * (Math.abs(motionZ) / len);
                motionY += accY;
            } else {
                motionX *= d3;
                motionY *= d3;
                motionZ *= d3;
                motionY -= 0.001D;
            }
            this.setDeltaMovement(motionX, motionY, motionZ);
            this.setPos(posX, posY, posZ);

            this.checkInsideBlocks(); // 1.12 doBlockCollisions
        }
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE; // 1.12 canTriggerWalking false
    }

    public BulletType getBulletType() {
        if (this.type == null) {
            byte type = this.entityData.get(AMMO_TYPE);
            if (type < 0) {
                return BulletType.handgun_9mm;
            }
            this.type = BulletType.getBulletType(type);
        }
        return this.type;
    }

    public void setBulletType(BulletType par1) {
        this.entityData.set(AMMO_TYPE, Byte.valueOf(par1.id));
    }

    public void setCanBreakBlock(boolean par1) {
        byte b0 = this.entityData.get(BREAKABLE);
        byte b1 = (byte) (par1 ? (b0 & -2) : (b0 | 1));
        this.entityData.set(BREAKABLE, Byte.valueOf(b1));
    }

    public boolean getCanBreakBlock() {
        byte b0 = this.entityData.get(BREAKABLE);
        return (b0 & 1) == 0;
    }

    /** 1.12 Entity#setDead */
    public void setDead() {
        this.discard();
    }

    protected void onHitEntity(Entity entity) {
        if (entity.equals(this.shootingEntity)) {
            return;
        }

        //entity.setFire(5);
        float damage = this.getBulletType().damage;
        // 1.12 DamageSource.causeThrownDamage(this, shootingEntity)
        if (entity.hurt(this.damageSources().thrown(this, this.shootingEntity), damage)) {
            //this.playSound("random.bowhit", 1.0F, 1.2F / (this.rand.nextFloat() * 0.2F + 0.9F));
        }

        if (!this.level().isClientSide) {
            if (type == BulletType.cannon_40cm || type == BulletType.rocket) { // 1.12: the cached field
                // 1.12 newExplosion(this, x, y, z, 12, false, mobGriefing): terrain damage follows mobGriefing
                this.level().explode(this, entity.getX(), entity.getY(), entity.getZ(), 12.0F, false, Level.ExplosionInteraction.MOB);
            }
            this.setDead();
        }
    }

    /**
     * 着弾時のアクション
     */
    protected void onLanding(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = this.getTileState();
        Block block = state.getBlock();
        int meta = BlockUtil.getMetadata(state);

        boolean doMobGriefing = this.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        BulletType type = this.getBulletType();

        if (type == BulletType.cannon_40cm || type == BulletType.rocket) {
            if (!this.level().isClientSide) {
                float hardness = state.getDestroySpeed(this.level(), pos);
                if (block != Blocks.AIR && doMobGriefing) {
                    if (hardness >= 0.0F && hardness < 500.0F) {
                        this.level().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                    this.level().explode(this, this.getX(), this.getY(), this.getZ(), 12.0F, false, Level.ExplosionInteraction.MOB);
                }
                this.setDead();
            }
        } else if (type == BulletType.cannon_Atomic) {
            if (!this.level().isClientSide) {
                float hardness = state.getDestroySpeed(this.level(), pos);
                if (block != Blocks.AIR && hardness > 0.0F && hardness < 500.0F) ;
                {
                    BlockUtil.setBlock(this.level(), x, y, z, RTMBlock.effect, RTMCore.ATOMIC_BOM_META, 3);
                    // 1.12 World#playSound(x, y, z, ..., distanceDelay) is client only: no sound from the server
                    this.level().playLocalSound(this.getX(), this.getY(), this.getZ(),
                            SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 10.0F, 1.0F, false);
                }
                this.setDead();
            }
        } else {
            if (this.landingBlock != null && this.getCanBreakBlock()) {
                if (!RTMConfig.gunBreakBlock) {
                    BlockUtil.playBlockBreakSound(this.level(), pos, this.landingBlock, meta);
                } else if (this.isBreakableBlock(this.getBulletType(), state, x, y, z, doMobGriefing)) {
                    NGTCore.proxy.breakBlock(this.level(), x, y, z, meta);
                    if (!this.level().isClientSide) {
                        this.level().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);//world.func_147480_a()
                        this.setDead();
                    }
                } else if (this.landingBlock == Blocks.TNT) {
                    if (!this.level().isClientSide) {
                        TntBlock.explode(this.level(), pos); // 1.12 BlockTNT#explode(world, pos, state(explode=true), null)
                        this.level().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                        this.setDead();
                    }
                } else {
                    BlockUtil.playBlockBreakSound(this.level(), pos, this.landingBlock, meta);
                }
            }
        }

        this.setCanBreakBlock(false);
    }

    protected boolean isBreakableBlock(BulletType bullet, BlockState block, int x, int y, int z, boolean doMobGriefing) {
        LegacyBlockMaterial mat = LegacyBlockMaterial.of(block);
        if (bullet == BulletType.handgun_9mm) {
            switch (mat) {
                case LEAVES: case PLANTS: case VINE: case CIRCUITS: case CARPET: case GLASS: case REDSTONE_LIGHT: case CORAL:
                case SNOW: case CRAFTED_SNOW: case CACTUS: case CAKE:
                    return doMobGriefing;
                default:
                    break;
            }
        } else if (bullet == BulletType.rifle_12_7mm) {
            // 1.12 getExplosionResistance(entity) (= resistance / 5) is the 1.20 explosion resistance
            if (block.getDestroySpeed(this.level(), new BlockPos(x, y, z)) < 5.0F && block.getBlock().getExplosionResistance() <= 6.0F) {
                return doMobGriefing;
            }
        } else {
            switch (mat) {
                case WOOD: case LEAVES: case PLANTS: case VINE: case CIRCUITS: case CARPET: case GLASS: case REDSTONE_LIGHT:
                case CORAL: case ICE: case PACKED_ICE: case SNOW: case CRAFTED_SNOW: case CACTUS: case CAKE:
                    return doMobGriefing;
                default:
                    break;
            }
        }
        return false;
    }

    /** 1.12 getArrowStack: null (never picked up: pickup status DISALLOWED) */
    @Override
    protected ItemStack getPickupItem() {
        return ItemStack.EMPTY;
    }

    @Override
    public void playerTouch(Player player) {
        // 1.12 EntityArrow#onCollideWithPlayer used the private EntityArrow.inGround, never set for bullets
    }

    /** 1.12 Entity#shouldRenderInPass */
    public boolean shouldRenderInPass(int pass) {
        return pass == 0 || pass == 1;
    }
}
