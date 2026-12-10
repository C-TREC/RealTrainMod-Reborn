package tw.com.c_trec.rtmr.train.control;

import jp.ngt.rtm.modelpack.cfg.TrainConfig;

/**
 * The notch layout of one train model as the automatic control sees it (TrainControl, user decisions 2026-12-10).
 * <p>
 * Positions are measured on the car's own notches: power 0 .. {@link #powerNotches} (P1 = 1), service brake
 * 0 .. {@link #serviceBrakes} (B1 = 1); the emergency brake is a flag. A position between two notches is a stepless
 * command (interpolated by {@link ControlPhysics}).
 * <p>
 * The automatic systems' own steps ({@code autoControlSteps}, default 35 / 35): power step k = k / autoPowerSteps of the
 * highest power notch; brake step k (1 .. autoBrakeSteps - 1) = k / (autoBrakeSteps - 1) of the highest service brake;
 * brake step autoBrakeSteps = EB.
 */
public final class CarProfile {
    public static final int DEFAULT_AUTO_STEPS = 35;
    /** positions closer than this to a notch count as that notch */
    static final float EPS = 1.0E-4F;

    /** highest power notch (TrainConfig#getPowerNotchCount) */
    public final int powerNotches;
    /** highest service brake notch: deccelerations.length - 2 (B7 with the default table), 0 when the car has only EB */
    public final int serviceBrakes;
    /** the emergency brake notch, -(deccelerations.length - 1); 0 when the car has no brake at all */
    public final int emergencyNotch;
    public final int autoPowerSteps;
    /** brake steps of the automatic systems including EB (the last one) */
    public final int autoBrakeSteps;
    public final boolean stepless;
    /** the car's deceleration table (deccelerations: [0] coasting, [1..] brakes, negative), for km/h/s requests */
    private final float[] decelerations;

    CarProfile(int powerNotches, int decelerationCount, int autoPowerSteps, int autoBrakeSteps, boolean stepless, float[] decelerations) {
        this.powerNotches = Math.max(0, powerNotches);
        this.serviceBrakes = Math.max(0, decelerationCount - 2);
        this.emergencyNotch = decelerationCount >= 2 ? -(decelerationCount - 1) : 0;
        this.autoPowerSteps = Math.max(1, autoPowerSteps);
        this.autoBrakeSteps = Math.max(2, autoBrakeSteps);
        this.stepless = stepless;
        this.decelerations = decelerations;
    }

    public static CarProfile of(TrainConfig cfg) {
        int[] steps = cfg.autoControlSteps;
        int p = steps != null && steps.length == 2 ? steps[0] : DEFAULT_AUTO_STEPS;
        int b = steps != null && steps.length == 2 ? steps[1] : DEFAULT_AUTO_STEPS;
        return new CarProfile(cfg.getPowerNotchCount(), cfg.deccelerations.length, p, b, cfg.autoControlStepless, cfg.deccelerations);
    }

    /** a profile from raw numbers (self tests) */
    public static CarProfile of(int powerNotches, float[] decelerations, int autoPowerSteps, int autoBrakeSteps, boolean stepless) {
        return new CarProfile(powerNotches, decelerations.length, autoPowerSteps, autoBrakeSteps, stepless, decelerations);
    }

    public boolean hasBrake() {
        return this.emergencyNotch < 0;
    }

    /** the highest service brake as a deceleration (km/h/s, positive), 0 without service brakes */
    public float maxServiceDeceleration() {
        return this.serviceBrakes > 0 ? Math.abs(this.decelerations[this.serviceBrakes]) * 1440.0F : 0.0F;
    }

    // ---- automatic steps / ratios -> positions ----

    /** power position of an automatic power step (1 .. autoPowerSteps) */
    float powerOfStep(int step) {
        return (float) Math.min(step, this.autoPowerSteps) / (float) this.autoPowerSteps * this.powerNotches;
    }

    /** service brake position of an automatic brake step (1 .. autoBrakeSteps - 1) */
    float brakeOfStep(int step) {
        return (float) Math.min(step, this.autoBrakeSteps - 1) / (float) (this.autoBrakeSteps - 1) * this.serviceBrakes;
    }

    /** a power ratio (0..1) rounded to the automatic steps unless stepless; a ratio above 0 keeps at least one step */
    float quantizePower(float ratio) {
        float r = clamp01(ratio);
        if (this.stepless || r == 0.0F) {
            return r;
        }
        return (float) Math.max(1, Math.round(r * this.autoPowerSteps)) / (float) this.autoPowerSteps;
    }

    /** a service brake ratio (0..1) rounded to the automatic steps unless stepless; above 0 keeps at least one step */
    float quantizeBrake(float ratio) {
        float r = clamp01(ratio);
        if (this.stepless || r == 0.0F) {
            return r;
        }
        int n = this.autoBrakeSteps - 1;
        return (float) Math.max(1, Math.round(r * n)) / (float) n;
    }

    /**
     * the service brake position that gives this deceleration on the car's table (linear between the notches, from the
     * coasting resistance at 0); above the highest service brake = the highest service brake (never EB)
     *
     * @param kmhps deceleration in km/h/s (positive)
     */
    float brakeOfDeceleration(float kmhps) {
        if (!(kmhps > 0.0F) || this.serviceBrakes == 0) {
            return 0.0F;
        }
        float want = kmhps / 1440.0F;
        float prev = Math.abs(this.decelerations[0]);
        if (want <= prev) {
            return 0.0F;
        }
        for (int k = 1; k <= this.serviceBrakes; ++k) {
            float cur = Math.abs(this.decelerations[k]);
            if (want <= cur) {
                return cur > prev ? (k - 1) + (want - prev) / (cur - prev) : k;
            }
            prev = cur;
        }
        return this.serviceBrakes;
    }

    // ---- positions -> notch ----

    /**
     * the car notch reported for a position (getEffectiveNotch): EB -> the EB notch; a brake rounds up to the next
     * stronger notch (at least B1); power rounds down, at least P1; nothing = 0
     */
    int notchOf(float power, float brake, boolean eb) {
        if (eb) {
            return this.emergencyNotch;
        }
        if (brake > 0.0F) {
            int n = (int) Math.ceil(brake - EPS);
            return -Math.max(1, Math.min(this.serviceBrakes, n));
        }
        if (power > 0.0F) {
            int n = (int) Math.floor(power + EPS);
            return Math.max(1, Math.min(this.powerNotches, n));
        }
        return 0;
    }

    static boolean isWhole(float pos) {
        return Math.abs(pos - Math.round(pos)) <= EPS;
    }

    static float clamp01(float f) {
        return f > 0.0F ? (f < 1.0F ? f : 1.0F) : 0.0F; // NaN -> 0
    }
}
