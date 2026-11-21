package tw.com.c_trec.rtmr.entity;

import jp.ngt.rtm.entity.EntityBullet;

import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.item.ItemAmmunition.BulletType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 1.12 EntityBullet#updateClient (@SideOnly CLIENT), kept out of the common class */
@Environment(EnvType.CLIENT)
public final class EntityBulletClient {
    private EntityBulletClient() {
    }

    public static void updateClient(EntityBullet bullet) {
        if (bullet.getBulletType() == BulletType.rocket) {
            //離れてるときパーティクル描画しないように
            Entity viewer = NGTUtilClient.getMinecraft().getCameraEntity();
            double range = NGTUtil.getChunkLoadDistance() - 32.0D;
            if (viewer != null && viewer.distanceToSqr(bullet) > range * range) {
                return;
            }

            Vec3 m = bullet.getDeltaMovement();
            int count = 15;
            RandomSource random = bullet.level().random;
            for (int j = 0; j < count; ++j) {
                double d0 = bullet.getX() + (random.nextDouble() * -m.x);
                double d1 = bullet.getY() + (random.nextDouble() * -m.y);
                double d2 = bullet.getZ() + (random.nextDouble() * -m.z);
                double dece = 0.5D;
                double vari = 0.01D;
                double vx = -m.x * ((random.nextDouble() * 0.5D + 0.5D) * dece) + random.nextGaussian() * vari;
                double vy = -m.y * ((random.nextDouble() * 0.5D + 0.5D) * dece) + random.nextGaussian() * vari;
                double vz = -m.z * ((random.nextDouble() * 0.5D + 0.5D) * dece) + random.nextGaussian() * vari;
                bullet.level().addParticle(ParticleTypes.POOF, d0, d1, d2, vx, vy, vz); // 1.12 EXPLOSION_NORMAL
            }
        }
    }
}
