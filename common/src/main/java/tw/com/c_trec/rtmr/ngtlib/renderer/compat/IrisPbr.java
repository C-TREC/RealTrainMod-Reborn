package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * port (fix, 2026-12-01): PBR maps (LabPBR {@code <texture>_n.png} / {@code _s.png}) of pack textures under an Iris /
 * Oculus shader pack. Iris loads the PBR maps of a bound texture through a loader registered for its exact class (vanilla
 * SimpleTexture and TextureAtlas only) and finds the texture object of a GL id through its TextureTracker, filled when
 * AbstractTexture#getId generates the id. RTM's pack textures are {@code AsyncPackTexture} (background decode, id swapped
 * in when uploaded): no loader, id never tracked, so no PBR on RTM models. This registers a loader for that class
 * (the same maps SimplePBRLoader would load for a SimpleTexture of the same location) and tracks the uploaded ids.
 * Also gives LegacyGL the pipeline's current normal / specular texture (they follow RenderSystem#setShaderTexture(0)):
 * its Iris fast path must re-apply the program when they change with the albedo texture. No compile-time dependency:
 * reflection, a dynamic proxy for Iris's loader interface; anything missing turns it off quietly.
 */
@Environment(EnvType.CLIENT)
public final class IrisPbr {
    private IrisPbr() {
    }

    /** dev / comparison: -Drtm.iris.nopbr=true leaves all of this off (the state before the fix) */
    private static final boolean OFF = Boolean.getBoolean("rtm.iris.nopbr");
    /** dev: log every PBR lookup (-Drtm.iris.pbrlog=true) */
    private static final boolean LOG = Boolean.getBoolean("rtm.iris.pbrlog");
    private static boolean tried;
    private static Object tracker;
    private static Method trackTexture;
    private static Object pipelineManager;
    private static Method getPipeline;
    private static Class<?> pipelineClass;
    private static Method curNormal, curSpecular;

    /** once, when Iris is there: the loader for {@code textureClass} (location given by {@code location}) */
    public static synchronized void register(Class<? extends AbstractTexture> textureClass, java.util.function.Function<AbstractTexture, ResourceLocation> location) {
        if (OFF) return;
        if (!IrisCompat.loaded()) return;
        try {
            ClassLoader cl = IrisPbr.class.getClassLoader();
            Class<?> reg = Class.forName("net.irisshaders.iris.texture.pbr.loader.PBRTextureLoaderRegistry", true, cl);
            Object registry = reg.getField("INSTANCE").get(null);
            Class<?> loaderI = Class.forName("net.irisshaders.iris.texture.pbr.loader.PBRTextureLoader", true, cl);
            Class<?> consumerI = Class.forName("net.irisshaders.iris.texture.pbr.loader.PBRTextureLoader$PBRTextureConsumer", true, cl);
            Method acceptNormal = consumerI.getMethod("acceptNormalTexture", AbstractTexture.class);
            Method acceptSpecular = consumerI.getMethod("acceptSpecularTexture", AbstractTexture.class);
            Object loader = Proxy.newProxyInstance(cl, new Class<?>[]{loaderI}, (proxy, m, args) -> {
                switch (m.getName()) {
                    case "load" -> {
                        ResourceLocation loc = location.apply((AbstractTexture) args[0]);
                        if (loc != null) {
                            AbstractTexture n = load(loc, "_n", (ResourceManager) args[1]);
                            if (n != null) acceptNormal.invoke(args[2], n);
                            AbstractTexture s = load(loc, "_s", (ResourceManager) args[1]);
                            if (s != null) acceptSpecular.invoke(args[2], s);
                            if (LOG) jp.ngt.ngtlib.io.NGTLog.debug("[IrisPbr] " + loc + ": normal " + (n != null) + ", specular " + (s != null));
                        }
                        return null;
                    }
                    case "hashCode" -> {
                        return System.identityHashCode(proxy);
                    }
                    case "equals" -> {
                        return proxy == args[0];
                    }
                    case "toString" -> {
                        return "RTM pack texture PBR loader";
                    }
                    default -> {
                        return null;
                    }
                }
            });
            reg.getMethod("register", Class.class, loaderI).invoke(registry, textureClass, loader);
            jp.ngt.ngtlib.io.NGTLog.debug("[IrisPbr] PBR loader registered for " + textureClass.getSimpleName());
        } catch (Throwable t) {
            jp.ngt.ngtlib.io.NGTLog.debug("[IrisPbr] no PBR loader (" + t + ")");
        }
    }

    /** {@code <path>.png} -> {@code <path><suffix>.png} as a SimpleTexture, null when there is none (as SimplePBRLoader) */
    private static AbstractTexture load(ResourceLocation base, String suffix, ResourceManager rm) {
        String p = base.getPath();
        int dot = p.lastIndexOf('.');
        ResourceLocation loc = new ResourceLocation(base.getNamespace(), dot < 0 ? p + suffix : p.substring(0, dot) + suffix + p.substring(dot));
        if (rm.getResource(loc).isEmpty()) return null;
        SimpleTexture t = new SimpleTexture(loc);
        try {
            t.load(rm);
            return t;
        } catch (Exception e) {
            t.close();
            return null;
        }
    }

    /** the GL id {@code id} is now the image of {@code texture} (Iris's TextureTracker; AbstractTexture#getId would) */
    public static void track(int id, AbstractTexture texture) {
        if (OFF || !IrisCompat.loaded() || id < 0) return;
        try {
            if (!tried) init();
            if (trackTexture != null) trackTexture.invoke(tracker, id, texture);
        } catch (Throwable t) {
            trackTexture = null;
        }
    }

    private static void init() {
        tried = true;
        try {
            ClassLoader cl = IrisPbr.class.getClassLoader();
            Class<?> tt = Class.forName("net.irisshaders.iris.texture.TextureTracker", true, cl);
            tracker = tt.getField("INSTANCE").get(null);
            trackTexture = tt.getMethod("trackTexture", int.class, AbstractTexture.class);
        } catch (Throwable t) {
            trackTexture = null;
        }
        try {
            ClassLoader cl = IrisPbr.class.getClassLoader();
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris", true, cl);
            pipelineManager = iris.getMethod("getPipelineManager").invoke(null);
            getPipeline = pipelineManager.getClass().getMethod("getPipelineNullable");
        } catch (Throwable t) {
            getPipeline = null;
        }
    }

    /**
     * the pipeline's current normal and specular texture ids packed as one long (they follow the albedo texture set with
     * RenderSystem#setShaderTexture(0)); 0 when unknown / no pipeline (then they cannot change)
     */
    static long currentPbr() {
        if (OFF) return 0L;
        try {
            if (!tried) init();
            if (getPipeline == null) return 0L;
            Object p = getPipeline.invoke(pipelineManager);
            if (p == null) return 0L;
            if (p.getClass() != pipelineClass) {
                pipelineClass = p.getClass();
                try {
                    curNormal = pipelineClass.getMethod("getCurrentNormalTexture");
                    curSpecular = pipelineClass.getMethod("getCurrentSpecularTexture");
                } catch (NoSuchMethodException e) {
                    curNormal = curSpecular = null;
                }
            }
            if (curNormal == null) return 0L;
            return ((long) (int) curNormal.invoke(p) << 32) | ((int) curSpecular.invoke(p) & 0xFFFFFFFFL);
        } catch (Throwable t) {
            return 0L;
        }
    }
}
