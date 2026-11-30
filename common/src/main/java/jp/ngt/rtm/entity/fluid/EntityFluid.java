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

package jp.ngt.rtm.entity.fluid;

import tw.com.c_trec.rtmr.entity.fluid.EntityFluidClient;

import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.entity.ILegacyCollisionBox;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.item.ItemBucketLiquid;
import jp.ngt.rtm.item.ItemPaddle;
import net.fabricmc.api.EnvType;
import dev.architectury.platform.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * Molten metal / coke / ore blob (1.12 Entity).
 * <p>
 * port notes: the 1.12 collision box (R cube centered R above the position, solid for other entities) is
 * {@link ILegacyCollisionBox} (used by Entity#collide through EntityCollisionMixin; 1.20 would use the 0.25 entity
 * box). 1.12 Material.WATER = the water block. 1.12 crash kept as a logged error: an empty fluid type (e.g. summoned
 * without NBT: FluidType.valueOf("") threw) is read as STEEL; the hacksaw "too hot" chat message was a client-only
 * call made on the server thread (shown on the integrated server, an error on a dedicated server, logged here).
 */
public class EntityFluid extends Entity implements ILegacyCollisionBox {
    private static final EntityDataAccessor<String> TYPE = SynchedEntityData.<String>defineId(EntityFluid.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> TEMP = SynchedEntityData.<Float>defineId(EntityFluid.class, EntityDataSerializers.FLOAT);

    public static final float R = 0.125F;
    public static final float SIZE = R * 2.0F;
    public static final float METABALL_RANGE = SIZE * 4.0F;
    private static final float METABALL_RANGE_SQ = METABALL_RANGE * METABALL_RANGE;
    private static AABB COLLISION_BOX = new AABB(
            R * -0.5D, R * -0.5D, R * -0.5D, R * 0.5D, R * 0.5D, R * 0.5D);

    /**
     * メタボール計算用
     */
    public final List<EntityFluid> nearFluids = new ArrayList<>();

    /**
     * Side.CLIENT 色グラデーション用、最下層のfluidとの位置差分
     */
    public float posDif;

    private int counter;
    private int airCount;
    private boolean typeErrorLogged;

    public FluidVertexHolder fluidVtx;

    public EntityFluid(EntityType<? extends EntityFluid> type, Level world) {
        super(type, world);
        // 1.12 setSize(SIZE, SIZE): the registered size
        if (world.isClientSide) {
            this.fluidVtx = new FluidVertexHolder();
        }
    }

    public EntityFluid(Level world) {
        this(jp.ngt.rtm.RTMEntity.type(EntityFluid.class), world);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(TYPE, "");
        this.entityData.define(TEMP, Float.valueOf(0.0F));
    }

    /** 1.12 getCollisionBoundingBox */
    @Override
    public AABB getLegacyCollisionBox() {
        return COLLISION_BOX.move(this.getX(), this.getY() + R, this.getZ());
    }

    @Override
    public boolean canBeCollidedWith() {
        return true; // 1.12 getCollisionBoundingBox() != null
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();//右クリックの対象にする
    }

    @Override
    protected Entity.MovementEmission getMovementEmission() {
        return Entity.MovementEmission.NONE;
    }

    // 1.12 canBeAttackedWithItem true: Entity#isAttackable default

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        this.setFluidType(nbt.getString("type"));
        this.setTemperture(nbt.getFloat("temperture"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        nbt.putString("type", this.getFluidType().toString());
        nbt.putFloat("temperture", this.getTemperature());
    }

    @Override
    public void tick() {
        super.tick(); // 1.12 super.onUpdate (onEntityUpdate)

        this.xo = this.getX();
        this.yo = this.getY();
        this.zo = this.getZ();

        this.setDeltaMovement(this.getDeltaMovement().add(0.0D, -0.03D, 0.0D));//重力

        this.calcFluidMovement();
        Vec3 m = this.getDeltaMovement();
        this.pushOutOfBlocks(this.getX() + m.x, this.getY() + m.y, this.getZ() + m.z);
        this.fixPosByBlockCollision();
        this.move(MoverType.SELF, this.getDeltaMovement());

        float f = 0.98F;
        if (this.onGround()) {
            //摩擦処理
            BlockPos underPos = new BlockPos(Mth.floor(this.getX()), Mth.floor(this.getBoundingBox().minY) - 1, Mth.floor(this.getZ()));
            BlockState underState = this.level().getBlockState(underPos);
            f *= underState.getBlock().getFriction();
        }
        m = this.getDeltaMovement();
        double my = m.y * 0.98D;
        if (this.onGround()) {
            my *= -0.9D;
        }
        this.setDeltaMovement(m.x * (double) f, my, m.z * (double) f);

        this.updateFluidState();
    }

    /**
     * 1.12 Entity#pushOutOfBlocks: inside a block, push towards the nearest side that is not a full cube.
     */
    protected boolean pushOutOfBlocks(double x, double y, double z) {
        BlockPos blockpos = BlockPos.containing(x, y, z);
        double d0 = x - (double) blockpos.getX();
        double d1 = y - (double) blockpos.getY();
        double d2 = z - (double) blockpos.getZ();

        boolean collides = false;
        for (VoxelShape shape : this.level().getBlockCollisions(null, this.getBoundingBox())) {
            if (!shape.isEmpty()) {
                collides = true;
                break;
            }
        }
        if (!collides) {
            return false;
        } else {
            Direction enumfacing = Direction.UP;
            double d3 = Double.MAX_VALUE;

            if (!this.isFullCube(blockpos.west()) && d0 < d3) {
                d3 = d0;
                enumfacing = Direction.WEST;
            }
            if (!this.isFullCube(blockpos.east()) && 1.0D - d0 < d3) {
                d3 = 1.0D - d0;
                enumfacing = Direction.EAST;
            }
            if (!this.isFullCube(blockpos.north()) && d2 < d3) {
                d3 = d2;
                enumfacing = Direction.NORTH;
            }
            if (!this.isFullCube(blockpos.south()) && 1.0D - d2 < d3) {
                d3 = 1.0D - d2;
                enumfacing = Direction.SOUTH;
            }
            if (!this.isFullCube(blockpos.above()) && 1.0D - d1 < d3) {
                d3 = 1.0D - d1;
                enumfacing = Direction.UP;
            }

            float f = this.random.nextFloat() * 0.2F + 0.1F;
            float f1 = (float) enumfacing.getAxisDirection().getStep();
            Vec3 m = this.getDeltaMovement();
            if (enumfacing.getAxis() == Direction.Axis.X) {
                this.setDeltaMovement((double) (f1 * f), m.y * 0.75D, m.z * 0.75D);
            } else if (enumfacing.getAxis() == Direction.Axis.Y) {
                this.setDeltaMovement(m.x * 0.75D, (double) (f1 * f), m.z * 0.75D);
            } else if (enumfacing.getAxis() == Direction.Axis.Z) {
                this.setDeltaMovement(m.x * 0.75D, m.y * 0.75D, (double) (f1 * f));
            }
            return true;
        }
    }

    /** 1.12 World#isBlockFullCube */
    private boolean isFullCube(BlockPos pos) {
        return this.level().getBlockState(pos).isCollisionShapeFullBlock(this.level(), pos);
    }

    protected void updateFluidState() {
        float temp = this.getTemperature();
        if (temp >= 500.0F) {
            ++this.counter;
        }

        if (this.level().isClientSide) {
            float f0 = 1.0F - this.getNormalizedTemperture();
            if (this.getFluidType() == FluidType.COKE) {
                int rand = 100 + (int) (100 * f0);
                if (this.getTemperature() > 200.0F && this.level().random.nextInt(rand) == 0) {
                    this.level().addParticle(ParticleTypes.SMOKE,
                            this.getX(), this.getY() + SIZE, this.getZ(), 0.0D, 0.125D, 0.0D);
                }
            } else if (this.getFluidType().type == FluidType.Type.LIQUID) {
                int rand = 250 + (int) (250 * f0);
                if (this.getTemperature() > 300.0F && this.level().random.nextInt(rand) == 0) {
                    this.level().addParticle(ParticleTypes.POOF, // 1.12 EXPLOSION_NORMAL
                            this.getX(), this.getY() + SIZE, this.getZ(), 0.0D, 0.125D, 0.0D);
                }
            }

            this.fluidVtx.update(this);
        } else//server
        {
            if (temp > 0.0F) {
                if (this.level().getBlockState(this.blockPosition()).is(Blocks.WATER)) { // 1.12 Material.WATER
                    temp -= 20.0F;
                } else if (this.getFluidType() != FluidType.COKE && this.level().random.nextInt(10) == 0) {
                    temp -= 1.0F;
                }

                if (temp != this.getTemperature()) {
                    this.setTemperture(temp);
                }
            }

            int max = this.getFluidType().life;
            if (max > 0 && this.counter >= max) {
                this.setDead();
            }
        }
    }

    private void calcFluidMovement() {
        this.nearFluids.clear();
        this.posDif = 0.0F;

        final double repRange = SIZE * 1.2D;
        final double repulsion = this.getFluidType().viscosity * this.getNormalizedTemperture();//斥力
        double px = this.getX();
        double py = this.getY();
        double pz = this.getZ();
        double maxDif = 0.0D;
        double accumDif = 0.0D;

        List<Entity> list = this.level().getEntities(this,
                this.getBoundingBox().inflate(METABALL_RANGE, METABALL_RANGE, METABALL_RANGE));
        for (Entity entity2 : list)//反発処理
        {
            if (entity2.isRemoved()) {
                continue;
            }

            if (entity2 instanceof EntityFluid) {
                EntityFluid entity = (EntityFluid) entity2;
                if (entity == this) {
                    continue;
                }

                double difX = px - entity.getX();
                double difY = py - entity.getY();
                double difZ = pz - entity.getZ();
                double distanceSq = this.distanceToSqr(entity);

                if (distanceSq < repRange * repRange) {
                    double distance = NGTMath.firstSqrt(distanceSq);
                    double d0 = (repRange - distance) * repulsion;
                    px += (difX / distance) * d0;
                    py += (difY / distance) * d0;
                    pz += (difZ / distance) * d0;
                }

                if (this.level().isClientSide) {
                    if (distanceSq <= METABALL_RANGE_SQ && this.getFluidType().type != FluidType.Type.SOLID) {
                        this.nearFluids.add(entity);
                        if (!this.onGround() && entity.getY() < this.getY()) {
                            double dif = this.getY() - entity.getY();
                            if (dif > maxDif) {
                                maxDif = dif;
                                accumDif = entity.posDif;
                            }
                        }
                    }
                } else {
                    if (distanceSq <= METABALL_RANGE_SQ) {
                        float temp1 = this.getTemperature();
                        float temp2 = entity.getTemperature();
                        if (temp1 > temp2) {
                            float f0 = (temp1 - temp2) * this.getFluidType().thermalConductivity;
                            temp1 -= f0;
                            temp2 += f0;
                        } else if (temp2 > temp1) {
                            float f0 = (temp2 - temp1) * entity.getFluidType().thermalConductivity;
                            temp2 -= f0;
                            temp1 += f0;
                        }
                        this.setTemperture(temp1);
                        entity.setTemperture(temp2);
                    }
                }
                this.onFluidCollide(entity);
            } else {
                this.onEntityCollideFluid(entity2);
            }
        }

        if (this.level().isClientSide) {
            this.posDif = (float) (accumDif + maxDif);
        }

        this.setDeltaMovement(this.getDeltaMovement().add(px - this.getX(), 0.0D, pz - this.getZ()));
        //this.motionY += (py - this.posY);
    }

    protected void onFluidCollide(EntityFluid fluid) {
        if (!this.level().isClientSide) {
            if (this.distanceToSqr(fluid) <= METABALL_RANGE_SQ) {
                if (fluid.getFluidType() == FluidType.IRON_ORE && fluid.getTemperature() >= FluidType.PIG_IRON.meltingPoint) {
                    int countInc = this.level().random.nextInt(2) + 2;
                    ItemBucketLiquid.setFluid(this.level(), fluid.getX(), fluid.getY(), fluid.getZ(),
                            FluidType.PIG_IRON, countInc, this.getTemperature());
                    fluid.setFluidType(FluidType.SLAG);
                    fluid.setTemperture(this.getTemperature());
                    this.counter += 2000;
                }
            }
        }
    }

    protected void onEntityCollideFluid(Entity entity) {
        if (!this.level().isClientSide) {
            if (this.distanceToSqr(entity) <= SIZE * SIZE) {
                boolean burnFlag = this.getTemperature() > 300.0F;
                if (entity instanceof ItemEntity) {
                    burnFlag = !this.addItem((ItemEntity) entity);
                }

                if (burnFlag && this.level().random.nextInt(5) == 0) {
                    entity.hurt(this.damageSources().lava(), 2.0F * this.getNormalizedTemperture());
                    entity.setSecondsOnFire(5);
                }
            }
        }
    }

    private boolean addItem(ItemEntity entity) {
        ItemStack stack = entity.getItem();

        if (RTMItem.isCoke(stack)) {
            ItemBucketLiquid.setFluid(this.level(), entity.getX(), entity.getY(), entity.getZ(),
                    FluidType.COKE, stack.getCount(), 0.0F);
            entity.discard();
            return true;
        } else if (RTMItem.isSmeltableIron(stack)) {
            ItemBucketLiquid.setFluid(this.level(), entity.getX(), entity.getY(), entity.getZ(),
                    FluidType.IRON_ORE, stack.getCount(), 0.0F);
            entity.discard();
            return true;
        }

        return false;
    }

    protected void fixPosByBlockCollision() {
        this.airCount = 0;
        Vec3 m = this.getDeltaMovement();
        double newX = this.getX() + m.x;
        double newY = this.getY() + (this.onGround() ? 0.0F : m.y);
        double newZ = this.getZ() + m.z;
        int bx = Mth.floor(newX);
        int by = Mth.floor(newY);
        int bz = Mth.floor(newZ);
        double motionX = m.x;
        double motionZ = m.z;
        for (Direction face : Direction.values()) { // 1.12 EnumFacing.VALUES: D, U, N, S, W, E
            int x = bx + face.getNormal().getX();
            int y = by + face.getNormal().getY();
            int z = bz + face.getNormal().getZ();
            boolean isAir = BlockUtil.isAir(this.level(), x, y, z);
            this.airCount += isAir ? 1 : 0;
            if (isAir && face == Direction.DOWN)//中心が接地面からはみ出ていれば落下
            {
                AABB aabb = this.getBoundingBox();
                int minX = Mth.floor(aabb.minX);
                int maxX = Mth.floor(aabb.maxX);
                int minZ = Mth.floor(aabb.minZ);
                int maxZ = Mth.floor(aabb.maxZ);
                double d0 = 0.25D;
                if (minX < bx) {
                    motionX += ((double) bx - aabb.minX) * d0;
                } else if (maxX > bx) {
                    motionX -= (aabb.maxX - (double) (bx + 1)) * d0;
                }

                if (minZ < bz) {
                    motionZ += ((double) bz - aabb.minZ) * d0;
                } else if (maxZ > bz) {
                    motionZ -= (aabb.maxZ - (double) (bz + 1)) * d0;
                }
            }
        }
        this.setDeltaMovement(motionX, m.y, motionZ);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        // 1.12 processInitialInteract true: handled (no arm swing) -> CONSUME
        return this.processInitialInteract(player, hand) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /** 1.12 Entity#processInitialInteract */
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        float temp = this.getTemperature();

        if (NGTUtil.isEquippedItem(player, Items.BUCKET) || NGTUtil.isEquippedItem(player, RTMItem.bucketLiquid)) {
            if (temp > this.getFluidType().meltingPoint) {
                return ItemBucketLiquid.pickupFluid(player, this);
            }
        } else if (NGTUtil.isEquippedItem(player, RTMItem.bellows)) {
            if (!this.level().isClientSide) {
                this.setTemperture(temp - 10.0F);
            }
            return true;
        } else if (NGTUtil.isEquippedItem(player, RTMItem.paddle)) {
            if (!this.level().isClientSide) {
                ItemPaddle.pushPull(player, this, -1.0F);
            }
            return true;
        } else if (NGTUtil.isEquippedItem(player, Items.FLINT_AND_STEEL)) {
            if (!this.level().isClientSide && this.getFluidType() == FluidType.COKE) {
                if (this.getTemperature() < 500.0F) {
                    this.setTemperture(500.0F);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float strength) {
        return this.attackEntityFrom(source, strength);
    }

    /** 1.12 Entity#attackEntityFrom */
    public boolean attackEntityFrom(DamageSource source, float strength) {
        if (!this.level().isClientSide && (source.getDirectEntity() instanceof Player)) {
            Player player = (Player) source.getEntity();
            Item item = null;
            if (NGTUtil.isEquippedItem(player, RTMItem.iron_hacksaw)) {
                if (this.getTemperature() <= 100.0F) {
                    if (this.getFluidType() == FluidType.STEEL) {
                        item = RTMItem.steel_ingot;
                    } else if (this.getFluidType() == FluidType.PIG_IRON) {
                        item = Items.IRON_INGOT;
                    } else if (this.getFluidType() == FluidType.SLAG) {
                        item = Items.COBBLESTONE;
                    } else if (this.getFluidType() == FluidType.IRON_ORE) {
                        item = Items.IRON_ORE; // also for deepslate ore / raw iron (user decision 2026-11-14)
                    }
                } else {
                    String msg = String.format("Temperture is too hot ! (%5.1f)", this.getTemperature());
                    if (Platform.getEnv() == EnvType.CLIENT) {
                        EntityFluidClient.showChatMessage(msg);
                    } else {
                        RTMCore.LOGGER.error("EntityFluid: client-only chat message on a dedicated server (1.12 error): {}", msg);
                    }
                    return true;
                }
            } else if (NGTUtil.isEquippedItem(player, RTMItem.paddle)) {
                ItemPaddle.pushPull(player, this, 1.0F);
                return true;
            }

            if (item == null) {
                if (this.getFluidType() == FluidType.COKE) {
                    item = RTMItem.coke;
                }
            }

            if (item != null) {
                player.getMainHandItem().hurtAndBreak(1, player, p -> p.broadcastBreakEvent(InteractionHand.MAIN_HAND));
                player.spawnAtLocation(new ItemStack(item, 1), 1.0F);
                this.setDead();
            }
        }
        return true;
    }

    /** 1.12 Entity#setDead */
    public void setDead() {
        this.discard();
    }

    /** 1.12 Entity#shouldRenderInPass */
    public boolean shouldRenderInPass(int pass) {
        return pass == 0 || pass == 1;
    }

    public float getNormalizedLife() {
        int max = this.getFluidType().life;
        return max > 0 ? ((float) (max - this.counter) / (float) max) : 1.0F;
    }

    public FluidType getFluidType() {
        String s = this.entityData.get(TYPE);
        try {
            return FluidType.valueOf(s);
        } catch (IllegalArgumentException e) {
            if (!this.typeErrorLogged) {
                this.typeErrorLogged = true;
                RTMCore.LOGGER.error("EntityFluid: fluid type '{}' (1.12 IllegalArgumentException), read as STEEL", s);
            }
            return FluidType.STEEL;
        }
    }

    private void setFluidType(String type) {
        if (type == null || type.isEmpty()) {
            type = FluidType.STEEL.toString();
        }
        this.entityData.set(TYPE, type);
    }

    public void setFluidType(FluidType type) {
        this.setFluidType(type.toString());
        this.counter = 0;
    }

    public float getTemperature() {
        return this.entityData.get(TEMP);
    }

    public float getNormalizedTemperture() {
        float temp = this.getTemperature();
        if (temp > this.getFluidType().meltingPoint) {
            return 1.0F;
        }
        return temp / this.getFluidType().meltingPoint;
    }

    public void setTemperture(float f) {
        f = f < 0.0F ? 0.0F : f;
        this.entityData.set(TEMP, f);
    }

    public int countAir() {
        return this.airCount;
    }
}
