package tw.com.c_trec.rtmr.compat.script;

import jp.ngt.rtm.RTMCore;
import dev.architectury.platform.Platform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/**
 * Production only: Mojang name -> runtime name of 1.20.1 members. Fabric: intermediary class and member names
 * (rtm/mojmap-index.txt.gz); Forge 1.20.1: Mojang class names, SRG m_/f_ member names (rtm/mojmap-index-forge.txt.gz).
 * Both are generated from Loom's mappings. Lets pack scripts call members whose legacy
 * MCP name is the same as the 1.20.1 Mojang name (getFloat, getX, ...) although the runtime has other names.
 * In the development environment the runtime already uses Mojang names, so this stays empty.
 */
final class MojmapIndex {
    /** runtime class name -> named member -> runtime member names (methods) */
    private static final Map<String, Map<String, List<String>>> METHODS = new HashMap<>();
    private static final Map<String, Map<String, String>> FIELDS = new HashMap<>();
    private static final Map<Class<?>, Map<String, Method[]>> METHOD_CACHE = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Map<String, Field>> FIELD_CACHE = new ConcurrentHashMap<>();
    private static final Method[] NONE = new Method[0];
    private static boolean loaded;

    private MojmapIndex() {
    }

    static synchronized void load() {
        if (loaded) return;
        loaded = true;
        if (Platform.isDevelopmentEnvironment()) return;
        // the runtime names differ per loader: an intermediary-keyed index never matches on Forge
        String res = Platform.isForge() ? "rtm/mojmap-index-forge.txt.gz" : "rtm/mojmap-index.txt.gz";
        try (InputStream in = MojmapIndex.class.getClassLoader().getResourceAsStream(res)) {
            if (in == null) {
                RTMCore.LOGGER.warn("{} missing; scripts can only use mapped legacy names", res);
                return;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8));
            String line, cls = null;
            int n = 0;
            while ((line = r.readLine()) != null) {
                String[] p = line.split(" ");
                if (p[0].equals("c")) {
                    cls = p[1];
                } else if (p[0].equals("m")) {
                    METHODS.computeIfAbsent(cls, k -> new HashMap<>()).computeIfAbsent(p[1], k -> new ArrayList<>(1)).add(p[2]);
                    n++;
                } else if (p[0].equals("f")) {
                    FIELDS.computeIfAbsent(cls, k -> new HashMap<>()).put(p[1], p[2]);
                    n++;
                }
            }
            RTMCore.LOGGER.info("Loaded Mojang name index: {} classes, {} members", METHODS.size() + FIELDS.size(), n);
        } catch (IOException e) {
            RTMCore.LOGGER.error("Failed to load " + res, e);
        }
    }

    /** the index has entries (production); in the development environment it stays empty */
    static boolean active() {
        load();
        return !METHODS.isEmpty() || !FIELDS.isEmpty();
    }

    static boolean isMinecraftClass(Class<?> c) {
        String n = c.getName();
        return n.startsWith("net.minecraft.") || n.startsWith("com.mojang.");
    }

    /** public methods (instance or static per {@code statics}) reachable under Mojang name {@code name} */
    static Method[] methods(Class<?> type, String name, boolean statics) {
        load();
        if (METHODS.isEmpty()) return NONE;
        return METHOD_CACHE.computeIfAbsent(type, k -> new ConcurrentHashMap<>()).computeIfAbsent((statics ? "s:" : "i:") + name, k -> {
            List<String> inter = new ArrayList<>();
            collectNames(type, name, inter);
            if (inter.isEmpty()) return NONE;
            List<Method> out = new ArrayList<>();
            for (Method m : type.getMethods()) {
                if (Modifier.isStatic(m.getModifiers()) == statics && inter.contains(m.getName())) out.add(m);
            }
            return out.toArray(NONE);
        });
    }

    static Field field(Class<?> type, String name) {
        load();
        if (FIELDS.isEmpty()) return null;
        Map<String, Field> m = FIELD_CACHE.computeIfAbsent(type, k -> new ConcurrentHashMap<>());
        if (m.containsKey(name)) return m.get(name);
        Field found = null;
        for (Class<?> c = type; c != null && found == null; c = c.getSuperclass()) {
            Map<String, String> f = FIELDS.get(c.getName());
            String inter = f == null ? null : f.get(name);
            if (inter != null) {
                try {
                    Field fl = type.getField(inter);
                    if (Modifier.isPublic(fl.getModifiers())) found = fl;
                } catch (NoSuchFieldException ignored) {
                    // not public
                }
            }
        }
        if (found != null) m.put(name, found);
        return found;
    }

    private static void collectNames(Class<?> c, String name, List<String> out) {
        for (; c != null; c = c.getSuperclass()) {
            addNames(c, name, out);
            for (Class<?> i : c.getInterfaces()) collectInterface(i, name, out);
        }
    }

    private static void collectInterface(Class<?> i, String name, List<String> out) {
        addNames(i, name, out);
        for (Class<?> s : i.getInterfaces()) collectInterface(s, name, out);
    }

    private static void addNames(Class<?> c, String name, List<String> out) {
        Map<String, List<String>> m = METHODS.get(c.getName());
        if (m == null) return;
        List<String> l = m.get(name);
        if (l != null) {
            for (String s : l) if (!out.contains(s)) out.add(s);
        }
    }
}
