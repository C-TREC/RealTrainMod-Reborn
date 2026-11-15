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
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12: WorldTickEvent END (server worlds) over loadedEntityList -> TrainSafetyManager; EntityEvent.EnteringChunk of
 * a dead train -> cleanup. port: Fabric END_WORLD_TICK over the level's entities; the cleanup on Fabric's entity
 * unload of a removed train (1.12 only cleaned up when a dead train still crossed a chunk border, which mostly never
 * happened; the set only suppresses repeated messages).
 */
public class TrainTickHandler {
    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(TrainTickHandler::onEntityUpdate);
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> onEntityRemove(entity));
    }

    public static void onEntityUpdate(ServerLevel level) {
        List<EntityTrainBase> trains = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof EntityTrainBase) {
                trains.add((EntityTrainBase) entity);
            }
        }
        for (EntityTrainBase train : trains) {
            TrainSafetyManager.handleDerailment(train);
        }
    }

    public static void onEntityRemove(Entity entity) {
        if (entity.isRemoved() && entity instanceof EntityTrainBase) {
            TrainSafetyManager.cleanup((EntityTrainBase) entity);
        }
    }
}
