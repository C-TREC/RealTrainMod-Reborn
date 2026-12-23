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

package jp.ngt.rtm.block.tileentity;

import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.entity.LegacyBlockMaterial;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Iterator;
import java.util.List;

/**
 * 1.12 TileEntityEffect: meta {@link RTMCore#ATOMIC_BOM_META} = the atomic bomb effect.
 * <p>
 * 1.12 limited the block / entity area to y 0..256; here the world build height (y &lt; 0 exists in 1.20).
 * The "nuclear" DamageSource (setFireDamage) is the damage type {@code rtm:nuclear} (tag minecraft:is_fire).
 */
public class TileEntityEffect extends TileEntityCustom implements ITickableTileEntity {
    public static final int Phase1 = 40;
    public static final int Phase2 = 400;
    public static final int Phase3 = 800;

    public static final float Scale = 20.0F;
    public static final float Slope1 = 0.03125F;
    public static final float Slope2 = 0.015625F;
    public static final float Radius = 2.0F;
    public static final float MaxDistance = 128.0F;

    /** 1.12 new DamageSource("nuclear").setFireDamage(): data/rtm/damage_type/nuclear.json */
    public static final ResourceKey<DamageType> NUCLEAR = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(RTMCore.MODID, "nuclear"));

    public int tickCount;

    public TileEntityEffect(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityEffect.class), pos, state);
        //this.MaxDistance = (float)(16 * MinecraftServer.getServer().getConfigurationManager().getViewDistance());
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.tickCount = nbt.getInt("count");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putInt("count", this.tickCount);
        return nbt;
    }

    @Override
    public void update() {
        if (this.shouldUpdateAsAtomicBomb()) {
            if (!this.level.isClientSide) {
                if (this.tickCount > Phase3) {
                    // 1.12 World#setBlockToAir
                    this.level.setBlock(this.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
                } else if (this.tickCount > Phase1) {
                    if (this.tickCount % 3 == 0) {
                        float f0 = (float) (this.tickCount - Phase1);
                        double flameSize = this.getSigmoid(f0, Slope1) * Scale * Radius;
                        double blastSize = this.getLinear(f0);
                        this.doExplosion(flameSize, blastSize);
                    }
                }
            }

            ++this.tickCount;
        }
    }

    public boolean shouldUpdateAsAtomicBomb() {
        return this.getBlockMetadata() == RTMCore.ATOMIC_BOM_META;
    }

    private DamageSource nuclearDamage() {
        return new DamageSource(this.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(NUCLEAR));
    }

    private void doExplosion(double flameSize, double blastSize) {
        int x = this.getBlockPos().getX();
        int y = this.getBlockPos().getY();
        int z = this.getBlockPos().getZ();
        double tileX = (double) x + 0.5D;
        double tileY = (double) y + 0.5D;
        double tileZ = (double) z + 0.5D;
        int minY = this.level.getMinBuildHeight();
        int maxY = this.level.getMaxBuildHeight();

        if (blastSize > MaxDistance) {
            blastSize = MaxDistance;
        }

        double d0 = flameSize * flameSize;
        double d1 = blastSize * blastSize;

        //ブロック破壊
        if (this.tickCount < Phase2 && this.level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            int i0 = (int) (blastSize);
            int i1 = (int) (blastSize * 2.0F);
            int i2 = (int) d0;
            int i3 = (int) d1;
            int i0y = i0;
            int i1y = i1;
            // 1.12: y 0..256, here the world build height
            if (y - i0y < minY) {
                i0y = y - minY;
            }

            if (y - i0y + i1y >= maxY) {
                i1y = maxY - y + i0y;
            }

            for (int i = 0; i < i1; ++i) {
                for (int j = 0; j < i1y; ++j) {
                    for (int k = 0; k < i1; ++k) {
                        int x0 = i - i0;
                        int y0 = j - i0y;
                        int z0 = k - i0;
                        int i4 = x0 * x0 + y0 * y0 + z0 * z0;
                        int flag = 0;
                        if (i4 <= i2) {
                            flag = 1;
                        } else if (i4 <= i3) {
                            flag = 2;
                        }

                        if (flag > 0) {
                            int x1 = x0 + x;
                            int y1 = y0 + y;
                            int z1 = z0 + z;
                            if (this.isChunksExist(x1, y1, z1)) {
                                BlockState state = BlockUtil.getBlockState(this.level, x1, y1, z1);
                                Block block = state.getBlock();
                                if (block == Blocks.AIR) {
                                    continue;
                                }

                                // 1.12 getBlockHardness(world, this.getPos()) (the TE position, as written)
                                float hardness = state.getDestroySpeed(this.level, this.getBlockPos());
                                if (flag == 1) {
                                    if (hardness >= 0.0F && hardness < 500.0F) {
                                        this.setBlock(x1, y1, z1, Blocks.AIR);
                                    }
                                } else {
                                    if (hardness >= 0.0F && hardness < 0.5F) {
                                        if (block != Blocks.FIRE) {
                                            this.setBlock(x1, y1, z1, Blocks.AIR);
                                            LegacyBlockMaterial m = LegacyBlockMaterial.of(state);
                                            if (m == LegacyBlockMaterial.PLANTS || m == LegacyBlockMaterial.LEAVES) {
                                                this.setBlock(x1, y1, z1, Blocks.FIRE);
                                            }
                                        }
                                    } else if (block == Blocks.GRASS_BLOCK || block == Blocks.FARMLAND || block == Blocks.MYCELIUM) {
                                        this.setBlock(x1, y1, z1, Blocks.DIRT);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        //Entityへの爆風処理
        double time = (double) (Phase3 - this.tickCount) / (double) (Phase3 - Phase1);//0.0~1.0
        List<Entity> list = this.level.getEntities((Entity) null, this.getAABB(tileX, tileY, tileZ, blastSize));
        //List list = this.worldObj.loadedEntityList;//ConcurrentModificationException
        Iterator<Entity> iterator = list.iterator();
        while (iterator.hasNext()) {
            Entity entity = iterator.next();
            double distanceSq = entity.distanceToSqr(tileX, tileY, tileZ);
            if (distanceSq < d1) {
                double dx = entity.getX() - tileX;
                double dy = entity.getY() + (double) entity.getEyeHeight() - tileY;
                double dz = entity.getZ() - tileZ;
                Vec3 vec3 = PooledVec3.create(dx, dy, dz);
                double density = NGTMath.pow(0.5D, this.getBlockDensity(tileX, tileY, tileZ, vec3));
                double distance = Math.sqrt(distanceSq);
                double d4 = 1.0D - (distance / (double) MaxDistance);
                double d5 = time * density * d4;
                double acceleration = d5 / distance * 2.5D;//max1.0 * a
                float damage = (float) d5 * 10.0F;

                if (damage >= 0.25F) {
                    if (distanceSq < d0)//ブロック破壊範囲内
                    {
                        entity.hurt(this.level.damageSources().inFire(), damage * 2.0F);
                        entity.setSecondsOnFire(5);
                    } else {
                        entity.hurt(this.nuclearDamage(), damage);
                    }
                }

                if (acceleration > 0.0D) {
                    if (entity instanceof Player) {
                        if (((Player) entity).getAbilities().flying) {
                            continue;
                        }
                    }

                    entity.hurtMarked = true; // 1.12 velocityChanged
                    entity.setDeltaMovement(entity.getDeltaMovement().add(dx * acceleration, dy * acceleration * 1.2F, dz * acceleration));
                }
            }
        }
    }

    public double getSigmoid(float x, float a)//(1/(1+e^-x*0.5))-0.5
    {
        return ((1.0D / (1.0D + Math.pow(Math.E, -x * a))) - 0.5D) * 2.0D;
    }

    public double getLinear(float x) {
        return x * Slope2 * Scale * Radius;
    }

    private AABB getAABB(double x, double y, double z, double size) {
        double minY = y - size;
        double maxY = y + size;

        if (minY < (double) this.level.getMinBuildHeight()) {
            minY = this.level.getMinBuildHeight();
        }

        if (maxY > (double) this.level.getMaxBuildHeight()) {
            maxY = this.level.getMaxBuildHeight();
        }

        return new AABB(x - size, minY, z - size, x + size, maxY, z + size);
    }

    private boolean isChunksExist(int x, int y, int z) {
        if (y >= this.level.getMinBuildHeight() && y < this.level.getMaxBuildHeight()) {
            // 1.12 isBlockLoaded = the chunk is loaded. Not hasChunkAt: on a server it is already true while the
            // chunk is still loading, and the block read then made the server thread wait for it
            return this.level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
        } else {
            return false;
        }
    }

    private int getBlockDensity(double posX, double posY, double posZ, Vec3 par2) {
        Vec3 vec3 = par2.normalize();
        double x0 = vec3.getX();
        double y0 = vec3.getY();
        double z0 = vec3.getZ();
        int i0 = 0;

        while (vec3.length() < par2.length()) {
            int x = NGTMath.floor(posX + vec3.getX());
            int y = NGTMath.floor(posY + vec3.getY());
            int z = NGTMath.floor(posZ + vec3.getZ());
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = this.level.getBlockState(pos);
            // 1.12 getBoundingBox != null (always) && canCollideCheck(state, false): blocks a non-liquid ray trace can hit
            if (!state.getShape(this.level, pos).isEmpty()) {
                ++i0;
            }

            vec3 = vec3.add(x0, y0, z0);
        }

        return i0;
    }

    private boolean setBlock(int x, int y, int z, Block block) {
        //Client描画アプデのみ
        return BlockUtil.setBlock(this.level, x, y, z, block, 0, 2);
    }

    @Environment(EnvType.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return this.shouldUpdateAsAtomicBomb() ? Double.POSITIVE_INFINITY : 32.0D * 32.0D;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        return INFINITE_EXTENT_AABB;
    }
}
