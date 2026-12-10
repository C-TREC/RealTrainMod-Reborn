package tw.com.c_trec.rtmr.train.control;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.EnumNotch;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;

/**
 * The acceleration of a stepless command between two notches (TrainControl, user decision 2026-12-10): the two
 * neighbouring notches are computed the way RTM computes a notch (table, speed cut-off, or the pack's variable
 * acceleration / deceleration script, called once per notch with getEffectiveNotch() returning that notch) and
 * interpolated linearly. Between 0 and the first notch: traction from 0, braking from the coasting resistance.
 */
public final class ControlPhysics {
    private ControlPhysics() {
    }

    /** one notch's value: k = 1 .. (power) or 1 .. (service brake) */
    @FunctionalInterface
    public interface StepValue {
        float of(int k);
    }

    /**
     * linear interpolation at {@code pos} between the neighbouring notches; {@code zero} is the value at 0
     * (pos must be &gt; 0)
     */
    public static float interpolate(float pos, float zero, StepValue step) {
        int n = (int) Math.floor(pos);
        float t = pos - n;
        float lo = n == 0 ? zero : step.of(n);
        if (t <= CarProfile.EPS) {
            return lo;
        }
        float hi = step.of(n + 1);
        return lo + (hi - lo) * t;
    }

    /** EnumNotch#getAcceleration for a fractional result (server, control car) */
    public static float acceleration(ControlResult r, float prevSpeed, TrainConfig cfg, EntityTrainBase train) {
        if (r.power > 0.0F) {
            // each power notch as RTM computes it: 0 above its speed cut-off, else the table / the script
            return interpolate(r.power, 0.0F, k -> withScriptNotch(train, k, () -> EnumNotch.getNotchAcceleration(k, prevSpeed, cfg, train)));
        }
        float dec = interpolate(r.brake, cfg.deccelerations[0], k -> withScriptNotch(train, -k, () -> EnumNotch.getNotchDeceleration(-k, prevSpeed, cfg, train)));
        // as EnumNotch: a brake stops the train, never reverses it
        float absSpeed = Math.abs(prevSpeed);
        return absSpeed + dec < 0.0F ? -absSpeed : dec;
    }

    private interface FloatCall {
        float call();
    }

    /** runs the call with getEffectiveNotch() of the car returning {@code notch} (the pack script reads it) */
    private static float withScriptNotch(EntityTrainBase train, int notch, FloatCall call) {
        int prev = train.setScriptNotch(notch);
        try {
            return call.call();
        } finally {
            train.setScriptNotch(prev);
        }
    }
}
