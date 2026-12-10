package tw.com.c_trec.rtmr.train.control;

/**
 * The effective command of a formation for one tick (server, on its control car): what EntityTrainBase#updateSpeed uses
 * instead of the lever while any automatic system takes part.
 */
public final class ControlResult {
    /** power position on the car's notches (0 .. powerNotches), 0 while braking */
    public final float power;
    /** service brake position (0 .. serviceBrakes), 0 under EB */
    public final float brake;
    public final boolean emergency;
    /** the channel that decided the result, "" = the driver's lever */
    public final String source;
    /** the car notch reported for it (CarProfile#notchOf) */
    public final int notch;
    /** true = between two notches: the acceleration is interpolated (ControlPhysics) */
    public final boolean fractional;
    public final float powerRatio;
    public final float brakeRatio;

    ControlResult(CarProfile profile, float power, float brake, boolean emergency, String source) {
        this.emergency = emergency;
        this.brake = emergency ? 0.0F : brake;
        this.power = emergency || brake > 0.0F ? 0.0F : power;
        this.source = source;
        this.notch = profile.notchOf(this.power, this.brake, emergency);
        this.fractional = !emergency && (this.brake > 0.0F ? !CarProfile.isWhole(this.brake) : this.power > 0.0F && !CarProfile.isWhole(this.power));
        this.powerRatio = profile.powerNotches > 0 ? CarProfile.clamp01(this.power / profile.powerNotches) : 0.0F;
        this.brakeRatio = emergency ? 1.0F : profile.serviceBrakes > 0 ? CarProfile.clamp01(this.brake / profile.serviceBrakes) : 0.0F;
    }

    /**
     * the synced form (EntityTrainBase RTMR_CONTROL): notch byte | power ratio * 255 | brake ratio * 255 | flags (EB,
     * active). Never 0 (the active flag), 0 = no automatic system takes part.
     */
    public int pack() {
        int p = Math.round(this.powerRatio * 255.0F);
        int b = Math.round(this.brakeRatio * 255.0F);
        return (this.notch & 0xFF) | (p << 8) | (b << 16) | (this.emergency ? FLAG_EB : 0) | FLAG_ACTIVE;
    }

    public static final int FLAG_EB = 1 << 24;
    public static final int FLAG_ACTIVE = 1 << 25;

    public static int notchOf(int packed) {
        return (byte) (packed & 0xFF);
    }

    public static float powerRatioOf(int packed) {
        return ((packed >> 8) & 0xFF) / 255.0F;
    }

    public static float brakeRatioOf(int packed) {
        return ((packed >> 16) & 0xFF) / 255.0F;
    }

    public static boolean emergencyOf(int packed) {
        return (packed & FLAG_EB) != 0;
    }

    @Override
    public String toString() {
        return "ControlResult{notch " + this.notch + ", power " + this.power + ", brake " + this.brake + (this.emergency ? ", EB" : "")
                + (this.fractional ? ", fractional" : "") + ", source '" + this.source + "'}";
    }
}
