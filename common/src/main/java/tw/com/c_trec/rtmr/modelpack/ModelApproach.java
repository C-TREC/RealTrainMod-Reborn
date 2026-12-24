package tw.com.c_trec.rtmr.modelpack;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.Iterator;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The objects of the client that use one model set, and how soon the first of them reaches the player: its distance
 * over the speed at which that distance shrinks, with a walking player's speed for an object that is not coming closer.
 * Work for several model sets is done in this order, so what the player sees first is ready first.
 */
@Environment(EnvType.CLIENT)
final class ModelApproach {
    /** blocks per second */
    private static final double WALK_SPEED = 4.3D;
    /** the closing speed is measured over at least this long: positions only change once a tick */
    private static final long SPEED_SAMPLE_MS = 250L;

    /**
     * @param present an entity or block entity of the client world uses the set
     * @param waiting a block entity that has no level yet uses the set
     * @param secondsAway 0 when nothing gives a position
     */
    record Sighting(boolean present, boolean waiting, double secondsAway) {
    }

    private enum Side { CLIENT, UNKNOWN, GONE }

    /** entities / block entities, held weakly */
    private final Set<Object> owners = Collections.newSetFromMap(new WeakHashMap<>());
    private double lastDistance = Double.NaN;
    private long lastDistanceAt;
    private double closingSpeed;

    /** the player's position, null outside a world; any thread */
    static Vec3 playerPosition() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : player.position();
    }

    /** removed, or an object of the integrated server */
    static boolean isGone(Object owner) {
        return side(owner) == Side.GONE;
    }

    private static Side side(Object owner) {
        if (owner instanceof Entity e) {
            return e.isRemoved() || !e.level().isClientSide ? Side.GONE : Side.CLIENT;
        }
        if (owner instanceof BlockEntity b) {
            Level level = b.getLevel();
            if (level == null) return Side.UNKNOWN;
            return b.isRemoved() || !level.isClientSide ? Side.GONE : Side.CLIENT;
        }
        return Side.GONE;
    }

    /** true when {@code owner} was not known yet */
    synchronized boolean add(Object owner) {
        return this.owners.add(owner);
    }

    /** looks at the objects again and forgets those that are gone; {@code eye} null: no position to measure from */
    synchronized Sighting look(Vec3 eye, long now) {
        boolean present = false, waiting = false;
        double distance = Double.MAX_VALUE;
        for (Iterator<Object> it = this.owners.iterator(); it.hasNext(); ) {
            Object owner = it.next();
            Side side = side(owner);
            if (side == Side.GONE) {
                it.remove();
            } else if (side == Side.UNKNOWN) {
                waiting = true;
            } else {
                present = true;
                if (eye != null) distance = Math.min(distance, Math.sqrt(distanceSqr(owner, eye)));
            }
        }
        return new Sighting(present, waiting, distance == Double.MAX_VALUE ? 0.0D : this.secondsAway(distance, now));
    }

    private static double distanceSqr(Object owner, Vec3 eye) {
        return owner instanceof Entity e ? e.distanceToSqr(eye) : ((BlockEntity) owner).getBlockPos().distToCenterSqr(eye);
    }

    private double secondsAway(double distance, long now) {
        if (Double.isNaN(this.lastDistance)) {
            this.lastDistance = distance;
            this.lastDistanceAt = now;
        } else if (now - this.lastDistanceAt >= SPEED_SAMPLE_MS) {
            this.closingSpeed = (this.lastDistance - distance) * 1000.0D / (now - this.lastDistanceAt);
            this.lastDistance = distance;
            this.lastDistanceAt = now;
        }
        return distance / Math.max(this.closingSpeed, WALK_SPEED);
    }
}
