package tw.com.c_trec.rtmr.train.controller;

/**
 * The lever of the ZUIKI one handle controllers: EB, B8 to B1, N, P1 to P5, reported as fixed values of one axis with
 * nothing in between. The table was read from a ZKNS-012; rounding differs a little between systems, so the nearest
 * value counts.
 */
public enum LeverPosition {
    EB(-9, -1.0F), B8(-8, -0.9609F), B7(-7, -0.8516F), B6(-6, -0.75F), B5(-5, -0.6406F), B4(-4, -0.5312F), B3(-3, -0.4297F),
    B2(-2, -0.3203F), B1(-1, -0.2109F), N(0, 0.0F), P1(1, 0.2381F), P2(2, 0.4286F), P3(3, 0.6111F), P4(4, 0.8016F), P5(5, 1.0F);

    private static final int POWER_STEPS = P5.step;
    private static final int BRAKE_STEPS = -B8.step;

    private final int step;
    final float axisValue;

    LeverPosition(int step, float axisValue) {
        this.step = step;
        this.axisValue = axisValue;
    }

    public static LeverPosition fromAxis(float value) {
        LeverPosition nearest = N;
        for (LeverPosition position : values()) {
            if (Math.abs(position.axisValue - value) < Math.abs(nearest.axisValue - value)) {
                nearest = position;
            }
        }
        return nearest;
    }

    /**
     * the notch of a car for this position: EB is always the car's emergency brake; otherwise the same number, the
     * positions beyond the car's last notch staying at that one. A car with more notches than the lever has them spread
     * over it, so that P5 / B8 is its strongest power / service brake.
     *
     * @param powerNotches   the car's highest power notch
     * @param emergencyNotch the car's emergency brake notch (negative; the service brakes are the ones before it)
     */
    public int notchFor(int powerNotches, int emergencyNotch) {
        if (this == EB) {
            return emergencyNotch;
        }
        return this.step > 0 ? scale(this.step, POWER_STEPS, powerNotches)
                : -scale(-this.step, BRAKE_STEPS, Math.max(0, -emergencyNotch - 1));
    }

    private static int scale(int step, int steps, int notches) {
        return notches <= steps ? Math.min(step, notches) : Math.round((float) step * notches / steps);
    }
}
