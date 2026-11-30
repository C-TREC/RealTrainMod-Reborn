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

package jp.ngt.ngtlib.util;

import jp.ngt.ngtlib.block.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Random;

/**
 * バニラの要素にスクリプトからアクセスするためのラッパー
 */
public final class MCWrapper {
    /**
     * 1.12 returned {@code world.rand} (a java.util.Random). port: 1.20 Level#random is a RandomSource, whose members are
     * obfuscated in production; scripts get a java.util.Random that draws from the same world random.
     */
    public static Random getRandom(Level world) {
        return new LevelRandom(world.random);
    }

    /*World*******************************************************************************/

    public static Level getWorld(Entity entity) {
        return entity.level();
    }

    public Level getWorld(BlockEntity entity) {
        return entity.getLevel();
    }

    /*Block*******************************************************************************/

    public static void setBlockToAir(Level world, double x, double y, double z) {
        int ix = Mth.floor(x);
        int iy = Mth.floor(y);
        int iz = Mth.floor(z);
        BlockUtil.setAir(world, ix, iy, iz);
    }

    /**
     * ブロック破壊(ドロップ有り、クリエイティブでもOK)
     */
    public static void breakBlock(Entity entity, double x, double y, double z) {
        if (!entity.getPassengers().isEmpty()) {
            Entity passenger = entity.getPassengers().get(0);
            if (passenger instanceof Player) {
                Level world = entity.level();
                Player player = (Player) passenger;
                BlockPos pos = BlockPos.containing(x, y, z);
                BlockState state = world.getBlockState(pos);
                if (state.getBlock() != Blocks.AIR) {
                    // 1.12 Block#dropBlockAsItem(world, pos, state, 0) (fortune 0, no tile entity; server only)
                    Block.dropResources(state, world, pos, null);
                    // 1.12 Forge Block#removedByPlayer(state, world, pos, player, false): onBlockHarvested + setBlockState(AIR, remote ? 11 : 3)
                    state.getBlock().playerWillDestroy(world, pos, state, player);
                    world.setBlock(pos, Blocks.AIR.defaultBlockState(), world.isClientSide ? 11 : 3);
                }
            }
        }
    }

    /*Entity*******************************************************************************/

    //nullチェック入れるべし?
    public static int getPosX(BlockEntity entity) {
        return entity.getBlockPos().getX();
    }

    public static int getPosY(BlockEntity entity) {
        return entity.getBlockPos().getY();
    }

    public static int getPosZ(BlockEntity entity) {
        return entity.getBlockPos().getZ();
    }

    public static double getPosX(Entity entity) {
        return entity.getX();
    }

    public static double getPosY(Entity entity) {
        return entity.getY();
    }

    public static double getPosZ(Entity entity) {
        return entity.getZ();
    }

    public static double getYaw(Entity entity) {
        return entity.getYRot();
    }

    public static double getPitch(Entity entity) {
        return entity.getXRot();
    }

    public static int getEntityId(Entity entity) {
        return entity.getId();
    }

    public static Entity getEntityById(Level world, int id) {
        return world.getEntity(id);
    }

    public static List<Entity> getEntities(Level world, double x1, double y1, double z1, double x2, double y2, double z2) {
        return world.getEntities((Entity) null, new AABB(x1, y1, z1, x2, y2, z2));
    }

    public static double getDistanceSq(Entity entity1, Entity entity2) {
        return entity1.distanceToSqr(entity2);
    }

    /** port: java.util.Random view of a world's RandomSource (see {@link #getRandom}) */
    private static final class LevelRandom extends Random {
        private final RandomSource source;

        LevelRandom(RandomSource source) {
            this.source = source;
        }

        @Override
        protected int next(int bits) {
            return this.source.nextInt() >>> (32 - bits);
        }

        @Override
        public int nextInt() {
            return this.source.nextInt();
        }

        @Override
        public int nextInt(int bound) {
            return this.source.nextInt(bound);
        }

        @Override
        public long nextLong() {
            return this.source.nextLong();
        }

        @Override
        public boolean nextBoolean() {
            return this.source.nextBoolean();
        }

        @Override
        public float nextFloat() {
            return this.source.nextFloat();
        }

        @Override
        public double nextDouble() {
            return this.source.nextDouble();
        }

        @Override
        public synchronized double nextGaussian() {
            return this.source.nextGaussian();
        }

        @Override
        public synchronized void setSeed(long seed) {
            if (this.source != null) {
                this.source.setSeed(seed);
            }
        }
    }
}
