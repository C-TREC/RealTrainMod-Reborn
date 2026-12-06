package tw.com.c_trec.rtmr.compat.script;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Overload selection + argument conversion for members found through {@link MojmapIndex}: intermediary names give
 * every overload its own name, so Nashorn's own overload resolution can't be used. Picks the candidate whose
 * parameter count matches and whose parameter types accept the script values (exact class > assignable > numeric
 * conversion), converting JS numbers/strings like Nashorn would.
 */
final class ReflectiveCall {
    private ReflectiveCall() {
    }

    static Object invoke(Method[] candidates, Object self, Object[] args) {
        Method best = null;
        int bestScore = -1, bestLossy = Integer.MAX_VALUE;
        for (Method m : candidates) {
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length != args.length) continue;
            int score = 0, lossy = 0;
            boolean ok = true;
            for (int i = 0; i < pt.length && ok; i++) {
                int s = score(pt[i], args[i]);
                if (s < 0) ok = false;
                else score += s;
                if (truncates(pt[i], args[i])) lossy++;
            }
            // an overload that would cut the fraction off a number is taken only when every one would (as Nashorn picks
            // them): BufferBuilder#color(1, 1, 1, 0.73) is color(float...), not color(int...) with alpha 0 - SHM 05C02
            // rain drawn invisible
            if (ok && (lossy < bestLossy || (lossy == bestLossy && score > bestScore))) {
                best = m;
                bestScore = score;
                bestLossy = lossy;
            }
        }
        if (best == null) {
            throw new IllegalArgumentException("no overload of " + (candidates.length > 0 ? candidates[0].getDeclaringClass().getSimpleName() + "." : "")
                    + "<mapped method> accepts " + args.length + " argument(s)");
        }
        Class<?>[] pt = best.getParameterTypes();
        Object[] conv = new Object[args.length];
        for (int i = 0; i < args.length; i++) conv[i] = convert(args[i], pt[i]);
        try {
            return best.invoke(self, conv);
        } catch (InvocationTargetException e) {
            Throwable c = e.getCause();
            if (c instanceof RuntimeException re) throw re;
            if (c instanceof Error er) throw er;
            throw new RuntimeException(c);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    static Object get(Field f, Object self) {
        try {
            return f.get(self);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    static void set(Field f, Object self, Object value) {
        try {
            f.set(self, convert(value, f.getType()));
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    /** -1 = not applicable; higher = better */
    private static int score(Class<?> p, Object v) {
        if (v == null) return p.isPrimitive() ? -1 : 1;
        Class<?> w = wrap(p);
        if (w == v.getClass()) return 4;
        if (w.isInstance(v)) return 3;
        if (v instanceof Number && (Number.class.isAssignableFrom(w) || w == Character.class)) return 2;
        if (v instanceof Boolean && w == Boolean.class) return 2;
        if (v instanceof CharSequence && (w == String.class || w == Object.class)) return 2;
        if (w == String.class) return 0; // Nashorn would call toString
        // port: Nashorn also converts strings / booleans to number parameters (JS ToNumber), as a last resort
        if ((v instanceof CharSequence || v instanceof Boolean) && Number.class.isAssignableFrom(w)) return 0;
        return -1;
    }

    /** a number with a fraction (or not finite) passed to an integer parameter */
    private static boolean truncates(Class<?> p, Object v) {
        if (!(v instanceof Double || v instanceof Float)) return false;
        Class<?> w = wrap(p);
        if (w != Integer.class && w != Long.class && w != Short.class && w != Byte.class && w != Character.class) return false;
        double d = ((Number) v).doubleValue();
        return d != Math.rint(d) || Double.isInfinite(d);
    }

    static Object convert(Object v, Class<?> p) {
        if (v == null) return null;
        Class<?> w = wrap(p);
        if (w.isInstance(v)) return v;
        if (v instanceof Number n) {
            if (w == Integer.class) return LegacyMembers.toInt32(n);
            if (w == Long.class) return n.longValue();
            if (w == Float.class) return n.floatValue();
            if (w == Double.class) return n.doubleValue();
            if (w == Short.class) return n.shortValue();
            if (w == Byte.class) return n.byteValue();
            if (w == Character.class) return (char) n.intValue();
        }
        if (w == String.class) return v.toString();
        if ((v instanceof CharSequence || v instanceof Boolean) && Number.class.isAssignableFrom(w)) {
            if (w == Integer.class) return LegacyMembers.toInt32(v);
            return convert(LegacyMembers.toNumber(v), p); // JS ToNumber, then as a number
        }
        return v;
    }

    private static Class<?> wrap(Class<?> p) {
        if (!p.isPrimitive()) return p;
        if (p == int.class) return Integer.class;
        if (p == long.class) return Long.class;
        if (p == float.class) return Float.class;
        if (p == double.class) return Double.class;
        if (p == boolean.class) return Boolean.class;
        if (p == short.class) return Short.class;
        if (p == byte.class) return Byte.class;
        if (p == char.class) return Character.class;
        return Void.class;
    }
}
