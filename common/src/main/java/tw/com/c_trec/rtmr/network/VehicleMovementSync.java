package tw.com.c_trec.rtmr.network;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.network.PacketVehicleMovement;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Vehicle / bogie movement sending (port addition, user decision 2026-12-10, config Mod/vehicleMovementBatching).
 * <p>
 * The 1.12 tracker sent a {@link PacketVehicleMovement} for every car and bogie every {@code FREQ_VEHICLE} ticks to
 * every player tracking it, standing or not, each as a packet of its own: with many trains thousands of packets a
 * second queue in front of the keep-alive (high ping while the TPS is fine). Here, on the same schedule:
 * <ul>
 *   <li>a state equal to the last one sent (position, rotation, roll, speed) is not sent again, except once every
 *       {@link #HEARTBEAT_TICKS} and when a player starts tracking the entity;</li>
 *   <li>when the state changes after updates were left out, the last left-out update (same state, its own server
 *       tick) is sent first, so the client's snapshot timeline ({@code EntityVehicleBase#updatePosAndRotationClient})
 *       holds the standing position until that tick and moves from there, as with every update sent;</li>
 *   <li>the updates of a server tick are sent at its end as one {@link PacketVehicleMovementBatch} per player.</li>
 * </ul>
 * The client applies every entry as one PacketVehicleMovement (same order), 6 ticks behind the server
 * (RENDER_DELAY_TICKS), so the trains move and look the same.
 */
public final class VehicleMovementSync {
    /** a standing vehicle's state is sent again at least this often (tracker ticks) */
    public static final int HEARTBEAT_TICKS = 20;
    /** entries per batch packet (41 bytes each) */
    static final int MAX_BATCH = 512;

    private static final Map<ServerPlayer, List<PacketVehicleMovement>> PENDING = new IdentityHashMap<>();

    /** dev / test counters: updates due, entries sent (to the trackers), updates left out; packets and entries sent to players */
    public static long due, sent, skipped, packets, entries;

    private VehicleMovementSync() {
    }

    /** per tracked vehicle / bogie (ServerEntityMixin) */
    public static final class State {
        PacketVehicleMovement last;
        int lastSentTick;
        PacketVehicleMovement leftOut;
        boolean force = true;

        /** a player started tracking the entity: its next update is sent even if unchanged */
        public void forceNext() {
            this.force = true;
        }

        /** an update while riding (nothing sent, 1.12): the next one is sent as is, without a left-out update first */
        public void riding() {
            this.force = true;
            this.leftOut = null;
        }
    }

    public static void register() {
        dev.architectury.event.events.common.TickEvent.SERVER_POST.register(VehicleMovementSync::flush);
        dev.architectury.event.events.common.LifecycleEvent.SERVER_STOPPED.register(server -> PENDING.clear());
    }

    /**
     * a scheduled update of the tracker (every FREQ_VEHICLE ticks, not riding)
     *
     * @param trackerTick the tracker's tick counter
     */
    public static void update(Entity entity, State state, int trackerTick) {
        PacketVehicleMovement now = new PacketVehicleMovement(entity, false);
        if (!RTMConfig.vehicleMovementBatching) {
            due++;
            state.last = null;
            state.leftOut = null;
            // 1.12 behaviour: every update, a packet each (sendToTracking)
            for (ServerPlayer p : tw.com.c_trec.rtmr.platform.RtmPlatform.trackingPlayers(entity)) {
                RTMCore.NETWORK_WRAPPER.sendTo(now, p);
                packets++;
                entries++;
            }
            return;
        }
        List<PacketVehicleMovement> out = decide(state, now, trackerTick);
        if (out.isEmpty()) {
            return;
        }
        Iterable<ServerPlayer> players = tw.com.c_trec.rtmr.platform.RtmPlatform.trackingPlayers(entity);
        for (ServerPlayer p : players) {
            PENDING.computeIfAbsent(p, k -> new ArrayList<>()).addAll(out);
        }
    }

    /** what to send for this update (pure: the decision only, also used by the dev self test) */
    public static List<PacketVehicleMovement> decide(State state, PacketVehicleMovement now, int trackerTick) {
        due++;
        boolean same = state.last != null && sameState(state.last, now);
        if (same && !state.force && trackerTick - state.lastSentTick < HEARTBEAT_TICKS) {
            state.leftOut = now;
            skipped++;
            return List.of();
        }
        List<PacketVehicleMovement> out = new ArrayList<>(2);
        if (!same && state.leftOut != null) {
            out.add(state.leftOut); // the standing position up to its last left-out tick
        }
        out.add(now);
        state.last = now;
        state.lastSentTick = trackerTick;
        state.leftOut = null;
        state.force = false;
        sent += out.size();
        return out;
    }

    /** everything but the server tick */
    static boolean sameState(PacketVehicleMovement a, PacketVehicleMovement b) {
        return a.entityId == b.entityId && a.type == b.type
                && a.vehicleX == b.vehicleX && a.vehicleY == b.vehicleY && a.vehicleZ == b.vehicleZ
                && Float.floatToIntBits(a.vehicleYaw) == Float.floatToIntBits(b.vehicleYaw)
                && Float.floatToIntBits(a.vehiclePitch) == Float.floatToIntBits(b.vehiclePitch)
                && Float.floatToIntBits(a.vehicleRoll) == Float.floatToIntBits(b.vehicleRoll)
                && Float.floatToIntBits(a.vehicleSpeed) == Float.floatToIntBits(b.vehicleSpeed);
    }

    /** end of the server tick: one batch per player (split past MAX_BATCH entries) */
    static void flush(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        for (Map.Entry<ServerPlayer, List<PacketVehicleMovement>> e : PENDING.entrySet()) {
            ServerPlayer p = e.getKey();
            if (p.hasDisconnected()) {
                continue;
            }
            List<PacketVehicleMovement> list = e.getValue();
            for (int i = 0; i < list.size(); i += MAX_BATCH) {
                List<PacketVehicleMovement> part = list.subList(i, Math.min(list.size(), i + MAX_BATCH));
                RTMCore.NETWORK_WRAPPER.sendTo(new PacketVehicleMovementBatch(part), p);
                packets++;
                entries += part.size();
            }
        }
        PENDING.clear();
    }
}
