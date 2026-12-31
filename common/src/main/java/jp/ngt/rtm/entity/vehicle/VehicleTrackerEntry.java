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

package jp.ngt.rtm.entity.vehicle;

import jp.ngt.rtm.entity.train.EntityBogie;
import net.minecraft.world.entity.Entity;
import tw.com.c_trec.rtmr.network.VehicleMovementSync;

/**
 * 1.12 VehicleTrackerEntry replaced the EntityTrackerEntry of vehicles and bogies. The 1.20 counterpart is
 * {@code ServerEntity}; {@link tw.com.c_trec.rtmr.mixin.ServerEntityMixin} runs {@link #sendChanges} instead of the vanilla
 * update for these entities, with the same behavior as 1.12 {@code updatePlayerList}:
 * <ul>
 * <li>passengers changed -> set passengers packet,</li>
 * <li>every {@code updateFrequency} (FREQ_VEHICLE) ticks, when not riding -> PacketVehicleMovement to all players
 * (no vanilla move / teleport / velocity packets),</li>
 * <li>dirty data manager entries -> entity data packet.</li>
 * </ul>
 * Player visibility (1.12 isVisibleTo = true, watched chunk) is the 1.20 TrackedEntity rule with the registered
 * tracking range (RTMEntity, 1024 blocks = 64 chunks, i.e. limited by the view distance and watched chunks).
 * The spawn data (1.12 PacketNBT.sendToClient(entity, player) on start tracking) is sent by
 * {@code EntityCustom#startSeenByPlayer} -> syncData.
 */
public final class VehicleTrackerEntry {
    private VehicleTrackerEntry() {
    }

    /**
     * @param par1 EntityVehicleBase or EntityBogie
     * @return true: the tracker of this entity is (now) a vehicle tracker
     */
    public static boolean trackingVehicle(Entity par1) {
        return isVehicle(par1);
    }

    public static boolean isVehicle(Entity entity) {
        // fixRTM newEntityTrackerEntry: EntityBogie and EntityVehicleBase
        return entity instanceof EntityBogie || entity instanceof EntityVehicleBase;
    }

    /**
     * the per tick part of 1.12 updatePlayerList that depends on the update counter. Here: the update goes through
     * {@link VehicleMovementSync} (unchanged states left out, one batch per player and tick; config
     * Mod/vehicleMovementBatching, off = 1.12 sendToAll as sendToTracking: clients without the entity only logged it).
     */
    public static void sendMovement(Entity trackedEntity, int updateFrequency, VehicleMovementSync.State state) {
        // by the tick of the server, so that all cars of a train are sent as they were in the same ticks
        int tick = trackedEntity.level().getServer().getTickCount();
        if (tick % updateFrequency == 0) {
            if (trackedEntity.getVehicle() == null) {
                VehicleMovementSync.update(trackedEntity, state, tick);
            } else {
                // riding: nothing sent (1.12); the first update after it is sent as is
                state.riding();
            }
        }
    }
}
