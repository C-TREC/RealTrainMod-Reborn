package tw.com.c_trec.rtmr.compat.script;

import dev.architectury.platform.Platform;
import jp.ngt.rtm.RTMCore;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Every SRG member name of 1.7.10 / 1.12.2 ({@code func_xxx} / {@code field_xxx}) for pack scripts, from the table
 * tools/GenLegacyLinks.java generates (rtm/legacy-srg-links.tsv), and the 1.12.2 class names of
 * rtm/legacy-class-links.tsv. Consulted after the hand-written adapters ({@link LegacyMembers},
 * {@link LegacyClassAliases}), which win for every name they have.
 * <p>
 * A name is resolved on the object it is used on:
 * <ol>
 *   <li>Minecraft classes (and RTM classes extending them): the 1.20.1 Mojang name of the member, through
 *       {@link MojmapIndex} in production;</li>
 *   <li>other classes (RTMR's legacy shims such as the compat Tessellator, written with the 1.12 MCP names): the
 *       legacy MCP name;</li>
 *   <li>nothing found (the member is gone in 1.20.1, or the script passes arguments no 1.20.1 overload takes): the
 *       call returns the default value of the legacy type (null / 0 / false), a field write is ignored, and the log
 *       names the member once, so the rest of the script still runs.</li>
 * </ol>
 */
public final class LegacySrgLinks {
    private static final Pattern SRG = Pattern.compile("(?:func|field)_\\d+_[A-Za-z]+_?");

    /** kind: 'm' method, 'f' field, 'g' legacy field read through a 1.20.1 getter method */
    record Link(char kind, String target, String legacyOwner, String mcp, char ret) {
        String describe() {
            return this.legacyOwner.isEmpty() ? "?" : this.legacyOwner.substring(this.legacyOwner.lastIndexOf('.') + 1) + "." + this.mcp;
        }
    }

    private static volatile Map<String, Link> links;
    private static volatile Map<String, String> classes;
    private static final Map<String, Optional<Class<?>>> CLASS_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, Object>> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();
    private static final Object NONE = new Object();

    private LegacySrgLinks() {
    }

    public static boolean isSrgName(String name) {
        return name.length() > 7 && (name.startsWith("func_") || name.startsWith("field_")) && SRG.matcher(name).matches();
    }

    // ---------------------------------------------------------------- members

    /** instance field of an SRG name (resolved or the default-value stand-in); null for method names and other names */
    static LegacyMembers.Field field(Class<?> cls, String name) {
        return (LegacyMembers.Field) cached(cls, "f:" + name, () -> {
            Link l = link(name);
            if (l.kind == 'm') return null;
            if (l.kind == 'g') {
                Method[] ms = methods(cls, l, false);
                if (ms.length > 0) return new LegacyMembers.Field(o -> ReflectiveCall.invoke(ms, o, new Object[0]), (o, v) -> unsupported(name, l));
            } else {
                java.lang.reflect.Field f = field(cls, l, false);
                if (f != null) {
                    boolean ro = Modifier.isFinal(f.getModifiers());
                    return new LegacyMembers.Field(o -> ReflectiveCall.get(f, o), ro ? (o, v) -> unsupported(name, l) : (o, v) -> ReflectiveCall.set(f, o, v));
                }
            }
            return new LegacyMembers.Field(o -> missing(name, l), (o, v) -> unsupported(name, l));
        });
    }

    /** instance method of an SRG name (resolved or the default-value stand-in); null for field names and other names */
    static LegacyMembers.Method method(Class<?> cls, String name) {
        return (LegacyMembers.Method) cached(cls, "m:" + name, () -> {
            Link l = link(name);
            if (l.kind != 'm') return null;
            Method[] ms = methods(cls, l, false);
            return new LegacyMembers.Method((o, a) -> call(ms, o, a, name, l));
        });
    }

    static Supplier<Object> staticField(Class<?> cls, String name) {
        @SuppressWarnings("unchecked")
        Supplier<Object> s = (Supplier<Object>) cached(cls, "sf:" + name, () -> {
            Link l = link(name);
            if (l.kind == 'm') return null;
            if (l.kind == 'g') {
                Method[] ms = methods(cls, l, true);
                if (ms.length > 0) return (Supplier<Object>) () -> ReflectiveCall.invoke(ms, null, new Object[0]);
            } else {
                java.lang.reflect.Field f = field(cls, l, true);
                if (f != null) return (Supplier<Object>) () -> ReflectiveCall.get(f, null);
            }
            return (Supplier<Object>) () -> missing(name, l);
        });
        return s;
    }

    static LegacyMembers.StaticInvoker staticMethod(Class<?> cls, String name) {
        return (LegacyMembers.StaticInvoker) cached(cls, "sm:" + name, () -> {
            Link l = link(name);
            if (l.kind != 'm') return null;
            Method[] ms = methods(cls, l, true);
            return (LegacyMembers.StaticInvoker) a -> call(ms, null, a, name, l);
        });
    }

    /**
     * NGTUtil#getField / ReflectionHelper style access with an SRG field name: the resolved field only (null when the
     * name is not a resolvable SRG field), so the callers keep their own not-found handling
     */
    static java.lang.reflect.Field reflectField(Class<?> cls, String name) {
        if (!isSrgName(name)) return null;
        Link l = link(name);
        if (l.kind != 'f') return null;
        java.lang.reflect.Field f = field(cls, l, false);
        return f != null ? f : field(cls, l, true);
    }

    private static Object cached(Class<?> cls, String key, Supplier<Object> make) {
        Map<String, Object> m = CACHE.computeIfAbsent(cls, k -> new ConcurrentHashMap<>());
        Object v = m.get(key);
        if (v == null) {
            v = make.get();
            m.put(key, v == null ? NONE : v);
        }
        return v == NONE ? null : v;
    }

    private static Object call(Method[] ms, Object self, Object[] args, String name, Link l) {
        for (Method m : ms) {
            if (m.getParameterCount() == args.length) return ReflectiveCall.invoke(ms, self, args);
        }
        return missing(name, l);
    }

    private static boolean minecraft(Class<?> c) {
        return MojmapIndex.isMinecraftClass(c) || LegacyMemberLinker.isMinecraftSubclass(c);
    }

    /** public methods of the 1.20.1 member (Minecraft classes) or of the legacy MCP name (RTMR's shims) */
    private static Method[] methods(Class<?> cls, Link l, boolean statics) {
        if (minecraft(cls)) {
            if (l.target.equals("-")) return new Method[0];
            Method[] ms = MojmapIndex.methods(cls, l.target, statics);
            // development runtime (Mojang names), or a member whose name is not obfuscated
            return ms.length > 0 ? ms : named(cls, l.target, statics);
        }
        return named(cls, l.mcp, statics);
    }

    private static Method[] named(Class<?> cls, String name, boolean statics) {
        List<Method> out = new ArrayList<>();
        for (Method m : cls.getMethods()) {
            if (m.getName().equals(name) && Modifier.isStatic(m.getModifiers()) == statics) out.add(m);
        }
        return out.toArray(new Method[0]);
    }

    private static java.lang.reflect.Field field(Class<?> cls, Link l, boolean statics) {
        java.lang.reflect.Field f = null;
        if (minecraft(cls)) {
            if (!l.target.equals("-")) {
                f = MojmapIndex.field(cls, l.target);
                if (f == null) f = publicField(cls, l.target);
            }
        } else {
            f = publicField(cls, l.mcp);
        }
        return f != null && Modifier.isStatic(f.getModifiers()) == statics ? f : null;
    }

    private static java.lang.reflect.Field publicField(Class<?> cls, String name) {
        try {
            return cls.getField(name);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static Object missing(String name, Link l) {
        Object v = defaultValue(l.ret);
        if (LOGGED.add(name)) {
            RTMCore.LOGGER.warn("Pack script uses {} ({}), which RTMR does not support yet; it reads as {}", name, l.describe(), v);
        }
        return v;
    }

    private static void unsupported(String name, Link l) {
        if (LOGGED.add("set " + name)) {
            RTMCore.LOGGER.warn("Pack script writes {} ({}), which RTMR does not support yet; the value is ignored", name, l.describe());
        }
    }

    private static Object defaultValue(char ret) {
        return switch (ret) {
            case 'Z' -> Boolean.FALSE;
            case 'B', 'S', 'I', 'C', 'J' -> 0;
            case 'F', 'D' -> 0.0D;
            default -> null;
        };
    }

    private static Link link(String name) {
        Map<String, Link> m = links;
        if (m == null) m = load();
        Link l = m.get(name);
        if (l != null) return l;
        // an id that is in neither MCP release (a typo, another version): the prefix tells the kind
        return new Link(name.startsWith("func_") ? 'm' : 'f', "-", "", name, '?');
    }

    private static synchronized Map<String, Link> load() {
        if (links != null) return links;
        Map<String, Link> m = new HashMap<>(32768);
        for (String[] p : read("rtm/legacy-srg-links.tsv")) {
            // srg, kind, status, target owner, target name, legacy owner, mcp name, legacy return
            m.put(p[0], new Link(p[1].charAt(0), p[4], p[5], p[6], p[7].charAt(0)));
        }
        RTMCore.LOGGER.info("Loaded {} legacy SRG member links", m.size());
        links = m;
        return m;
    }

    // ---------------------------------------------------------------- classes

    /** the 1.20.1 class of a 1.12.2 class name, null when the table does not link it (or it is client-only on a server) */
    static Class<?> legacyClass(String legacyName) {
        if (!legacyName.startsWith("net.minecraft.")) return null;
        Map<String, String> m = classes;
        if (m == null) m = loadClasses();
        String runtime = m.get(legacyName);
        if (runtime == null) return null;
        return CLASS_CACHE.computeIfAbsent(legacyName, k -> {
            try {
                return Optional.of(Class.forName(runtime, false, LegacySrgLinks.class.getClassLoader()));
            } catch (ClassNotFoundException | LinkageError e) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    private static synchronized Map<String, String> loadClasses() {
        if (classes != null) return classes;
        // Fabric production runs with intermediary class names; Forge and every development runtime with Mojang names
        boolean intermediary = Platform.isFabric() && !Platform.isDevelopmentEnvironment();
        Map<String, String> m = new HashMap<>(2048);
        for (String[] p : read("rtm/legacy-class-links.tsv")) m.put(p[0], intermediary ? p[2] : p[1]);
        classes = m;
        return m;
    }

    private static List<String[]> read(String res) {
        List<String[]> out = new ArrayList<>();
        try (InputStream in = LegacySrgLinks.class.getClassLoader().getResourceAsStream(res)) {
            if (in == null) {
                RTMCore.LOGGER.warn("{} missing; pack scripts can only use the hand-mapped legacy names", res);
                return out;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = r.readLine()) != null; ) {
                if (!line.isEmpty() && line.charAt(0) != '#') out.add(line.split("\t"));
            }
        } catch (IOException e) {
            RTMCore.LOGGER.error("Failed to load " + res, e);
        }
        return out;
    }
}
