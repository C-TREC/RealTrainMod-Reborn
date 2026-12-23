package tw.com.c_trec.rtmr.api.train;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Add-on extension point: callbacks around RTM's trains. Nothing is registered by RTM itself; without add-ons every
 * method of RTM behaves as it does without this API. A handler that throws is logged once per handler and skipped (it
 * never breaks the game). Register once, at mod initialization (both sides where it makes sense).
 * <ul>
 * <li>{@link #onPlace}: before RTM places a train from a train item (ItemTrain, server)</li>
 * <li>{@link #onBreak}: before a player breaks a car (server)</li>
 * <li>{@link #onInteract}: before RTM handles a right click on a car or one of its bogies (both sides)</li>
 * <li>{@link #onSpawned} / {@link #onRemoved}: after a car was spawned (EntityTrainBase#spawnTrain: train items,
 * {@link TrainSpawner}) / destroyed (EntityTrainBase#setDead, not a chunk unload) on the server</li>
 * </ul>
 */
public final class TrainEvents {
    private TrainEvents() {
    }

    /** a player uses a train item on a block (server, before RTM looks for a rail) */
    @FunctionalInterface
    public interface PlaceHandler {
        /**
         * @return PASS: RTM continues (next handler, then its own placement); anything else: RTM does not place the
         * train and the item use ends with that result (the handler did what it wanted, e.g. its own placement)
         */
        InteractionResult onPlace(Player player, ItemStack stack, Level level, BlockPos pos);
    }

    /** a player breaks a car (server, the player has RTM's edit-vehicle permission) */
    @FunctionalInterface
    public interface BreakHandler {
        /**
         * @return true: RTM does not break the car (no item drop, the car stays); false: RTM continues
         */
        boolean onBreak(Player player, EntityTrainBase car);
    }

    /** a right click on a car or on one of its bogies (both sides, like Entity#interact) */
    @FunctionalInterface
    public interface InteractHandler {
        /**
         * @param car   the car (null: a bogie whose car is not known on this side)
         * @param bogie the bogie that was clicked, null when the body was clicked
         * @return PASS: RTM continues (next handler, then its own handling); anything else ends the interaction with
         * that result. Return the same kind of result on both sides.
         */
        InteractionResult onInteract(Player player, InteractionHand hand, EntityTrainBase car, EntityBogie bogie);
    }

    private static final List<PlaceHandler> PLACE = new CopyOnWriteArrayList<>();
    private static final List<BreakHandler> BREAK = new CopyOnWriteArrayList<>();
    private static final List<InteractHandler> INTERACT = new CopyOnWriteArrayList<>();
    private static final List<Consumer<EntityTrainBase>> SPAWNED = new CopyOnWriteArrayList<>();
    private static final List<Consumer<EntityTrainBase>> REMOVED = new CopyOnWriteArrayList<>();
    private static final java.util.Set<Object> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void onPlace(PlaceHandler handler) {
        PLACE.add(handler);
    }

    public static void onBreak(BreakHandler handler) {
        BREAK.add(handler);
    }

    public static void onInteract(InteractHandler handler) {
        INTERACT.add(handler);
    }

    public static void onSpawned(Consumer<EntityTrainBase> callback) {
        SPAWNED.add(callback);
    }

    public static void onRemoved(Consumer<EntityTrainBase> callback) {
        REMOVED.add(callback);
    }

    /** removes a handler / callback registered with any of the methods above */
    public static void unregister(Object handler) {
        PLACE.remove(handler);
        BREAK.remove(handler);
        INTERACT.remove(handler);
        SPAWNED.remove(handler);
        REMOVED.remove(handler);
    }

    // ---- called by RTM ----

    /** RTM (ItemTrain): PASS = place as usual */
    public static InteractionResult firePlace(Player player, ItemStack stack, Level level, BlockPos pos) {
        for (PlaceHandler h : PLACE) {
            try {
                InteractionResult r = h.onPlace(player, stack, level, pos);
                if (r != null && r != InteractionResult.PASS) {
                    return r;
                }
            } catch (Throwable t) {
                report(h, t);
            }
        }
        return InteractionResult.PASS;
    }

    /** RTM (EntityTrainBase#attackEntityFrom): true = do not break */
    public static boolean fireBreak(Player player, EntityTrainBase car) {
        for (BreakHandler h : BREAK) {
            try {
                if (h.onBreak(player, car)) {
                    return true;
                }
            } catch (Throwable t) {
                report(h, t);
            }
        }
        return false;
    }

    /** RTM (EntityTrainBase / EntityBogie #interact): PASS = handle as usual */
    public static InteractionResult fireInteract(Player player, InteractionHand hand, EntityTrainBase car, EntityBogie bogie) {
        if (INTERACT.isEmpty()) {
            return InteractionResult.PASS;
        }
        for (InteractHandler h : INTERACT) {
            try {
                InteractionResult r = h.onInteract(player, hand, car, bogie);
                if (r != null && r != InteractionResult.PASS) {
                    return r;
                }
            } catch (Throwable t) {
                report(h, t);
            }
        }
        return InteractionResult.PASS;
    }

    /** RTM (EntityTrainBase#spawnTrain) */
    public static void fireSpawned(EntityTrainBase car) {
        if (car.level().isClientSide) {
            return;
        }
        for (Consumer<EntityTrainBase> c : SPAWNED) {
            try {
                c.accept(car);
            } catch (Throwable t) {
                report(c, t);
            }
        }
    }

    /** RTM (EntityTrainBase#setDead, server) */
    public static void fireRemoved(EntityTrainBase car) {
        for (Consumer<EntityTrainBase> c : REMOVED) {
            try {
                c.accept(car);
            } catch (Throwable t) {
                report(c, t);
            }
        }
    }

    /** handlers are foreign code (add-on mods, pack scripts): whatever one throws is reported and the game goes on */
    static void report(Object handler, Throwable t) {
        if (REPORTED.add(handler)) {
            RTMCore.LOGGER.error("[RTM] add-on train hook {} failed (reported once, skipped)", handler, t);
        }
    }
}
