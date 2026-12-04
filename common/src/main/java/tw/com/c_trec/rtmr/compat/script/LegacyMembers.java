package tw.com.c_trec.rtmr.compat.script;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Table of legacy (1.7.10 / 1.12.2 SRG and MCP) member names on classes that exist on 1.20.4.
 * Every accessor is a lambda / method reference so Loom remaps the real member for production; never resolve
 * members by string name here. Read by {@link LegacyMemberLinker}.
 */
public final class LegacyMembers {
    private LegacyMembers() {
    }

    /**
     * JS number -> Java int like Nashorn passes numbers to int parameters (ECMAScript ToInt32: modulo 2^32, so
     * 0xC0203040 becomes a negative ARGB int instead of saturating at Integer.MAX_VALUE)
     */
    public static int toInt32(Object o) {
        if (o instanceof Integer || o instanceof Short || o instanceof Byte) {
            return ((Number) o).intValue();
        }
        if (o instanceof Number) {
            double d = ((Number) o).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                return 0;
            }
            return (int) (long) d;
        }
        // port: other JS values (string, boolean, undefined, ...) convert as Nashorn did for an int parameter
        // (ECMAScript ToNumber, then ToInt32); a pack passing "5" crashed the render script here
        return jp.ngt.rtm.libs.nashorn.internal.runtime.JSType.toInt32(o);
    }

    /** JS value -> Java double like Nashorn converts arguments for double / float parameters (ECMAScript ToNumber) */
    public static double toNumber(Object o) {
        return o instanceof Number ? ((Number) o).doubleValue() : jp.ngt.rtm.libs.nashorn.internal.runtime.JSType.toNumber(o);
    }

    @FunctionalInterface
    public interface Invoker<T> {
        Object invoke(T self, Object[] args);
    }

    @FunctionalInterface
    public interface StaticInvoker {
        Object invoke(Object[] args);
    }

    /**
     * a static field whose value depends on the reading script (PackPersona: RTMCore.VERSION): {@code scriptGlobal} is
     * the global of the script that reads it (Nashorn Global / sai top-level scope), null when not known
     */
    @FunctionalInterface
    public interface ScriptStatic extends Supplier<Object> {
        Object get(Object scriptGlobal);

        @Override
        default Object get() {
            return this.get(null);
        }
    }

    record Field(Function<Object, Object> getter, BiConsumer<Object, Object> setter) {
    }

    record Method(Invoker<Object> invoker) {
    }

    private static final Map<Class<?>, Map<String, Field>> FIELDS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, Method>> METHODS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, Supplier<Object>>> STATIC_FIELDS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, StaticInvoker>> STATIC_METHODS = new ConcurrentHashMap<>();

    /** instance field; {@code setter} may be null for read-only */
    @SuppressWarnings("unchecked")
    public static <T> void field(Class<T> owner, Function<T, Object> getter, BiConsumer<T, Object> setter, String... names) {
        Field f = new Field((Function<Object, Object>) getter, (BiConsumer<Object, Object>) setter);
        Map<String, Field> m = FIELDS.computeIfAbsent(owner, k -> new ConcurrentHashMap<>());
        for (String n : names) m.put(n, f);
    }

    @SuppressWarnings("unchecked")
    public static <T> void method(Class<T> owner, Invoker<T> invoker, String... names) {
        Method mt = new Method((Invoker<Object>) invoker);
        Map<String, Method> m = METHODS.computeIfAbsent(owner, k -> new ConcurrentHashMap<>());
        for (String n : names) m.put(n, mt);
    }

    public static void staticField(Class<?> owner, Supplier<Object> getter, String... names) {
        Map<String, Supplier<Object>> m = STATIC_FIELDS.computeIfAbsent(owner, k -> new ConcurrentHashMap<>());
        for (String n : names) m.put(n, getter);
    }

    public static void staticMethod(Class<?> owner, StaticInvoker invoker, String... names) {
        Map<String, StaticInvoker> m = STATIC_METHODS.computeIfAbsent(owner, k -> new ConcurrentHashMap<>());
        for (String n : names) m.put(n, invoker);
    }

    static Field findField(Class<?> type, String name) {
        return findIn(FIELDS, type, name);
    }

    static Method findMethod(Class<?> type, String name) {
        return findIn(METHODS, type, name);
    }

    static Supplier<Object> findStaticField(Class<?> type, String name) {
        Map<String, Supplier<Object>> m = STATIC_FIELDS.get(type);
        return m == null ? null : m.get(name);
    }

    static StaticInvoker findStaticMethod(Class<?> type, String name) {
        Map<String, StaticInvoker> m = STATIC_METHODS.get(type);
        return m == null ? null : m.get(name);
    }

    /** legacy static members registered on exactly this class (statics are not inherited by the table) */
    static boolean hasAnyStaticFor(Class<?> type) {
        return STATIC_FIELDS.containsKey(type) || STATIC_METHODS.containsKey(type);
    }

    static boolean hasAnyFor(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            if (FIELDS.containsKey(c) || METHODS.containsKey(c)) return true;
            for (Class<?> i : c.getInterfaces()) {
                if (FIELDS.containsKey(i) || METHODS.containsKey(i)) return true;
            }
        }
        return false;
    }

    /** walks superclasses and their direct interfaces (legacy names were inherited the same way) */
    private static <V> V findIn(Map<Class<?>, Map<String, V>> table, Class<?> type, String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            Map<String, V> m = table.get(c);
            if (m != null) {
                V v = m.get(name);
                if (v != null) return v;
            }
            for (Class<?> i : c.getInterfaces()) {
                m = table.get(i);
                if (m != null) {
                    V v = m.get(name);
                    if (v != null) return v;
                }
            }
        }
        return null;
    }

    /** {@link #reflectGet} result when no legacy / Mojang-name field matches */
    public static final Object NOT_FOUND = new Object();

    /**
     * NGTUtil#getField with names from pack scripts (1.12 ReflectionHelper style: MCP / SRG names): the legacy table,
     * the SRG links (LegacySrgLinks)
     * first, then (production) the Mojang-name index. NOT_FOUND when neither knows the name.
     */
    public static Object reflectGet(Class<?> cls, Object instance, String name) {
        Field f = findField(cls, name);
        if (f == null && instance != null) f = findField(instance.getClass(), name);
        if (f != null) return f.getter().apply(instance);
        java.lang.reflect.Field srg = LegacySrgLinks.reflectField(instance != null ? instance.getClass() : cls, name);
        if (srg != null) return ReflectiveCall.get(srg, instance);
        if (MojmapIndex.isMinecraftClass(cls)) {
            java.lang.reflect.Field fl = MojmapIndex.field(cls, name);
            if (fl != null) return ReflectiveCall.get(fl, instance);
        }
        return NOT_FOUND;
    }

    /** NGTUtil#setValueToField counterpart of {@link #reflectGet}; false when no writable field matches */
    public static boolean reflectSet(Class<?> cls, Object instance, String name, Object value) {
        Field f = findField(cls, name);
        if (f == null && instance != null) f = findField(instance.getClass(), name);
        if (f != null && f.setter() != null) {
            f.setter().accept(instance, value);
            return true;
        }
        java.lang.reflect.Field srg = LegacySrgLinks.reflectField(instance != null ? instance.getClass() : cls, name);
        if (srg != null && !java.lang.reflect.Modifier.isFinal(srg.getModifiers())) {
            ReflectiveCall.set(srg, instance, value);
            return true;
        }
        if (MojmapIndex.isMinecraftClass(cls)) {
            java.lang.reflect.Field fl = MojmapIndex.field(cls, name);
            if (fl != null) {
                ReflectiveCall.set(fl, instance, value);
                return true;
            }
        }
        return false;
    }
}
