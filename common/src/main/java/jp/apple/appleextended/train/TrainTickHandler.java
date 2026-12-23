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
import tw.com.c_trec.rtmr.platform.event.ServerEntityEvents;
import dev.architectury.event.events.common.TickEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 1.12: WorldTickEvent END (server worlds) over loadedEntityList -> TrainSafetyManager; EntityEvent.EnteringChunk of
 * a dead train -> cleanup. Here: Fabric END_WORLD_TICK over the level's trains; the cleanup on Fabric's entity
 * unload of a removed train (1.12 only cleaned up when a dead train still crossed a chunk border, which mostly never
 * happened; the set only suppresses repeated messages).
 * the trains of each level are kept in a set while they are loaded (entity load / unload)
 * instead of going through every entity of the level each tick; the same trains are handled (each one on its own, so
 * the order does not matter).
 */
public class TrainTickHandler {
    private static final Map<ServerLevel, Set<EntityTrainBase>> TRAINS = new WeakHashMap<>();

    public static void register() {
        TickEvent.SERVER_LEVEL_POST.register(TrainTickHandler::onEntityUpdate);
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof EntityTrainBase train) {
                TRAINS.computeIfAbsent(level, l -> new LinkedHashSet<>()).add(train);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof EntityTrainBase train) {
                Set<EntityTrainBase> set = TRAINS.get(level);
                if (set != null) {
                    set.remove(train);
                }
                // an unloaded car takes its bogies along (no orphan bogies)
                train.bogiesLeaveWithCar();
            }
            onEntityRemove(entity);
        });
    }

    /** the loaded trains of a level (also used by the standing floor); do not modify */
    public static java.util.Collection<EntityTrainBase> trains(ServerLevel level) {
        Set<EntityTrainBase> set = TRAINS.get(level);
        return set == null ? java.util.List.of() : set;
    }

    public static void onEntityUpdate(ServerLevel level) {
        Set<EntityTrainBase> set = TRAINS.get(level);
        if (set == null || set.isEmpty()) {
            return;
        }
        for (EntityTrainBase train : set.toArray(new EntityTrainBase[0])) {
            TrainSafetyManager.handleDerailment(train);
        }
    }

    public static void onEntityRemove(Entity entity) {
        if (entity.isRemoved() && entity instanceof EntityTrainBase) {
            TrainSafetyManager.cleanup((EntityTrainBase) entity);
        }
    }
}
