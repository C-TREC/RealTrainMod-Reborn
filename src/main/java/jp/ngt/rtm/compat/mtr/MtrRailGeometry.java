package jp.ngt.rtm.compat.mtr;

/**
 * port addition (MTR rail compat): the centre line of one MTR rail, copied out of MTR's {@code RailMath} into plain
 * Java so that RTM can evaluate it on the server thread without touching MTR objects (MTR may run its simulation on
 * another thread). Parameter {@code s} = horizontal distance along the rail from the end MTR's RailMath starts at
 * ({@link MtrRail#ax} ...), 0..{@link #length()}. Positions are MTR's: x / z include the +0.5 block centre offset,
 * y is the node block Y (the RTM rail top is y + 0.0625, see {@link RailMapMtr}).
 */
public abstract class MtrRailGeometry {
    public abstract double length();

    /** out = {x, z} at s (clamped to 0..length) */
    public abstract void pointXZ(double s, double[] out);

    /** out = {dx/ds, dz/ds} (unit) at s (clamped) */
    public abstract void tangent(double s, double[] out);

    /** MTR rail height (node Y based) at s (clamped) */
    public abstract double height(double s);

    /** s (0..length) of the point nearest to (x, z), horizontally */
    public abstract double nearest(double x, double z);

    public double slope(double s) {
        double l = this.length();
        double d = Math.min(1.0E-3D, l * 0.25D);
        double s0 = Math.max(0.0D, s - d);
        double s1 = Math.min(l, s + d);
        return s1 > s0 ? (this.height(s1) - this.height(s0)) / (s1 - s0) : 0.0D;
    }

    /**
     * Exact copy of MTR 4.0.5 {@code org.mtr.core.data.RailMath} (MIT, Jonathan Ho): at most two segments (straight or
     * circular arc, parameter t = arc length), vertical profiles QUADRATIC / TWO_RADII (CABLE rails are not used).
     */
    public static final class Analytic extends MtrRailGeometry {
        public static final int SHAPE_QUADRATIC = 0;
        public static final int SHAPE_TWO_RADII = 1;
        public static final int SHAPE_CABLE = 2;
        /** segments shorter than this are only numerical leftovers of MTR's construction */
        private static final double DEGENERATE = 1.0E-3D;

        private final double h1, k1, r1, tStart1, tEnd1;
        private final double h2, k2, r2, tStart2, tEnd2;
        private final boolean reverseT1, reverseT2, isStraight1, isStraight2;
        private final long yStart, yEnd;
        private final int shape;
        private final double verticalRadius;
        private final double count1, count2, length;

        public Analytic(double h1, double k1, double r1, double tStart1, double tEnd1, boolean reverseT1, boolean isStraight1,
                        double h2, double k2, double r2, double tStart2, double tEnd2, boolean reverseT2, boolean isStraight2,
                        long yStart, long yEnd, int shape, double verticalRadius) {
            this.h1 = h1;
            this.k1 = k1;
            this.r1 = r1;
            this.tStart1 = tStart1;
            this.tEnd1 = tEnd1;
            this.reverseT1 = reverseT1;
            this.isStraight1 = isStraight1;
            this.h2 = h2;
            this.k2 = k2;
            this.r2 = r2;
            this.tStart2 = tStart2;
            this.tEnd2 = tEnd2;
            this.reverseT2 = reverseT2;
            this.isStraight2 = isStraight2;
            this.yStart = yStart;
            this.yEnd = yEnd;
            this.shape = shape;
            this.verticalRadius = verticalRadius;
            this.count1 = Math.abs(tEnd1 - tStart1);
            this.count2 = Math.abs(tEnd2 - tStart2);
            this.length = this.count1 + this.count2;
        }

        @Override
        public double length() {
            return this.length;
        }

        private double clamp(double s) {
            return s < 0.0D ? 0.0D : (s > this.length ? this.length : s);
        }

        @Override
        public void pointXZ(double s, double[] out) {
            double value = this.clamp(s);
            if (value <= this.count1) {
                positionXZ(this.h1, this.k1, this.r1, (this.reverseT1 ? -1 : 1) * value + this.tStart1, this.isStraight1, out);
            } else {
                positionXZ(this.h2, this.k2, this.r2, (this.reverseT2 ? -1 : 1) * (value - this.count1) + this.tStart2, this.isStraight2, out);
            }
        }

        /** MTR RailMath#getPositionXZ, radiusOffset 0 */
        private static void positionXZ(double h, double k, double r, double t, boolean isStraight, double[] out) {
            if (!isStraight) {
                out[0] = h + r * Math.cos(t / r) + 0.5D;
                out[1] = k + r * Math.sin(t / r) + 0.5D;
            } else {
                out[0] = h * t + k * (Math.abs(h) >= 0.5D && Math.abs(k) >= 0.5D ? 0.0D : r) + 0.5D;
                out[1] = k * t + h * r + 0.5D;
            }
        }

        @Override
        public void tangent(double s, double[] out) {
            double value = this.clamp(s);
            // MTR leaves near-zero segments (e.g. a 1e-6 m straight with the opposite direction before a quarter arc):
            // their direction is numerical noise, use the other segment
            boolean first;
            if (this.count1 < DEGENERATE) {
                first = this.count2 < DEGENERATE;
            } else if (this.count2 < DEGENERATE) {
                first = true;
            } else {
                first = value <= this.count1;
            }
            double h = first ? this.h1 : this.h2;
            double k = first ? this.k1 : this.k2;
            double r = first ? this.r1 : this.r2;
            boolean reverse = first ? this.reverseT1 : this.reverseT2;
            boolean straight = first ? this.isStraight1 : this.isStraight2;
            double sign = reverse ? -1.0D : 1.0D;
            if (straight) {
                out[0] = h * sign;
                out[1] = k * sign;
            } else {
                double t = first ? sign * value + this.tStart1 : sign * (value - this.count1) + this.tStart2;
                out[0] = -Math.sin(t / r) * sign;
                out[1] = Math.cos(t / r) * sign;
            }
            double len = Math.sqrt(out[0] * out[0] + out[1] * out[1]);
            if (len > 0.0D) {
                out[0] /= len;
                out[1] /= len;
            }
        }

        @Override
        public double nearest(double x, double z) {
            double[] p = new double[2];
            double best = Double.MAX_VALUE;
            double bestS = 0.0D;
            for (int seg = 0; seg < 2; ++seg) {
                double count = seg == 0 ? this.count1 : this.count2;
                if (count <= 0.0D) continue;
                double offset = seg == 0 ? 0.0D : this.count1;
                double h = seg == 0 ? this.h1 : this.h2;
                double k = seg == 0 ? this.k1 : this.k2;
                double r = seg == 0 ? this.r1 : this.r2;
                double tStart = seg == 0 ? this.tStart1 : this.tStart2;
                boolean reverse = seg == 0 ? this.reverseT1 : this.reverseT2;
                boolean straight = seg == 0 ? this.isStraight1 : this.isStraight2;
                double sign = reverse ? -1.0D : 1.0D;
                double local;
                if (straight) {
                    positionXZ(h, k, r, tStart, true, p);
                    local = ((x - p[0]) * h + (z - p[1]) * k) * sign;
                    local = local < 0.0D ? 0.0D : (local > count ? count : local);
                } else {
                    double t = Math.atan2(z - 0.5D - k, x - 0.5D - h) * r;
                    double period = 2.0D * Math.PI * r;
                    local = (sign * (t - tStart)) % period;
                    if (local < 0.0D) local += period;
                    if (local > count) {
                        // outside the arc: the nearer of its two ends
                        double toStart = period - local;
                        double toEnd = local - count;
                        local = toStart < toEnd ? 0.0D : count;
                    }
                }
                double s = offset + local;
                this.pointXZ(s, p);
                double d = (p[0] - x) * (p[0] - x) + (p[1] - z) * (p[1] - z);
                if (d < best) {
                    best = d;
                    bestS = s;
                }
            }
            return bestS;
        }

        /** MTR RailMath#getPositionY */
        @Override
        public double height(double s) {
            double value = this.clamp(s);
            if (this.yStart == this.yEnd) {
                return (double) this.yStart;
            }
            double len = this.length;
            switch (this.shape) {
                case SHAPE_TWO_RADII:
                    if (this.verticalRadius <= 0.0D) {
                        return value / len * (double) (this.yEnd - this.yStart) + (double) this.yStart;
                    } else {
                        double vTheta = this.getVTheta();
                        double curveLength = Math.sin(vTheta) * this.verticalRadius;
                        double curveHeight = (1.0D - Math.cos(vTheta)) * this.verticalRadius;
                        int sign = this.yStart < this.yEnd ? 1 : -1;
                        if (value < curveLength) {
                            return (double) sign * (this.verticalRadius - Math.sqrt(this.verticalRadius * this.verticalRadius - value * value)) + (double) this.yStart;
                        } else if (value > len - curveLength) {
                            double r = len - value;
                            return (double) (-sign) * (this.verticalRadius - Math.sqrt(this.verticalRadius * this.verticalRadius - r * r)) + (double) this.yEnd;
                        }
                        return (double) sign * ((value - curveLength) / (len - 2.0D * curveLength) * ((double) Math.abs(this.yEnd - this.yStart) - 2.0D * curveHeight) + curveHeight)
                                + (double) this.yStart;
                    }
                case SHAPE_CABLE:
                    if (value < 0.5D) {
                        return (double) this.yStart;
                    } else {
                        if (value > len - 0.5D) {
                            return (double) this.yEnd;
                        }
                        double cableOffsetValue = value - 0.5D;
                        double offsetLength = len - 1.0D;
                        double posY = (double) this.yStart + (double) (this.yEnd - this.yStart) * cableOffsetValue / offsetLength;
                        double dip = offsetLength * offsetLength / 4.0D / 1000.0D;
                        return posY + (dip > 8.0D ? 8.0D / dip : 1.0D) * (cableOffsetValue - offsetLength) * cableOffsetValue / 1000.0D;
                    }
                default:
                    double intercept = len / 2.0D;
                    double yChange;
                    double yInitial;
                    double offsetValue;
                    if (value < intercept) {
                        yChange = (double) (this.yEnd - this.yStart) / 2.0D;
                        yInitial = (double) this.yStart;
                        offsetValue = value;
                    } else {
                        yChange = (double) (this.yStart - this.yEnd) / 2.0D;
                        yInitial = (double) this.yEnd;
                        offsetValue = len - value;
                    }
                    return yChange * offsetValue * offsetValue / (intercept * intercept) + yInitial;
            }
        }

        private double getVTheta() {
            double height = (double) Math.abs(this.yEnd - this.yStart);
            double len = this.length;
            return 2.0D * Math.atan2(Math.sqrt(height * height - 4.0D * this.verticalRadius * height + len * len) - len, height - 4.0D * this.verticalRadius);
        }
    }

    /**
     * Fallback when MTR's RailMath fields cannot be read (another MTR version): the centre line sampled through MTR's
     * public {@code RailMath#getPosition}, linear between samples.
     */
    public static final class Sampled extends MtrRailGeometry {
        private final double[] xs, ys, zs;
        private final double step, length;

        /** samples i = 0..n-1 at s = min(i * step, length) */
        public Sampled(double[] xs, double[] ys, double[] zs, double step, double length) {
            this.xs = xs;
            this.ys = ys;
            this.zs = zs;
            this.step = step;
            this.length = length;
        }

        @Override
        public double length() {
            return this.length;
        }

        private int segment(double s) {
            int i = (int) Math.floor(s / this.step);
            return Math.max(0, Math.min(this.xs.length - 2, i));
        }

        private double fraction(int i, double s) {
            double s0 = i * this.step;
            double s1 = Math.min(this.length, (i + 1) * this.step);
            return s1 > s0 ? Math.max(0.0D, Math.min(1.0D, (s - s0) / (s1 - s0))) : 0.0D;
        }

        @Override
        public void pointXZ(double s, double[] out) {
            double v = Math.max(0.0D, Math.min(this.length, s));
            int i = this.segment(v);
            double f = this.fraction(i, v);
            out[0] = this.xs[i] + (this.xs[i + 1] - this.xs[i]) * f;
            out[1] = this.zs[i] + (this.zs[i + 1] - this.zs[i]) * f;
        }

        @Override
        public void tangent(double s, double[] out) {
            int i = this.segment(Math.max(0.0D, Math.min(this.length, s)));
            double dx = this.xs[i + 1] - this.xs[i];
            double dz = this.zs[i + 1] - this.zs[i];
            double len = Math.sqrt(dx * dx + dz * dz);
            out[0] = len > 0.0D ? dx / len : 1.0D;
            out[1] = len > 0.0D ? dz / len : 0.0D;
        }

        @Override
        public double height(double s) {
            double v = Math.max(0.0D, Math.min(this.length, s));
            int i = this.segment(v);
            double f = this.fraction(i, v);
            return this.ys[i] + (this.ys[i + 1] - this.ys[i]) * f;
        }

        @Override
        public double nearest(double x, double z) {
            double best = Double.MAX_VALUE;
            double bestS = 0.0D;
            for (int i = 0; i < this.xs.length - 1; ++i) {
                double ax = this.xs[i], az = this.zs[i];
                double dx = this.xs[i + 1] - ax, dz = this.zs[i + 1] - az;
                double len2 = dx * dx + dz * dz;
                double f = len2 > 0.0D ? ((x - ax) * dx + (z - az) * dz) / len2 : 0.0D;
                f = Math.max(0.0D, Math.min(1.0D, f));
                double px = ax + dx * f - x, pz = az + dz * f - z;
                double d = px * px + pz * pz;
                if (d < best) {
                    best = d;
                    double s0 = i * this.step;
                    double s1 = Math.min(this.length, (i + 1) * this.step);
                    bestS = s0 + (s1 - s0) * f;
                }
            }
            return bestS;
        }
    }
}
