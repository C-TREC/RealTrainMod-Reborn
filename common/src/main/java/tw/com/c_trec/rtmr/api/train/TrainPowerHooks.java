package tw.com.c_trec.rtmr.api.train;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationEntry;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Add-on extension point: control power and traction / brake force of RTM's trains. Without add-ons every car is
 * powered and every factor is 1, so RTM behaves as it does without this API.
 *
 * <h2>Control power</h2>
 * A per car flag, saved with the car and synced to the clients. While a car has no control power:
 * <ul>
 * <li>its lights read as off: {@code getVehicleState(Light / InteriorLight)} returns 0 (renderers and pack scripts);
 * the stored switch position is kept and shows again when the power comes back,</li>
 * <li>its doors cannot be opened or closed (a Door state change through the car is ignored: keys, GUI, commands,
 * scripts; doors stay as they are),</li>
 * <li>its on-board signalling does not run: RTM's ATS (signal 1 count, stop after 100 ticks).</li>
 * </ul>
 * Set it for the whole formation with {@link #setControlPower(EntityTrainBase, boolean)}; when cars are coupled /
 * uncoupled the add-on sets it again (RTM does not merge it).
 *
 * <h2>Traction / brake factor</h2>
 * RTM computes the formation's acceleration on its control car (EntityTrainBase#updateSpeed, server) from the notch:
 * {@code EnumNotch.getAcceleration} (RealityCatenary's TractionMixin scales that call; it keeps working). The value is
 * then multiplied by the product of the registered {@link ForceFactor}s: {@link ForceFactor#traction} for a power notch,
 * {@link ForceFactor#brake} for a brake notch. Each product is clamped to [0, {@link #MAX_TRACTION_FACTOR}] /
 * [0, {@link #MAX_BRAKE_FACTOR}]; a brake never reverses the train. A product of exactly 1 leaves RTM's value untouched.
 * Coasting resistance, slopes, ATS braking and the speed limits of the notches are not scaled.
 */
public final class TrainPowerHooks {
    private TrainPowerHooks() {
    }

    /** highest traction factor (product of all {@link ForceFactor#traction}) */
    public static final float MAX_TRACTION_FACTOR = 2.0F;
    /** highest brake factor (product of all {@link ForceFactor#brake}) */
    public static final float MAX_BRAKE_FACTOR = 2.0F;

    /**
     * A source of force factors, asked every tick for the control car of a moving / powered formation (server). Keep it
     * cheap (read cached state). Return 1 for "no change".
     */
    public interface ForceFactor {
        /** factor of the acceleration of a power notch for the formation of this control car (1 = unchanged) */
        default float traction(EntityTrainBase controlCar) {
            return 1.0F;
        }

        /** factor of the deceleration of a brake notch (incl. emergency) for this control car's formation (1 = unchanged) */
        default float brake(EntityTrainBase controlCar) {
            return 1.0F;
        }
    }

    private static final List<ForceFactor> FACTORS = new CopyOnWriteArrayList<>();

    public static void registerForceFactor(ForceFactor factor) {
        FACTORS.add(factor);
    }

    public static void unregisterForceFactor(ForceFactor factor) {
        FACTORS.remove(factor);
    }

    /** product of all traction factors for this control car, clamped to [0, MAX_TRACTION_FACTOR] (1 without factors) */
    public static float tractionFactor(EntityTrainBase controlCar) {
        return product(controlCar, true);
    }

    /** product of all brake factors for this control car, clamped to [0, MAX_BRAKE_FACTOR] (1 without factors) */
    public static float brakeFactor(EntityTrainBase controlCar) {
        return product(controlCar, false);
    }

    private static float product(EntityTrainBase car, boolean traction) {
        if (FACTORS.isEmpty()) {
            return 1.0F;
        }
        float f = 1.0F;
        for (ForceFactor factor : FACTORS) {
            try {
                float v = traction ? factor.traction(car) : factor.brake(car);
                if (!Float.isNaN(v)) {
                    f *= v;
                }
            } catch (Throwable t) {
                // an add-on's factor, which never breaks the game (TrainEvents#report)
                TrainEvents.report(factor, t);
            }
        }
        return Math.max(0.0F, Math.min(traction ? MAX_TRACTION_FACTOR : MAX_BRAKE_FACTOR, f));
    }

    /**
     * RTM (EntityTrainBase#updateSpeed): the notch acceleration {@code accel} RTM computed for {@code notch} at the
     * speed {@code absSpeed}, times the factor. Unchanged without factors, for notch 0, or with a factor of 1.
     */
    public static float applyForceFactor(EntityTrainBase controlCar, int notch, float absSpeed, float accel) {
        if (FACTORS.isEmpty() || notch == 0) {
            return accel;
        }
        if (notch > 0) {
            float f = tractionFactor(controlCar);
            return f == 1.0F ? accel : accel * f;
        }
        float f = brakeFactor(controlCar);
        if (f == 1.0F) {
            return accel;
        }
        float scaled = accel * f;
        // as EnumNotch.getAcceleration: a brake stops the train, never reverses it
        return absSpeed + scaled < 0.0F ? -absSpeed : scaled;
    }

    // ---- control power ----

    /** true (default) unless an add-on cut the control power of this car (both sides) */
    public static boolean hasControlPower(EntityTrainBase car) {
        return !car.isControlPowerCut();
    }

    /** server: sets the control power of every car of the car's formation (only this car without a formation) */
    public static void setControlPower(EntityTrainBase car, boolean powered) {
        Formation formation = car.getFormation();
        boolean self = false;
        if (formation != null) {
            for (FormationEntry entry : formation.entries) {
                if (entry != null && entry.train != null) {
                    entry.train.setControlPowerCut(!powered);
                    self |= entry.train == car;
                }
            }
        }
        if (!self) {
            car.setControlPowerCut(!powered);
        }
    }

    /** server: sets the control power of this car only */
    public static void setCarControlPower(EntityTrainBase car, boolean powered) {
        car.setControlPowerCut(!powered);
    }
}
