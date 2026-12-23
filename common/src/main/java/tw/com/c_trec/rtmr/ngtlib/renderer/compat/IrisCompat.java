package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Iris shader pack support of the legacy GL layer (see PORTING.md "Iris 光影包").
 * <p>
 * With a shader pack active Iris replaces the vanilla core programs returned by the GameRenderer getters
 * ({@code rendertype_entity_*}) with its own gbuffers / shadow programs (ExtendedShader) while the level is rendered,
 * and locks colour / depth writes for every other program (MixinShaderInstance), so draws with RTM's own
 * {@code rtm:legacy_gl} program vanish. While that override is active, {@link LegacyGL#draw} draws the same vertex
 * buffers (NEW_ENTITY, the format of the entity programs) with the overridden entity program instead.
 * No compile-time dependency on Iris: the override is detected by the class of the program the getter returns.
 */
@Environment(EnvType.CLIENT)
public final class IrisCompat {
    private IrisCompat() {
    }

    /** not RTMCore's: this class is used before the mods are loaded, RTMCore must not be initialized that early */
    private static final Logger LOGGER = LoggerFactory.getLogger("RTM");

    // Iris (Fabric) or Oculus (Forge, same net.irisshaders.iris.api.v0 API). By its API class file, not the loader's mod
    // list: LegacyGL reads this while Minecraft's constructor makes the main frame buffer, before Forge has loaded the mods
    private static final boolean LOADED = IrisCompat.class.getClassLoader().getResource("net/irisshaders/iris/api/v0/IrisApi.class") != null;
    private static final MethodHandle SHADOW_PASS;
    private static final MethodHandle PACK_IN_USE;
    private static final Object API;

    static {
        MethodHandle h = null;
        MethodHandle p = null;
        Object api = null;
        if (LOADED) {
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi", false, IrisCompat.class.getClassLoader());
                api = c.getMethod("getInstance").invoke(null);
                h = MethodHandles.publicLookup().findVirtual(c, "isRenderingShadowPass", MethodType.methodType(boolean.class));
                p = MethodHandles.publicLookup().findVirtual(c, "isShaderPackInUse", MethodType.methodType(boolean.class));
            } catch (ReflectiveOperationException | LinkageError | RuntimeException t) {
                LOGGER.info("[RTM] Iris API not usable, shader pack checks are off: {}", t.toString());
                h = null;
            }
        }
        SHADOW_PASS = h;
        PACK_IN_USE = p;
        API = api;
    }

    public static boolean loaded() {
        return LOADED;
    }

    private static final Set<String> FAILED_CALLS = ConcurrentHashMap.newKeySet();

    /**
     * A call into Iris through a method handle failed. An Iris API change (LinkageError, RuntimeException) is reported
     * once per call and the caller falls back; anything else is not an integration failure and goes on.
     */
    static void callFailed(String call, Throwable t) {
        if (!(t instanceof LinkageError) && !(t instanceof RuntimeException)) {
            if (t instanceof Error e) throw e;
            throw new IllegalStateException("Iris " + call, t);
        }
        if (FAILED_CALLS.add(call)) {
            LOGGER.warn("[RTM] Iris call {} failed (reported once); RTM goes on without it", call, t);
        }
    }

    /** Iris with a shader pack enabled (can change at runtime) */
    public static boolean isShaderPackInUse() {
        if (PACK_IN_USE == null) return false;
        try {
            return (boolean) PACK_IN_USE.invoke(API);
        } catch (Throwable t) {
            callFailed("isShaderPackInUse", t);
            return false;
        }
    }

    private static final MethodHandle EXTENDED_FORMAT;
    private static final Object RENDERING_SETTINGS;

    static {
        MethodHandle e = null;
        Object settings = null;
        if (LOADED) {
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings", false, IrisCompat.class.getClassLoader());
                settings = c.getField("INSTANCE").get(null);
                e = MethodHandles.publicLookup().findVirtual(c, "shouldUseExtendedVertexFormat", MethodType.methodType(boolean.class));
            } catch (ReflectiveOperationException | LinkageError | RuntimeException t) {
                LOGGER.info("[RTM] Iris vertex format setting not readable, the extended format is assumed: {}", t.toString());
                e = null;
                settings = null;
            }
        }
        EXTENDED_FORMAT = e;
        RENDERING_SETTINGS = settings;
    }

    /**
     * Iris builds NEW_ENTITY vertices in its own extended format (IrisVertexFormats.ENTITY: tangents, mid texture
     * coordinates, entity ids) right now: a shader pack is in use and asks for the extended format (Iris'
     * MixinBufferBuilder#iris$extendFormat). Meshes RTM uploads have the format of the moment they were built.
     */
    public static boolean extendsEntityFormat() {
        if (!LOADED || !isShaderPackInUse()) return false;
        if (EXTENDED_FORMAT == null) return true;
        try {
            return (boolean) EXTENDED_FORMAT.invoke(RENDERING_SETTINGS);
        } catch (Throwable t) {
            callFailed("shouldUseExtendedVertexFormat", t);
            return true;
        }
    }

    public static boolean isShadowPass() {
        if (SHADOW_PASS == null) return false;
        try {
            return (boolean) SHADOW_PASS.invoke(API);
        } catch (Throwable t) {
            callFailed("isRenderingShadowPass", t);
            return false;
        }
    }

    private static final MethodHandle LAST_APPLIED, BIND_TEXTURE_TO_UNIT;

    static {
        MethodHandle last = null, bind = null;
        if (LOADED) {
            try {
                Class<?> ext = Class.forName("net.irisshaders.iris.pipeline.programs.ExtendedShader", false, IrisCompat.class.getClassLoader());
                java.lang.reflect.Field f = ext.getDeclaredField("lastApplied");
                f.setAccessible(true);
                last = MethodHandles.lookup().unreflectGetter(f);
                Class<?> rs = Class.forName("net.irisshaders.iris.gl.IrisRenderSystem", false, IrisCompat.class.getClassLoader());
                bind = MethodHandles.publicLookup().findStatic(rs, "bindTextureToUnit",
                        MethodType.methodType(void.class, int.class, int.class, int.class));
            } catch (ReflectiveOperationException | LinkageError | RuntimeException t) {
                LOGGER.info("[RTM] Iris program state not readable, legacy draws bind textures themselves: {}", t.toString());
                last = null;
                bind = null;
            }
        }
        LAST_APPLIED = last;
        BIND_TEXTURE_TO_UNIT = bind;
    }

    /** ExtendedShader.lastApplied (the Iris program whose state is bound; null after its clear()); null if unknown */
    static Object lastApplied() {
        if (LAST_APPLIED == null) return null;
        try {
            return LAST_APPLIED.invoke();
        } catch (Throwable t) {
            callFailed("ExtendedShader.lastApplied", t);
            return null;
        }
    }

    /** IrisRenderSystem#bindTextureToUnit(GL_TEXTURE_2D, unit, texture), as ExtendedShader#apply binds Sampler0..2 */
    static void bindTextureToUnit(int unit, int texture) {
        if (BIND_TEXTURE_TO_UNIT == null) {
            com.mojang.blaze3d.systems.RenderSystem.activeTexture(tw.com.c_trec.rtmr.render.gpu.GpuTextures.UNIT0 + unit);
            com.mojang.blaze3d.systems.RenderSystem.bindTexture(texture);
            return;
        }
        try {
            BIND_TEXTURE_TO_UNIT.invoke(GL11.GL_TEXTURE_2D, unit, texture);
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    private static java.lang.reflect.Field alphaField;
    private static boolean alphaFieldFailed;

    /**
     * Sets ExtendedShader#alphaTest (the reference of the program's alpha test, uploaded as iris_currentAlphaTest by
     * apply()) and returns the previous value; NaN = leave it. Returns NaN when the program has no such field.
     */
    static float swapAlphaTest(ShaderInstance sh, float ref) {
        if (Float.isNaN(ref) || alphaFieldFailed) return Float.NaN;
        try {
            if (alphaField == null || alphaField.getDeclaringClass() != sh.getClass()) {
                alphaField = sh.getClass().getDeclaredField("alphaTest");
                alphaField.setAccessible(true);
            }
            float prev = alphaField.getFloat(sh);
            alphaField.setFloat(sh, ref);
            return prev;
        } catch (NoSuchFieldException e) {
            return Float.NaN; // FallbackShader
        } catch (ReflectiveOperationException | RuntimeException t) {
            alphaFieldFailed = true;
            LOGGER.warn("[RTM] Iris program alpha test of {} not writable; legacy alpha tests keep Iris' value", sh.getClass().getName(), t);
            return Float.NaN;
        }
    }

    /**
     * The Iris program to draw legacy geometry with in the current state, or null when Iris does not override the
     * vanilla programs right now (no shader pack, or outside level rendering: GUI, item previews).
     */
    static ShaderInstance pick(boolean blend) {
        if (!LOADED) return null;
        ShaderInstance sh = blend ? GameRenderer.getRendertypeEntityTranslucentShader() : GameRenderer.getRendertypeEntityCutoutNoCullShader();
        if (sh == null || sh.getClass() == ShaderInstance.class) return null;
        return sh;
    }
}
