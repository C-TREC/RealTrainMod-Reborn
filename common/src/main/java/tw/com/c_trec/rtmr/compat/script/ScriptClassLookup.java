package tw.com.c_trec.rtmr.compat.script;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * port (load-time optimization, same result): Nashorn's Context#findClass ends in
 * {@code Class.forName(name, true, appLoader)}. Scripts that use importPackage / JavaImporter resolve every free name
 * by trying each imported package, so most lookups are misses; for a miss the JVM calls the loader each time, and Knot
 * serializes it per class name (getClassLoadingLock) while it searches every mod jar before throwing
 * ClassNotFoundException. With the model sets constructed on all cores the threads queued on those locks (JFR: ~12 s
 * blocked per load of 4.6k model sets).
 * <p>
 * A name that a loader did not find is remembered and answered with a new ClassNotFoundException (the same exception
 * type and message: Knot uses the class name), which is the only way the lookup can end again: Fabric's class loader
 * has a fixed set of code sources, so a missing class cannot appear later. Hits are not cached (the JVM already
 * answers repeated hits from its dictionary), and every other exception passes through uncached.
 */
public final class ScriptClassLookup {
    private static final Map<ClassLoader, Set<String>> MISSING = new WeakHashMap<>();

    private ScriptClassLookup() {
    }

    /** last used loader and its set (all script contexts of RTM use the mod class loader) */
    private static volatile Object[] last = {null, null};

    @SuppressWarnings("unchecked")
    private static Set<String> missing(ClassLoader loader) {
        Object[] l = last;
        if (l[0] == loader && loader != null) {
            return (Set<String>) l[1];
        }
        Set<String> set;
        synchronized (MISSING) {
            set = MISSING.computeIfAbsent(loader, k -> ConcurrentHashMap.newKeySet());
        }
        if (loader != null) {
            last = new Object[]{loader, set};
        }
        return set;
    }

    public static Class<?> forName(String name, boolean initialize, ClassLoader loader) throws ClassNotFoundException {
        Set<String> missing = missing(loader);
        if (missing.contains(name)) {
            throw new ClassNotFoundException(name);
        }
        try {
            return Class.forName(name, initialize, loader);
        } catch (ClassNotFoundException e) {
            missing.add(name);
            throw e;
        }
    }
}
