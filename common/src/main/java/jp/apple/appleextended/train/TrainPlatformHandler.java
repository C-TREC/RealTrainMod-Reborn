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
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class TrainPlatformHandler {
    private static final double SURFACE_MARGIN = 0.2D;
    private static final double RIDE_MARGIN = 1.0D;
    private static final double SIDE_MARGIN = 0.15D;
    private static final double Y_CORRECTION_FACTOR = 0.3D;
    private static final double MAX_Y_CORRECTION = 0.5D;

    private static final Set<UUID> ridingPlayers = Collections.newSetFromMap(new WeakHashMap<>());

    public static void updateStandingEntities(EntityTrainBase train) {
        double dx = train.getX() - train.xo;
        // port addition (BogieMaintenance): the floor rises and falls with an add-on's lift of the body (0 = as before)
        float lift = train.getLiftOffset();
        double dy = train.getY() - train.yo + (lift - train.platformLift);
        train.platformLift = lift;
        double dz = train.getZ() - train.zo;
        float dYaw = Mth.wrapDegrees(train.getYRot() - train.yRotO);

        double halfLength = getHalfLength(train);
        double halfWidth = EntityTrainBase.TRAIN_WIDTH / 2.0D + SIDE_MARGIN;

        double searchExtent = halfLength + halfWidth;
        AABB searchBox = new AABB(
                train.getX() - searchExtent, train.getY() - 0.5D, train.getZ() - searchExtent,
                train.getX() + searchExtent, surfaceY(train) + 0.5D, train.getZ() + searchExtent
        );

        List<Entity> nearby = train.level().getEntities(train, searchBox);
        for (Entity entity : nearby) {
            if (!(entity instanceof Player)) {
                continue;
            }
            if (entity.isPassenger()) {
                continue;
            }

            Player player = (Player) entity;
            UUID uuid = player.getUUID();
            boolean alreadyRiding = ridingPlayers.contains(uuid);
            double margin = alreadyRiding ? RIDE_MARGIN : SURFACE_MARGIN;

            boolean standing = isStandingOnTop(train, halfLength, halfWidth, player, margin, alreadyRiding);
            if (standing) {
                movePlayerWithTrain(player, dx, dy, dz, dYaw, train);
                ridingPlayers.add(uuid);
            } else if (alreadyRiding) {
                ridingPlayers.remove(uuid);
            }
        }
    }

    private static void movePlayerWithTrain(Player player, double dx, double dy, double dz, float dYaw, EntityTrainBase train) {
        double addX;
        double addZ;

        if (dYaw != 0.0F) {
            double relX = player.getX() - train.xo;
            double relZ = player.getZ() - train.zo;
            double rad = Math.toRadians(dYaw);
            double cos = Math.cos(rad);
            double sin = Math.sin(rad);
            double rotX = relX * cos + relZ * sin;
            double rotZ = relZ * cos - relX * sin;
            addX = (train.getX() + rotX) - player.getX();
            addZ = (train.getZ() + rotZ) - player.getZ();
        } else {
            addX = dx;
            addZ = dz;
        }

        double trainTopY = surfaceY(train);
        double yError = trainTopY - player.getY();
        double yCorrection = Mth.clamp(yError * Y_CORRECTION_FACTOR, -MAX_Y_CORRECTION, MAX_Y_CORRECTION);

        player.move(MoverType.SELF, new Vec3(addX, dy + yCorrection, addZ));

        Vec3 m = player.getDeltaMovement();
        player.setDeltaMovement(m.x, 0.0D, m.z);
        player.fallDistance = 0.0F;
        player.setOnGround(true);
    }

    /**
     * the height players stand at on the car (its floor): rail + TRAIN_HEIGHT; port addition: + the add-on lift offset
     * of the body (BogieMaintenance; 0 = as before)
     */
    public static double surfaceY(EntityTrainBase train) {
        return train.getY() + EntityTrainBase.TRAIN_HEIGHT + train.getLiftOffset();
    }

    private static double getHalfLength(EntityTrainBase train) {
        TrainConfig cfg = train.getResourceState().getResourceSet().getConfig();
        if (cfg == null) {
            return EntityTrainBase.TRAIN_WIDTH / 2.0D;
        }
        return cfg.trainDistance;
    }

    private static boolean isStandingOnTop(EntityTrainBase train, double halfLength, double halfWidth, Entity entity, double yMargin, boolean alreadyRiding) {
        double relX = entity.getX() - train.getX();
        double relZ = entity.getZ() - train.getZ();

        double rad = Math.toRadians(train.getYRot());
        double sin = Math.sin(rad);
        double cos = Math.cos(rad);

        double localLength = relX * sin + relZ * cos;
        double localWidth = relX * cos - relZ * sin;

        double widthMargin = alreadyRiding ? halfWidth + 0.5D : halfWidth;
        double lengthMargin = alreadyRiding ? halfLength + 0.3D : halfLength;

        boolean horizontalOverlap = Math.abs(localWidth) <= widthMargin && Math.abs(localLength) <= lengthMargin;
        if (!horizontalOverlap) {
            return false;
        }

        double feetY = entity.getBoundingBox().minY;
        double trainTopY = surfaceY(train);

        return feetY >= trainTopY - yMargin && feetY <= trainTopY + 0.5D;
    }

    private static void carryEntity(Entity entity, double dx, double dy, double dz, float dYaw, EntityTrainBase train) {
        double addX;
        double addZ;

        if (dYaw != 0.0F) {
            double relX = entity.getX() - train.xo;
            double relZ = entity.getZ() - train.zo;

            double rad = Math.toRadians(dYaw);
            double cos = Math.cos(rad);
            double sin = Math.sin(rad);

            double rotX = relX * cos + relZ * sin;
            double rotZ = relZ * cos - relX * sin;

            addX = (train.getX() + rotX) - entity.getX();
            addZ = (train.getZ() + rotZ) - entity.getZ();
        } else {
            addX = dx;
            addZ = dz;
        }

        double trainTopY = surfaceY(train);
        double yError = trainTopY - entity.getY();
        double yCorrection = Mth.clamp(yError * Y_CORRECTION_FACTOR, -MAX_Y_CORRECTION, MAX_Y_CORRECTION);

        entity.setDeltaMovement(addX, dy + yCorrection, addZ);
        entity.hurtMarked = true; // 1.12 velocityChanged

        if (entity instanceof ServerPlayer) {
            ServerPlayer playerMP = (ServerPlayer) entity;
            playerMP.connection.send(new ClientboundSetEntityMotionPacket(playerMP));
        }
    }
}
