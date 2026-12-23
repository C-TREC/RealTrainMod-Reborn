package tw.com.c_trec.rtmr.gui.selectmodel;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;

/** Model screen: the easing curves and timed switches of the model screen's animations */
@Environment(EnvType.CLIENT)
public final class Anim {
    private Anim() {
    }

    public static double inOutCubic(double t) {
        return t < 0.5D ? 4.0D * t * t * t : 1.0D - Math.pow(-2.0D * t + 2.0D, 3.0D) / 2.0D;
    }

    public static double outQuint(double t) {
        return 1.0D - Math.pow(1.0D - t, 5.0D);
    }

    public static int lerp(int a, int b, double t) {
        return (int) Math.round(a + (b - a) * t);
    }

    /**
     * a switch whose progress runs linearly to 1 (on) or 0 (off) in {@code ms}; drawn through a symmetric curve, so a
     * switch turned back half way returns along the same path
     */
    public static final class Toggle {
        private final double ms;
        private boolean on;
        private double p;
        private long last;

        public Toggle(double ms) {
            this.ms = ms;
        }

        public void set(boolean on) {
            this.on = on;
        }

        /** at the end at once, without the slide */
        public void jump(boolean on) {
            this.on = on;
            this.p = on ? 1.0D : 0.0D;
        }

        public boolean on() {
            return this.on;
        }

        /** linear progress, moved on to now */
        public double step() {
            long now = Util.getMillis();
            double dt = this.last == 0L ? 0.0D : Math.min(100L, now - this.last);
            this.last = now;
            double target = this.on ? 1.0D : 0.0D;
            double d = dt / this.ms;
            this.p = target > this.p ? Math.min(target, this.p + d) : Math.max(target, this.p - d);
            return this.p;
        }

        public double progress() {
            return this.p;
        }

        /** in-out cubic of the progress */
        public double eased() {
            return inOutCubic(this.p);
        }

        /** nothing of it shown and not on */
        public boolean gone() {
            return !this.on && this.p <= 0.0D;
        }
    }
}
