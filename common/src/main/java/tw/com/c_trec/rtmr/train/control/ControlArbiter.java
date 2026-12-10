package tw.com.c_trec.rtmr.train.control;

import tw.com.c_trec.rtmr.api.train.TrainControl.Command;
import tw.com.c_trec.rtmr.api.train.TrainControl.Kind;

import java.util.List;

/**
 * The arbitration of lever and channel requests (TrainControl rules, user decisions 2026-12-10). Pure: no world access,
 * so the self test checks it on made-up cars.
 */
public final class ControlArbiter {
    private ControlArbiter() {
    }

    /** a request resolved on one car: positions on the car's own notches */
    public static final class Demand {
        /** power position, NaN = none */
        public float power = Float.NaN;
        /** service brake position, 0 = none */
        public float brake;
        public boolean emergency;
        /** traction limit (power position), NaN = none */
        public float limit = Float.NaN;

        @Override
        public String toString() {
            return "Demand{power " + this.power + ", brake " + this.brake + (this.emergency ? ", EB" : "") + ", limit " + this.limit + "}";
        }
    }

    /** one active channel this tick */
    public record Entry(String id, Kind kind, Command command, long since) {
    }

    /** the command of a channel on this car, filtered by its kind (null command = nothing) */
    public static Demand resolve(CarProfile p, Kind kind, Command c) {
        Demand d = new Demand();
        if (c == null || kind == null) {
            return d;
        }
        float v = c.value();
        switch (c.type()) {
            case STEPS -> {
                int s = Float.isNaN(v) ? 0 : Math.round(v);
                if (s > 0) {
                    d.power = p.powerOfStep(s);
                } else if (s == 0) {
                    d.power = 0.0F;
                } else if (-s >= p.autoBrakeSteps) {
                    d.emergency = true;
                } else {
                    d.brake = p.brakeOfStep(-s);
                }
            }
            case POWER_RATIO -> d.power = p.quantizePower(v) * p.powerNotches;
            case BRAKE_RATIO -> d.brake = p.quantizeBrake(v) * p.serviceBrakes;
            case DECELERATION -> {
                float b = p.brakeOfDeceleration(v);
                d.brake = p.serviceBrakes > 0 ? p.quantizeBrake(b / p.serviceBrakes) * p.serviceBrakes : 0.0F;
            }
            case CAR_NOTCH -> {
                int n = Float.isNaN(v) ? 0 : Math.round(v);
                if (n > 0) {
                    d.power = Math.min(n, p.powerNotches);
                } else if (n == 0) {
                    d.power = 0.0F;
                } else if (p.hasBrake() && n <= p.emergencyNotch) {
                    d.emergency = true;
                } else {
                    d.brake = Math.min(-n, p.serviceBrakes);
                }
            }
            case EMERGENCY -> d.emergency = true;
            case POWER_LIMIT_RATIO -> d.limit = p.quantizePower(v) * p.powerNotches;
            case POWER_LIMIT_STEPS -> {
                int s = Float.isNaN(v) ? 0 : Math.round(v);
                d.limit = s <= 0 ? 0.0F : p.powerOfStep(s);
            }
        }
        // a car with only an EB notch: any service brake is EB; a car without brakes cannot brake
        if (d.brake > 0.0F && p.serviceBrakes == 0) {
            d.brake = 0.0F;
            d.emergency = true;
        }
        if (!p.hasBrake()) {
            d.brake = 0.0F;
            d.emergency = false;
        }
        switch (kind) {
            case PROTECTION -> {
                // power only as a limit
                if (!Float.isNaN(d.power)) {
                    d.limit = Float.isNaN(d.limit) ? d.power : Math.min(d.limit, d.power);
                    d.power = Float.NaN;
                }
            }
            case ASSIST -> {
                if (!Float.isNaN(d.power)) {
                    d.limit = Float.isNaN(d.limit) ? d.power : Math.min(d.limit, d.power);
                    d.power = Float.NaN;
                }
                d.brake = 0.0F;
                d.emergency = false;
            }
            case AUTOMATIC -> {
            }
        }
        return d;
    }

    /** the AUTOMATIC channel in charge: the most recently activated one that the driver did not take over from */
    public static Entry activeAutomatic(List<Entry> entries, java.util.Map<String, Long> suspended) {
        Entry auto = null;
        for (Entry e : entries) {
            if (e.kind() == Kind.AUTOMATIC && !isSuspended(e, suspended)
                    && (auto == null || e.since() > auto.since() || (e.since() == auto.since() && e.id().compareTo(auto.id()) < 0))) {
                auto = e;
            }
        }
        return auto;
    }

    /** taken over by the driver: the same channel, still the activation the driver took over from */
    static boolean isSuspended(Entry e, java.util.Map<String, Long> suspended) {
        if (suspended == null || suspended.isEmpty()) {
            return false;
        }
        Long since = suspended.get(e.id());
        return since != null && since == e.since();
    }

    /**
     * lever + requests -> effective command.
     *
     * @param lever     the driver's notch
     * @param entries   the channels taking part this tick
     * @param suspended AUTOMATIC channels the driver took over from (id -> the activation, its since), may be null
     * @param demands   out (may be null): the resolved demand of each entry, same order
     */
    public static ControlResult arbitrate(CarProfile p, int lever, List<Entry> entries, java.util.Map<String, Long> suspended, Demand[] demands) {
        // the lever on the car's notches
        boolean eb = false;
        float brake = 0.0F, leverPower = 0.0F;
        String ebSource = null, brakeSource = "";
        if (lever > 0) {
            leverPower = Math.min(lever, p.powerNotches);
        } else if (lever < 0) {
            if (p.hasBrake() && lever <= p.emergencyNotch) {
                eb = true;
                ebSource = "";
            } else {
                brake = Math.min(-lever, p.serviceBrakes);
            }
        }

        // the active AUTOMATIC channel: the most recently activated one
        Entry auto = activeAutomatic(entries, suspended);
        Demand autoDemand = null;
        Demand[] resolved = demands != null && demands.length >= entries.size() ? demands : new Demand[entries.size()];
        for (int i = 0; i < entries.size(); ++i) {
            Entry e = entries.get(i);
            resolved[i] = resolve(p, e.kind(), e.command());
            if (e == auto) {
                autoDemand = resolved[i];
            }
        }

        for (int i = 0; i < entries.size(); ++i) {
            Entry e = entries.get(i);
            Demand d = resolved[i];
            if (e.kind() == Kind.AUTOMATIC && e != auto) {
                continue;
            }
            if (d.emergency && !eb) {
                eb = true;
                ebSource = e.id();
            }
            if (d.brake > brake) {
                brake = d.brake;
                brakeSource = e.id();
            }
        }

        if (eb) {
            return new ControlResult(p, 0.0F, 0.0F, true, ebSource);
        }
        if (brake > 0.0F) {
            return new ControlResult(p, 0.0F, brake, false, brakeSource);
        }

        float power;
        String powerSource;
        if (auto != null) {
            power = Float.isNaN(autoDemand.power) ? 0.0F : autoDemand.power;
            powerSource = auto.id();
        } else {
            power = leverPower;
            powerSource = "";
        }
        for (int i = 0; i < entries.size(); ++i) {
            Entry e = entries.get(i);
            Demand d = resolved[i];
            if (e.kind() == Kind.AUTOMATIC && e != auto) {
                continue;
            }
            if (!Float.isNaN(d.limit) && d.limit < power) {
                power = d.limit;
                powerSource = e.id();
            }
        }
        return new ControlResult(p, power, 0.0F, false, powerSource);
    }
}
