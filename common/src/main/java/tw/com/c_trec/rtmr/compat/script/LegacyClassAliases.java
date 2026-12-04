package tw.com.c_trec.rtmr.compat.script;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Maps class names used by 1.7.10 / 1.12.2 pack scripts (MCP names, LWJGL2) to classes that exist on 1.20.4.
 * Targets are given as class literals so Loom remaps them for the intermediary-named production runtime;
 * never register a target by string.
 * Consulted by the Nashorn {@code Context#findClass} mixin, so it covers Java.type, Packages.* and importPackage.
 */
public final class LegacyClassAliases {
    private static final Map<String, Supplier<Class<?>>> ALIASES = new ConcurrentHashMap<>();

    private LegacyClassAliases() {
    }

    /** {@code target} is a supplier so client-only classes are not loaded on a dedicated server */
    public static void register(String legacyName, Supplier<Class<?>> target) {
        ALIASES.put(legacyName, target);
    }

    /** a registered alias, else the generated 1.12.2 class name table ({@link LegacySrgLinks#legacyClass}) */
    public static Class<?> resolve(String legacyName) {
        Supplier<Class<?>> s = ALIASES.get(legacyName);
        return s != null ? s.get() : LegacySrgLinks.legacyClass(legacyName);
    }
}
