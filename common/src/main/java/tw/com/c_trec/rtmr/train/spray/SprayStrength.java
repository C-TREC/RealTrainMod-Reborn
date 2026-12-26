package tw.com.c_trec.rtmr.train.spray;

import net.minecraft.util.Mth;

/**
 * What a train does to the snow under it, all of it growing with its speed. {@code share}: 0 where it begins, 1 at
 * {@link #FULL}; {@code puffs}: per tick and side of a bogie; {@code height}: of the cloud above the rails; {@code size}:
 * half the width of a grown puff; {@code outward}: speed away from the track; {@code carried}: the part of the train's
 * speed the powder keeps; {@code lift}: how strongly the air carries powder up
 */
record SprayStrength(double share, double puffs, double height, double size, double outward, double carried, double lift, float alpha) {
    static final double KMH = 72.0D;
    /** in km/h: slower trains leave the snow where it is */
    static final double SLOWEST = 15.0D;
    private static final double FULL = 130.0D;
    /** faster than {@link #FULL} it goes on growing up to here */
    private static final double MOST = 1.35D;

    static SprayStrength of(double kmh) {
        double share = Mth.clamp((kmh - SLOWEST) / (FULL - SLOWEST), 0.0D, MOST);
        return new SprayStrength(share, 3.2D * share, 0.3D + 2.0D * Math.pow(share, 1.3D), 0.4D + 0.7D * share,
                0.02D + 0.07D * share, 0.15D + 0.3D * share, 0.003D + 0.005D * share, (float) Math.min(0.6D, 0.46D + 0.12D * share));
    }

    boolean isNone() {
        return this.share <= 0.0D;
    }
}
