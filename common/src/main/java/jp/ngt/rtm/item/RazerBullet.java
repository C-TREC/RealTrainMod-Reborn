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

package jp.ngt.rtm.item;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.event.TickProcessEntry;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.item.ItemGun.GunType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * port: the 1.12 world height check (y 0..256) uses the 1.20 world build limits (as the other y < 0 decisions).
 */
public class RazerBullet implements TickProcessEntry {
    protected static final int RANGE = 4;
    protected static final float SPEED = 2.0F;
    protected static final int MAX_AGE = (int) ((float) 256 / SPEED);

    protected final LivingEntity shooter;
    protected double posX, posY, posZ;
    protected double motionX, motionY, motionZ;
    protected int age;

    public RazerBullet(Player shooter) {
        this.shooter = shooter;
        this.posX = shooter.getX();
        this.posY = shooter.getY() + (double) shooter.getEyeHeight();
        this.posZ = shooter.getZ();
        float yawRad = NGTMath.toRadians(shooter.getYRot());
        float pitchRad = NGTMath.toRadians(shooter.getXRot());
        this.motionX = (double) (-Mth.sin(yawRad) * Mth.cos(pitchRad)) * SPEED;
        this.motionZ = (double) (Mth.cos(yawRad) * Mth.cos(pitchRad)) * SPEED;
        this.motionY = (double) (-Mth.sin(pitchRad)) * SPEED;

        double recoilCoe = 0.01D;
        recoilCoe *= GunType.razer_gun.speed / SPEED;
        this.shooter.setDeltaMovement(this.shooter.getDeltaMovement().subtract(this.motionX * recoilCoe, this.motionY * recoilCoe, this.motionZ * recoilCoe));
        this.shooter.hurtMarked = true; // 1.12 velocityChanged
    }

    @Override
    public boolean process(Level world) {
		/*this.posX += this.motionX;
		this.posY += this.motionY;
		this.posZ += this.motionZ;
		this.age++;
		this.doEffect(world);
		return this.age > MAX_AGE || this.posY < 0.0D || this.posY > 256.0D;*/

        //1tickで全処理する方式
        for (int i = 0; i < MAX_AGE; ++i) {
            this.posX += this.motionX;
            this.posY += this.motionY;
            this.posZ += this.motionZ;
            this.age++;
            this.deleteBlocks(this.shooter.level());
            this.deleteEntities(this.shooter.level());
            Level w = this.shooter.level();
            if (this.posY < (double) w.getMinBuildHeight() || this.posY > (double) w.getMaxBuildHeight()) { // 1.12: 0 and 256
                return true;
            }
        }
        return true;
    }

    protected void deleteBlocks(Level world) {
        int blockX = NGTMath.floor(this.posX);
        int blockY = NGTMath.floor(this.posY);
        int blockZ = NGTMath.floor(this.posZ);
        for (int i = -RANGE; i < RANGE; ++i) {
            for (int j = -RANGE; j < RANGE; ++j) {
                for (int k = -RANGE; k < RANGE; ++k) {
                    int len2 = i * i + j * j + k * k;
                    int rng2 = RANGE * RANGE;
                    if (len2 <= rng2) {
                        BlockPos pos = new BlockPos(blockX + i, blockY + j, blockZ + k);
                        Block block = BlockUtil.getBlock(world, pos);
                        if (block != Blocks.AIR && block != Blocks.BEDROCK) {
                            if (len2 >= rng2 - 6) {
                                BlockUtil.setBlock(world, pos, Blocks.MAGMA_BLOCK, 0, 3);
                            } else {
                                BlockUtil.setBlock(world, pos, Blocks.AIR, 0, 3);
                            }
                        }
                    }
                }
            }
        }
    }

    protected void deleteEntities(Level world) {
        List<Entity> list = world.getEntities(this.shooter,
                new AABB(this.posX - RANGE, this.posY - RANGE, this.posZ - RANGE, this.posX + RANGE, this.posY + RANGE, this.posZ + RANGE));
        double rng2 = RANGE * RANGE;
        for (Entity entity : list) {
            if (entity.distanceToSqr(this.posX, this.posY, this.posZ) <= rng2) {
                entity.hurt(world.damageSources().magic(), 10000);
            }
        }
    }
}
