package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import jp.ngt.ngtlib.renderer.GLHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Forge 1.12 render pass 1 (translucent entity / tile entity pass) in its 1.12 place in the frame.
 * <p>
 * 1.12 EntityRenderer#renderWorldPass drew: solid / cutout terrain, {@code renderEntities} pass 0 (weather effects =
 * RTM vehicles, entities, then TESRs), particles, translucent terrain, then {@code renderEntities} pass 1 in the same
 * order (weather effects, entities, TESRs) with blend on (SRC_ALPHA, ONE_MINUS_SRC_ALPHA), alpha test GREATER 0.1, cull
 * on and <b>no depth writes</b>. So AlphaBlend model parts (pass 1) were drawn after every opaque entity / block
 * entity (rails, signals, platform doors, ...) and after water / stained glass, and never hid anything behind them.
 * <p>
 * 1.20.4 draws entities before block entities and each legacy renderer used to run pass 1 right after its pass 0 inside
 * its own render call, so pass-1 geometry hid the block entities and translucent terrain drawn later in the frame (e.g.
 * the rails under a train's fake shadow plane). Renderers now run pass 0 in their render call and hand pass 1 to
 * {@link #renderOrDefer}: while the level is being rendered it is queued and drawn at
 * {@link WorldRenderEvents#AFTER_TRANSLUCENT} (after block entities, translucent terrain and particles, before clouds
 * and weather = the 1.12 position), in the 1.12 group order {@link Group#GLOBAL}, {@link Group#ENTITY},
 * {@link Group#BLOCK_ENTITY}; outside level rendering (GUI / item previews) it runs immediately.
 * <p>
 * Each queued call starts from the 1.12 pass-1 state with its own camera pose, lightmap coordinates and white colour
 * (port: 1.12 only reset the lightmap / colour (and the TESR item lighting) between pass-1 calls, so state left behind
 * by one renderer, e.g. depth writes switched back on by a light effect, leaked into the following ones; every call
 * here starts clean, as the port's pass-0 adapters do).
 */
@Environment(EnvType.CLIENT)
public final class LegacyTranslucentPass {
    /** 1.12 pass-1 drawing order inside RenderGlobal#renderEntities */
    public enum Group {
        /** world.weatherEffects (RTM vehicles: WeatherEffectDummy) */
        GLOBAL,
        /** loaded entities */
        ENTITY,
        /** TESRs */
        BLOCK_ENTITY
    }

    private record Entry(Matrix4f base, int packedLight, Runnable render) {
    }

    @SuppressWarnings("unchecked")
    private static final List<Entry>[] QUEUES = new List[]{new ArrayList<>(), new ArrayList<>(), new ArrayList<>()};
    /** true between the start of level rendering and the pass-1 flush: pass-1 work is queued */
    private static boolean deferring;
    /** LegacyGL#DRAW_CALLS at the start of the level pass (LegacyGL#LAST_FRAME_DRAWS) */
    private static int frameDrawStart;

    private LegacyTranslucentPass() {
    }

    public static void init() {
        WorldRenderEvents.START.register(ctx -> {
            clear();
            frameDrawStart = LegacyGL.DRAW_CALLS;
            deferring = true;
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx -> flush());
        // safety net: a frame that did not reach AFTER_TRANSLUCENT still draws its pass 1 (end of the level pass)
        WorldRenderEvents.END.register(ctx -> {
            flush();
            LegacyGL.LAST_FRAME_DRAWS = LegacyGL.DRAW_CALLS - frameDrawStart;
        });
    }

    /**
     * Pass 1 of one 1.12 render call. {@code pose} is the camera pose the call's pass 0 started from (copied),
     * {@code packedLight} its lightmap coordinates; {@code render} the 1.12 render call (pass 1 is set while it runs).
     */
    public static void renderOrDefer(Group group, Matrix4f pose, int packedLight, Runnable render) {
        if (IrisCompat.isShadowPass()) {
            // Iris shadow pass (inside the level pass, before AFTER_TRANSLUCENT): translucent parts cast no shadow
            return;
        }
        if (deferring) {
            QUEUES[group.ordinal()].add(new Entry(new Matrix4f(pose), packedLight, render));
        } else {
            draw(new Entry(pose, packedLight, render));
            LegacyGL.restoreVanillaState();
        }
    }

    /**
     * Mirror views (tw.com.c_trec.rtmr.block.tileentity.MirrorWorldRenderer, drawn at the start of a client tick, outside level
     * rendering): pass 1 of the mirror's entities / block entities is queued like in the level pass and drawn by
     * {@link #endNested} after the mirror's translucent terrain.
     */
    public static void beginNested() {
        clear();
        deferring = true;
    }

    public static void endNested() {
        flush();
    }

    private static void flush() {
        if (!deferring) {
            return;
        }
        deferring = false;
        RenderProfiler.sectionBegin();
        try {
            for (List<Entry> queue : QUEUES) {
                for (Entry e : queue) {
                    draw(e);
                }
            }
        } finally {
            clear();
            LegacyGL.restoreVanillaState();
            RenderProfiler.sectionEnd();
        }
    }

    private static void draw(Entry e) {
        LegacyGL.begin(e.base);
        try {
            MinecraftForgeClient.setRenderPass(1);
            beginState(e.packedLight);
            e.render.run();
        } finally {
            MinecraftForgeClient.setRenderPass(-1);
            GL11.glDepthMask(true);
            // a light gradient left on by a pass-1 script must not reach the next entry
            jp.ngt.ngtlib.renderer.GLHelper.endLightGradientState();
            LegacyGL.lightmapTexGen(false);
            LegacyGL.end();
        }
    }

    /**
     * 1.12 GL state of renderEntities pass 1 (EntityRenderer#renderWorldPass after the translucent terrain, then
     * enableStandardItemLighting / enableLightmap; per call the lightmap coordinates and a white colour)
     */
    private static void beginState(int packedLight) {
        LegacyGL.setLightmapEnabled(true);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);
        GLHelper.enableLighting();
        GLHelper.setBrightness(packedLight);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void clear() {
        for (List<Entry> queue : QUEUES) {
            queue.clear();
        }
    }
}
