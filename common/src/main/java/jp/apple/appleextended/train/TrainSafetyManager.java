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

package jp.apple.appleextended.train;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Server side, every train at the end of each world tick: a derailed train (onRail false) is stopped (motion and
 * speed 0, motion sent to the clients) and its driver gets "Rail not found" once per derailment.
 */
public class TrainSafetyManager {
    private static final Set<UUID> notifiedTrains = new HashSet<>();

    public static void handleDerailment(EntityTrainBase train) {
        if (!train.onRail) {
            freezeTrain(train);
            if (!notifiedTrains.contains(train.getUUID())) {
                notifyDriver(train, "§cRail not found");
                notifiedTrains.add(train.getUUID());
            }
        } else {
            notifiedTrains.remove(train.getUUID());
        }
    }

    private static void freezeTrain(EntityTrainBase train) {
        train.setDeltaMovement(0.0D, 0.0D, 0.0D);
        train.setSpeed_NoSync(0.0F);
        // 1.12 velocityChanged: the entity tracker sends the motion to the clients
        train.hurtMarked = true;
    }

    private static void notifyDriver(EntityTrainBase train, String message) {
        Entity driver = train.getFirstPassenger();
        if (driver instanceof Player) {
            driver.sendSystemMessage(Component.literal(message));
        }
    }

    public static void cleanup(EntityTrainBase train) {
        notifiedTrains.remove(train.getUUID());
    }
}
