/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.train;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * A player standing on a train (not riding) turns with it: every frame the player's yaw is changed by the train's
 * interpolated yaw change since the previous frame.
 * 1.12: RenderTickEvent START. port: Fabric WorldRenderEvents.START (once per rendered frame, before the camera is
 * set up; after the frame's mouse turn instead of before it, the two changes add up the same).
 */
@Environment(EnvType.CLIENT)
public class PlayerCameraTrain {
    private static final double SEARCH_RANGE = 25.0D;

    private static EntityTrainBase lastTrain = null;
    private static float lastAppliedTrainYaw = Float.NaN;

    public static void register() {
        WorldRenderEvents.START.register(context -> onRenderTick());
    }

    private static EntityTrainBase findNearestTrainPlayerIsOn(Player player) {
        AABB box = player.getBoundingBox().inflate(SEARCH_RANGE, 3.0D, SEARCH_RANGE);
        List<EntityTrainBase> list = player.level().getEntitiesOfClass(EntityTrainBase.class, box);

        EntityTrainBase nearest = null;
        double nearestDistSq = Double.MAX_VALUE;

        for (EntityTrainBase train : list) {
            if (!isPlayerStandingOnTrain(player, train)) {
                continue;
            }
            double distSq = train.distanceToSqr(player);
            if (distSq < nearestDistSq) {
                nearestDistSq = distSq;
                nearest = train;
            }
        }
        return nearest;
    }

    private static boolean isPlayerStandingOnTrain(Player player, EntityTrainBase train) {
        double halfLength = getHalfLength(train);
        double halfWidth = EntityTrainBase.TRAIN_WIDTH / 2.0D + 0.15D;

        double relX = player.getX() - train.getX();
        double relZ = player.getZ() - train.getZ();

        double rad = Math.toRadians(train.getYRot());
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);

        double localLength = relX * sin + relZ * cos;
        double localWidth = relX * cos - relZ * sin;

        double widthMargin = halfWidth + 0.5D;
        double lengthMargin = halfLength + 0.3D;
        boolean horizontalOverlap = Math.abs(localWidth) <= widthMargin && Math.abs(localLength) <= lengthMargin;
        if (!horizontalOverlap) {
            return false;
        }

        double feetY = player.getBoundingBox().minY;
        double trainTopY = TrainPlatformHandler.surfaceY(train); // port: + the add-on lift (BogieMaintenance)
        return feetY >= trainTopY - 1.0D && feetY <= trainTopY + 0.5D;
    }

    private static double getHalfLength(EntityTrainBase train) {
        if (train.getResourceState() != null && train.getResourceState().getResourceSet() != null) {
            TrainConfig cfg = train.getResourceState().getResourceSet().getConfig();
            if (cfg != null) {
                return cfg.trainDistance;
            }
        }
        return EntityTrainBase.TRAIN_WIDTH / 2.0D;
    }

    static EntityTrainBase getStandingTrain() {
        return lastTrain;
    }

    public static void onRenderTick() {
        Player player = Minecraft.getInstance().player;
        if (player == null || player.isPassenger()) {
            lastAppliedTrainYaw = Float.NaN;
            lastTrain = null;
            return;
        }

        EntityTrainBase train = findNearestTrainPlayerIsOn(player);
        if (train == null) {
            lastAppliedTrainYaw = Float.NaN;
            lastTrain = null;
            return;
        }

        if (train != lastTrain) {
            lastTrain = train;
            lastAppliedTrainYaw = Float.NaN;
        }

        float partialTicks = Minecraft.getInstance().getFrameTime();
        float interpolatedYaw = train.yRotO
                + Mth.wrapDegrees(train.getYRot() - train.yRotO) * partialTicks;

        if (Float.isNaN(lastAppliedTrainYaw)) {
            lastAppliedTrainYaw = interpolatedYaw;
            return;
        }

        float frameDYaw = Mth.wrapDegrees(interpolatedYaw - lastAppliedTrainYaw);
        if (frameDYaw != 0.0F) {
            // 1.12 rotationYaw only (prevRotationYaw unchanged)
            player.setYRot(player.getYRot() - frameDYaw);
        }
        lastAppliedTrainYaw = interpolatedYaw;
    }
}
