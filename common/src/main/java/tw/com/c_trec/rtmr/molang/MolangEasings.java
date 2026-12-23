package tw.com.c_trec.rtmr.molang;

/**
 * The easing curves of MolangJS (easing.js, after gre's easing gist), indexed in the order of the {@code math.ease_*}
 * functions. As in MolangJS, {@code ease_in_bounce} (index 21) is the in-out bounce.
 */
final class MolangEasings {
    private MolangEasings() {
    }

    static double ease(int index, double t) {
        return switch (index) {
            case 0 -> t * t;
            case 1 -> t * (2 - t);
            case 2 -> t < 0.5 ? 2 * t * t : -1 + (4 - 2 * t) * t;
            case 3 -> t * t * t;
            case 4 -> {
                double t1 = t - 1;
                yield t1 * t1 * t1 + 1;
            }
            case 5 -> t < 0.5 ? 4 * t * t * t : (t - 1) * (2 * t - 2) * (2 * t - 2) + 1;
            case 6 -> t * t * t * t;
            case 7 -> {
                double t1 = t - 1;
                yield 1 - t1 * t1 * t1 * t1;
            }
            case 8 -> {
                double t1 = t - 1;
                yield t < 0.5 ? 8 * t * t * t * t : 1 - 8 * t1 * t1 * t1 * t1;
            }
            case 9 -> t * t * t * t * t;
            case 10 -> {
                double t1 = t - 1;
                yield 1 + t1 * t1 * t1 * t1 * t1;
            }
            case 11 -> {
                double t1 = t - 1;
                yield t < 0.5 ? 16 * t * t * t * t * t : 1 + 16 * t1 * t1 * t1 * t1 * t1;
            }
            case 12 -> -1 * Math.cos(t * (Math.PI / 2)) + 1;
            case 13 -> Math.sin(t * (Math.PI / 2));
            case 14 -> -0.5 * (Math.cos(Math.PI * t) - 1);
            case 15 -> t == 0 ? 0 : Math.pow(2, 10 * (t - 1));
            case 16 -> t == 1 ? 1 : (-Math.pow(2, -10 * t) + 1);
            case 17 -> {
                if (t == 0 || t == 1) yield t;
                double scaled = t * 2, scaled1 = scaled - 1;
                yield scaled < 1 ? 0.5 * Math.pow(2, 10 * scaled1) : 0.5 * (-Math.pow(2, -10 * scaled1) + 2);
            }
            case 18 -> -1 * (Math.sqrt(1 - t * t) - 1);
            case 19 -> {
                double t1 = t - 1;
                yield Math.sqrt(1 - t1 * t1);
            }
            case 20 -> {
                double scaled = t * 2, scaled1 = scaled - 2;
                yield scaled < 1 ? -0.5 * (Math.sqrt(1 - scaled * scaled) - 1) : 0.5 * (Math.sqrt(1 - scaled1 * scaled1) + 1);
            }
            case 21, 23 -> inOutBounce(t);
            case 22 -> outBounce(t);
            case 24 -> inBack(t);
            case 25 -> outBack(t);
            case 26 -> inOutBack(t);
            case 27 -> inElastic(t, 0.7);
            case 28 -> outElastic(t, 0.7);
            case 29 -> inOutElastic(t, 0.65);
            default -> t;
        };
    }

    private static double outBounce(double t) {
        if (t < 1 / 2.75) {
            return 7.5625 * t * t;
        } else if (t < 2 / 2.75) {
            double t2 = t - 1.5 / 2.75;
            return 7.5625 * t2 * t2 + 0.75;
        } else if (t < 2.5 / 2.75) {
            double t2 = t - 2.25 / 2.75;
            return 7.5625 * t2 * t2 + 0.9375;
        }
        double t2 = t - 2.625 / 2.75;
        return 7.5625 * t2 * t2 + 0.984375;
    }

    private static double inBounce(double t) {
        return 1 - outBounce(1 - t);
    }

    private static double inOutBounce(double t) {
        return t < 0.5 ? inBounce(t * 2) * 0.5 : outBounce(t * 2 - 1) * 0.5 + 0.5;
    }

    private static double inBack(double t) {
        double m = 1.70158;
        return t * t * ((m + 1) * t - m);
    }

    private static double outBack(double t) {
        double m = 1.70158, s = t - 1;
        return s * s * ((m + 1) * s + m) + 1;
    }

    private static double inOutBack(double t) {
        double m = 1.70158, scaled = t * 2, scaled2 = scaled - 2, s = m * 1.525;
        if (scaled < 1) {
            return 0.5 * scaled * scaled * ((s + 1) * scaled - s);
        }
        return 0.5 * (scaled2 * scaled2 * ((s + 1) * scaled2 + s) + 2);
    }

    private static double inElastic(double t, double magnitude) {
        if (t == 0 || t == 1) return t;
        double scaled1 = t - 1, p = 1 - magnitude, s = p / (2 * Math.PI) * Math.asin(1);
        return -(Math.pow(2, 10 * scaled1) * Math.sin((scaled1 - s) * (2 * Math.PI) / p));
    }

    private static double outElastic(double t, double magnitude) {
        if (t == 0 || t == 1) return t;
        double p = 1 - magnitude, scaled = t * 2, s = p / (2 * Math.PI) * Math.asin(1);
        return Math.pow(2, -10 * scaled) * Math.sin((scaled - s) * (2 * Math.PI) / p) + 1;
    }

    private static double inOutElastic(double t, double magnitude) {
        if (t == 0 || t == 1) return t;
        double p = 1 - magnitude, scaled = t * 2, scaled1 = scaled - 1, s = p / (2 * Math.PI) * Math.asin(1);
        if (scaled < 1) {
            return -0.5 * (Math.pow(2, 10 * scaled1) * Math.sin((scaled1 - s) * (2 * Math.PI) / p));
        }
        return Math.pow(2, -10 * scaled1) * Math.sin((scaled1 - s) * (2 * Math.PI) / p) * 0.5 + 1;
    }
}
