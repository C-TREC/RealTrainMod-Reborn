package tw.com.c_trec.rtmr.api.train;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import tw.com.c_trec.rtmr.train.control.CarProfile;
import tw.com.c_trec.rtmr.train.control.ControlTicker;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

/**
 * Add-on extension point: automatic train control (ATS, ATC, ATO, TASC ...) with its own command, apart from the
 * driver's lever (docs/en_us/train-control.md). Without any request RTM behaves exactly as without this API.
 *
 * <h2>Lever, requests, effective command</h2>
 * <ul>
 * <li>The <b>lever</b> is RTM's notch ({@code getNotch()}); only the driver, NPCs, commands and {@code setNotch} move it.
 * Automatic systems never move it.</li>
 * <li>Add-ons and pack scripts make <b>requests</b> on <b>channels</b> ({@link #request}, or a {@link Channel} asked
 * every tick).</li>
 * <li>The server combines lever and requests into the <b>effective command</b> of the formation every tick; the train
 * accelerates / brakes by it. Read it with {@link #effectiveNotch}, {@link #powerRatio}, {@link #brakeRatio}.</li>
 * </ul>
 *
 * <h2>Channel kinds and rules</h2>
 * <ul>
 * <li>{@link Kind#PROTECTION} (ATS / ATC): may add braking, limit traction and apply EB.</li>
 * <li>{@link Kind#AUTOMATIC} (ATO / TASC): while active it sets traction and braking instead of the driver; one at a time,
 * the most recently activated one. It cannot release a protection brake.</li>
 * <li>{@link Kind#ASSIST}: may only limit traction.</li>
 * </ul>
 * EB wins; then the strongest brake (compared on the car's own brake table; a driver braking harder always brakes);
 * any brake means no traction; traction is the automatic system's while one is active, else the driver's, then
 * limited by every limit. While an automatic system is active the driver's power notches are ignored (config
 * {@code Train/driverOverridesAuto}: they end it instead, see {@link #onDriverOverride}).
 *
 * <h2>Steps</h2>
 * Automatic systems use their own steps, spread over each car's own notches: by default 35 power steps and 35 brake
 * steps ({@link Command#steps}: +1 .. +35 power, -1 .. -34 service brake, -35 = EB). A train model can declare other
 * step counts ({@code "autoControlSteps": [power, brake incl. EB]}) or stepless control ({@code "autoControlStepless":
 * true}: ratios are not rounded). Between two notches the acceleration is interpolated.
 * <p>
 * Server side; a request on a client is ignored. Requests are not saved: make them again after a restart.
 */
public final class TrainControl {
    private TrainControl() {
    }

    public enum Kind {
        /** ATS / ATC: braking, traction limit, EB */
        PROTECTION,
        /** ATO / TASC: traction and braking instead of the driver */
        AUTOMATIC,
        /** traction limit only */
        ASSIST
    }

    /**
     * What a channel asks for. Power commands of a {@link Kind#PROTECTION} / {@link Kind#ASSIST} channel limit the
     * traction; brake commands of an ASSIST channel are ignored.
     */
    public static final class Command {
        public enum Type {
            /** automatic step: &gt; 0 power, 0 coast, &lt; 0 brake, the last brake step = EB */
            STEPS,
            /** power ratio 0..1 of the car's highest power notch */
            POWER_RATIO,
            /** service brake ratio 0..1 of the car's highest service brake (1 = the highest service brake, not EB) */
            BRAKE_RATIO,
            /** service brake giving this deceleration (km/h/s) on the car's table, at most the highest service brake */
            DECELERATION,
            /** a notch of the car itself (its EB notch = EB) */
            CAR_NOTCH,
            EMERGENCY,
            /** traction limit as a ratio 0..1 */
            POWER_LIMIT_RATIO,
            /** traction limit in automatic power steps */
            POWER_LIMIT_STEPS
        }

        private final Type type;
        private final float value;

        private Command(Type type, float value) {
            this.type = type;
            this.value = value;
        }

        public Type type() {
            return this.type;
        }

        public float value() {
            return this.value;
        }

        /** an automatic step: +1 .. +powerSteps power, 0 coast, -1 .. -(brakeSteps - 1) service brake, -brakeSteps EB */
        public static Command steps(int step) {
            return new Command(Type.STEPS, step);
        }

        public static Command power(float ratio) {
            return new Command(Type.POWER_RATIO, ratio);
        }

        public static Command coast() {
            return power(0.0F);
        }

        public static Command brake(float ratio) {
            return new Command(Type.BRAKE_RATIO, ratio);
        }

        public static Command deceleration(float kmhps) {
            return new Command(Type.DECELERATION, kmhps);
        }

        public static Command carNotch(int notch) {
            return new Command(Type.CAR_NOTCH, notch);
        }

        public static Command emergency() {
            return new Command(Type.EMERGENCY, 0.0F);
        }

        public static Command powerLimit(float ratio) {
            return new Command(Type.POWER_LIMIT_RATIO, ratio);
        }

        public static Command powerLimitSteps(int steps) {
            return new Command(Type.POWER_LIMIT_STEPS, steps);
        }

        @Override
        public String toString() {
            return this.type + "(" + this.value + ")";
        }
    }

    /**
     * A channel asked every server tick for every control car (pull style). Keep {@link #poll} cheap.
     */
    public interface Channel {
        /** unique id, "modid:name" */
        String id();

        Kind kind();

        /** the request for this control car's formation this tick, null = none */
        Command poll(EntityTrainBase controlCar);

        /** {@code Train/driverOverridesAuto}: the driver took over from this AUTOMATIC channel (ignored until poll returns null once) */
        default void onDriverOverride(EntityTrainBase controlCar) {
        }
    }

    /** no expiry: the request stays until {@link #release} (or the server stops) */
    public static final int UNTIL_RELEASED = -1;

    private static final List<Channel> CHANNELS = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<EntityTrainBase, String>> OVERRIDE_LISTENERS = new CopyOnWriteArrayList<>();

    // ---- requests ----

    /**
     * Server: a request of channel {@code channelId} for the formation of {@code car} (any car of it), replacing the
     * channel's previous one. It lasts {@code ttlTicks} ticks ({@link #UNTIL_RELEASED}: until released); make it
     * again every tick or before it runs out.
     *
     * @return false on a client or with an invalid argument (nothing changes)
     */
    public static boolean request(EntityTrainBase car, String channelId, Kind kind, Command command, int ttlTicks) {
        return ControlTicker.request(car, channelId, kind, command, ttlTicks);
    }

    /** server: removes the channel's request from the formation of {@code car} */
    public static void release(EntityTrainBase car, String channelId) {
        ControlTicker.release(car, channelId);
    }

    public static void registerChannel(Channel channel) {
        CHANNELS.add(channel);
    }

    public static void unregisterChannel(Channel channel) {
        CHANNELS.remove(channel);
    }

    /** RTM: the registered channels */
    public static List<Channel> channels() {
        return CHANNELS;
    }

    /**
     * {@code Train/driverOverridesAuto}: called with the control car and the AUTOMATIC channel the driver took over from
     * (pushed requests: ignored until {@link #release}d or expired)
     */
    public static void onDriverOverride(BiConsumer<EntityTrainBase, String> listener) {
        OVERRIDE_LISTENERS.add(listener);
    }

    public static void removeDriverOverrideListener(BiConsumer<EntityTrainBase, String> listener) {
        OVERRIDE_LISTENERS.remove(listener);
    }

    /** RTM */
    public static void fireDriverOverride(EntityTrainBase controlCar, String channelId) {
        for (BiConsumer<EntityTrainBase, String> l : OVERRIDE_LISTENERS) {
            try {
                l.accept(controlCar, channelId);
            } catch (Throwable t) {
                // an add-on's listener, which never breaks the game (TrainEvents#report)
                TrainEvents.report(l, t);
            }
        }
    }

    // ---- reading (both sides) ----

    /** the effective notch: the lever without automatic systems, else the car notch of the effective command */
    public static int effectiveNotch(EntityTrainBase car) {
        return car.getEffectiveNotch();
    }

    /** effective traction 0..1 of the car's highest power notch */
    public static float powerRatio(EntityTrainBase car) {
        return car.getPowerRatio();
    }

    /** effective service brake 0..1 of the car's highest service brake; 1 under EB */
    public static float brakeRatio(EntityTrainBase car) {
        return car.getBrakeRatio();
    }

    public static boolean isEmergencyBrake(EntityTrainBase car) {
        return car.isEffectiveEmergencyBrake();
    }

    /** the channel that decides the effective command, "" = the driver's lever */
    public static String activeChannel(EntityTrainBase car) {
        return car.getControlSource();
    }

    /** true while any automatic system takes part (the effective command may still equal the lever) */
    public static boolean isControlled(EntityTrainBase car) {
        return car.isControlActive();
    }

    // ---- the car's layout ----

    public static int powerSteps(EntityTrainBase car) {
        return profile(car).powerNotches;
    }

    public static int serviceBrakeSteps(EntityTrainBase car) {
        return profile(car).serviceBrakes;
    }

    /** the car's EB notch (-8 with the default table) */
    public static int emergencyNotch(EntityTrainBase car) {
        return profile(car).emergencyNotch;
    }

    /** the highest service brake in km/h/s */
    public static float maxServiceBrake(EntityTrainBase car) {
        return profile(car).maxServiceDeceleration();
    }

    /** {power steps, brake steps incl. EB} of the automatic systems on this car */
    public static int[] autoSteps(EntityTrainBase car) {
        CarProfile p = profile(car);
        return new int[]{p.autoPowerSteps, p.autoBrakeSteps};
    }

    public static boolean isStepless(EntityTrainBase car) {
        return profile(car).stepless;
    }

    private static CarProfile profile(EntityTrainBase car) {
        TrainConfig cfg = car.getResourceState().getResourceSet().getConfig();
        return cfg.getControlProfile();
    }
}
