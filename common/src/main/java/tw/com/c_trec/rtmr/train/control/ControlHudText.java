package tw.com.c_trec.rtmr.train.control;

import java.util.Locale;

/**
 * The train HUD text of the effective command (TrainControl, RTMConfig#controlSourceDetail):
 * a command between two notches shows how far it goes, only on the HUD. Sound scripts, gauges and getEffectiveNotch()
 * keep the whole notch.
 * <ul>
 * <li>decimal (default): the position on the car's own notches, one decimal, e.g. "P3.1", "B4.6"</li>
 * <li>steps: the whole notch and the automatic step, e.g. "P3 (22/35)", "B5 (23/34)"; stepless cars show percent</li>
 * <li>percent: the whole notch and the share of the highest power / service brake, e.g. "P3 63%"</li>
 * <li>none: the whole notch only</li>
 * </ul>
 * A command on a whole notch, N and EB show as RTM shows them.
 */
public final class ControlHudText {
    public static final String DECIMAL = "decimal", STEPS = "steps", PERCENT = "percent", NONE = "none";
    /** a position closer than this to a notch is that notch (the synced ratios have 1/255 resolution) */
    private static final float WHOLE = 0.03F;

    private ControlHudText() {
    }

    /** the configured mode, unknown values = decimal */
    public static String mode(String configured) {
        String m = configured == null ? "" : configured.trim().toLowerCase(Locale.ROOT);
        return STEPS.equals(m) || PERCENT.equals(m) || NONE.equals(m) ? m : DECIMAL;
    }

    public static String notchName(int notch, int eb) {
        if (notch > 0) return "P" + notch;
        if (notch == 0) return "N";
        return eb < 0 && notch <= eb ? "EB" : "B" + (-notch);
    }

    /**
     * @param notch      the effective notch (EntityTrainBase#getEffectiveNotch)
     * @param powerRatio effective traction 0..1 of the highest power notch
     * @param brakeRatio effective service brake 0..1 of the highest service brake
     * @param emergency  the effective command is EB
     */
    public static String effective(int notch, float powerRatio, float brakeRatio, boolean emergency, CarProfile p, String mode) {
        String whole = notchName(notch, p.emergencyNotch);
        if (emergency || NONE.equals(mode)) {
            return whole;
        }
        boolean brake = brakeRatio > 0.0F;
        float ratio = brake ? brakeRatio : powerRatio;
        int notches = brake ? p.serviceBrakes : p.powerNotches;
        if (!(ratio > 0.0F) || notches <= 0) {
            return whole;
        }
        float pos = ratio * notches;
        if (Math.abs(pos - Math.round(pos)) < WHOLE) {
            return whole;
        }
        String prefix = brake ? "B" : "P";
        switch (mode) {
            case STEPS:
                if (!p.stepless) {
                    int steps = brake ? p.autoBrakeSteps - 1 : p.autoPowerSteps;
                    return whole + " (" + Math.round(ratio * steps) + "/" + steps + ")";
                }
                return whole + " " + Math.round(ratio * 100.0F) + "%";
            case PERCENT:
                return whole + " " + Math.round(ratio * 100.0F) + "%";
            default:
                String d = String.format(Locale.ROOT, "%.1f", pos);
                return prefix + (d.endsWith(".0") ? d.substring(0, d.length() - 2) : d);
        }
    }
}
