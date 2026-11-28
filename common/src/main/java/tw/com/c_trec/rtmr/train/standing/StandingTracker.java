package tw.com.c_trec.rtmr.train.standing;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.world.entity.Entity;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The standing entities of each side. Server: every entity on a car (players from their client's reports, the others
 * from the server's physics) and the departures to tell the clients. Client: the entities this client places.
 * Each set is used by its own thread only.
 */
public final class StandingTracker {
    static final Set<Entity> SERVER = Collections.newSetFromMap(new IdentityHashMap<>());
    static final Set<Entity> CLIENT = Collections.newSetFromMap(new IdentityHashMap<>());
    /** server: entities that left a car since its last sync, by car */
    static final Map<EntityTrainBase, IntArrayList> LEFT = new IdentityHashMap<>();
    /** client: the own player's standing changed (attached / detached / other car): report at once */
    public static volatile Runnable clientChanged = () -> {
    };

    private StandingTracker() {
    }

    public static Set<Entity> set(Entity e) {
        return e.level().isClientSide ? CLIENT : SERVER;
    }

    static void attached(Entity e, Standing s) {
        set(e).add(e);
        if (e.level().isClientSide) {
            clientChanged.run();
        }
    }

    static void detached(Entity e, Standing s) {
        set(e).remove(e);
        if (e.level().isClientSide) {
            clientChanged.run();
        } else {
            LEFT.computeIfAbsent(s.car, c -> new IntArrayList()).add(e.getId());
        }
    }

    static void changedCar(Entity e, EntityTrainBase from, Standing s) {
        if (e.level().isClientSide) {
            clientChanged.run();
        } else {
            LEFT.computeIfAbsent(from, c -> new IntArrayList()).add(e.getId());
            s.sentX = Float.NaN;
        }
    }

    /** a world closes / the client leaves: nothing stands any more */
    public static void clear(boolean client) {
        Set<Entity> set = client ? CLIENT : SERVER;
        for (Entity e : set.toArray(new Entity[0])) {
            Standing.set(e, null);
        }
        set.clear();
        if (!client) {
            LEFT.clear();
            CARRY_SERVER.clear();
        } else {
            CARRY_CLIENT.clear();
        }
    }

    /** velocity of the car to give entities that left it this tick, per side */
    private static final Map<Entity, net.minecraft.world.phys.Vec3> CARRY_SERVER = new IdentityHashMap<>();
    private static final Map<Entity, net.minecraft.world.phys.Vec3> CARRY_CLIENT = new IdentityHashMap<>();

    static void carry(Entity e, net.minecraft.world.phys.Vec3 v) {
        (e.level().isClientSide ? CARRY_CLIENT : CARRY_SERVER).merge(e, v, net.minecraft.world.phys.Vec3::add);
    }

    /** end of the tick: the departed entities get their car's velocity (server: only the given level's) */
    public static void applyCarried(boolean client, @org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level) {
        Map<Entity, net.minecraft.world.phys.Vec3> map = client ? CARRY_CLIENT : CARRY_SERVER;
        if (map.isEmpty()) {
            return;
        }
        for (java.util.Iterator<Map.Entry<Entity, net.minecraft.world.phys.Vec3>> it = map.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Entity, net.minecraft.world.phys.Vec3> en = it.next();
            Entity e = en.getKey();
            net.minecraft.world.phys.Vec3 v = en.getValue();
            if (level != null && e.level() != level) {
                continue;
            }
            it.remove();
            if (!e.isRemoved() && Standing.get(e) == null) {
                e.setDeltaMovement(e.getDeltaMovement().add(v));
                e.setOnGround(false);
                e.hasImpulse = true;
            }
        }
    }
}
