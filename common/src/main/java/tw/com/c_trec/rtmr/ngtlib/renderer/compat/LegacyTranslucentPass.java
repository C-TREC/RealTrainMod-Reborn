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
 * Clouds: 1.12 EntityRenderer#renderWorldPass drew them right after the sky, before the terrain, while the camera was
 * below them (eye y &lt; the cloud height), and after pass 1 only from above. 1.20 always draws them after the
 * translucent terrain, so pass-1 glass (no depth writes) let clouds drawn later show through windows untinted, over the
 * car's interior. While the camera is below the clouds, the queue is therefore drawn right after the vanilla clouds
 * ({@link #afterClouds}, before rain / snow, as 1.12 drew weather after pass 1). Not with a shader pack (the pack draws
 * its own clouds / phases) or Fabulous graphics (clouds go to their own target, composited by depth), and not when no
 * clouds are drawn: those keep the AFTER_TRANSLUCENT position.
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
    /** the queue waits for the vanilla clouds ({@link #afterClouds}): the camera is below them this frame */
    private static boolean afterCloudsPending;
    /** the RenderSystem model-view matrix and fog at AFTER_TRANSLUCENT, for the queue drawn after the clouds */
    private static final Matrix4f SAVED_MODEL_VIEW = new Matrix4f();
    private static float savedFogStart, savedFogEnd;
    private static final float[] SAVED_FOG_COLOR = new float[4];
    private static com.mojang.blaze3d.shaders.FogShape savedFogShape;
    /** LegacyGL#DRAW_CALLS at the start of the level pass (LegacyGL#LAST_FRAME_DRAWS) */
    private static int frameDrawStart;

    private LegacyTranslucentPass() {
    }

    public static void init() {
        WorldRenderEvents.START.register(ctx -> {
            clear();
            frameDrawStart = LegacyGL.DRAW_CALLS;
            deferring = true;
            afterCloudsPending = false;
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx -> {
            if (cloudsBeforePass1(ctx)) {
                afterCloudsPending = true;
                SAVED_MODEL_VIEW.set(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
                savedFogStart = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
                savedFogEnd = com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
                System.arraycopy(com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor(), 0, SAVED_FOG_COLOR, 0, 4);
                savedFogShape = com.mojang.blaze3d.systems.RenderSystem.getShaderFogShape();
            } else {
                flush();
            }
        });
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

    /** LevelRenderer#renderLevel right after renderClouds: the queue that waited for the clouds */
    public static void afterClouds() {
        if (!afterCloudsPending) {
            return;
        }
        // renderLevel pushed the camera rotation onto the RenderSystem model-view stack before the clouds (popped after
        // the weather), and the cloud renderer may leave its own fog: the queue was recorded for the state at
        // AFTER_TRANSLUCENT (its entries carry the full camera pose), so it is drawn with that state and the vanilla
        // state is put back afterwards
        com.mojang.blaze3d.vertex.PoseStack mvStack = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        float fogStart = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
        float fogEnd = com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
        float[] fogColor = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor().clone();
        com.mojang.blaze3d.shaders.FogShape fogShape = com.mojang.blaze3d.systems.RenderSystem.getShaderFogShape();
        mvStack.pushPose();
        try {
            mvStack.last().pose().set(SAVED_MODEL_VIEW);
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(savedFogStart);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(savedFogEnd);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(SAVED_FOG_COLOR[0], SAVED_FOG_COLOR[1], SAVED_FOG_COLOR[2], SAVED_FOG_COLOR[3]);
            if (savedFogShape != null) com.mojang.blaze3d.systems.RenderSystem.setShaderFogShape(savedFogShape);
            flush();
        } finally {
            mvStack.popPose();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(fogStart);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(fogEnd);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogColor(fogColor[0], fogColor[1], fogColor[2], fogColor[3]);
            com.mojang.blaze3d.systems.RenderSystem.setShaderFogShape(fogShape);
        }
    }

    /** the 1.12 order puts the clouds before pass 1 this frame and 1.20 draws them into the main target after it */
    private static boolean cloudsBeforePass1(tw.com.c_trec.rtmr.platform.client.WorldRenderContext ctx) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (ctx.world() == null || ctx.camera() == null || IrisCompat.isShaderPackInUse()
                || net.minecraft.client.Minecraft.useShaderTransparency()
                || mc.options.getCloudsType() == net.minecraft.client.CloudStatus.OFF) {
            return false;
        }
        float cloudHeight = ctx.world().effects().getCloudHeight();
        return !Float.isNaN(cloudHeight) && ctx.camera().getPosition().y < (double) cloudHeight;
    }

    private static void flush() {
        afterCloudsPending = false;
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
            LegacyGL.endLightmapTexGen();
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
