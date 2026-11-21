package tw.com.c_trec.rtmr.compat.gui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import jp.ngt.ngtlib.util.NGTUtilClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Shared machinery of the 1.12 GUI compat layer.
 * <p>
 * A "legacy section" wraps every call into 1.12-style GUI code ({@code drawScreen}, background / foreground layers):
 * the legacy GL layer gets the GUI pose of the current {@link GuiGraphics} as its modelview base, and the GUI's own
 * fixed-function state (kept across frames like the GL state of 1.12 GUIs, separate from the world-render state).
 * Every frame starts like 1.12 after {@code GuiIngameForge#renderGameOverlay}: colour white, lighting off,
 * alpha test GL_GREATER 0.1; the lightmap texture unit is off in GUIs.
 */
@Environment(EnvType.CLIENT)
public final class LegacyGui {
    private static final Object GUI_STATE = LegacyGL.newState();
    private static final Deque<GuiGraphics> GRAPHICS = new ArrayDeque<>();
    private static GuiGraphics graphics;
    private static Object outerState;
    private static int depth;

    private LegacyGui() {
    }

    /** the GuiGraphics of the GUI being rendered (vanilla helpers: items, entities, tooltips), null outside GUIs */
    public static GuiGraphics graphics() {
        return graphics;
    }

    public static boolean inSection() {
        return depth > 0;
    }

    public static void begin(GuiGraphics g) {
        if (depth++ == 0) {
            outerState = LegacyGL.swapState(GUI_STATE);
            // 1.12 turned the lightmap unit off after the world pass every frame (EntityRenderer#disableLightmap), so
            // GUIs never kept it. Here the GUI state lives across frames: a lightmap left on by an item renderer, with
            // a model preview's brightness 0 (scripts' setBrightness(entity ? ... : 0) with no entity), darkened every
            // GUI for the rest of the session
            LegacyGL.setLightmapEnabled(false);
            LegacyGL.lightmap(240.0F, 240.0F);
            LegacyGL.color(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        }
        GRAPHICS.push(g);
        graphics = g;
        LegacyGL.begin(g.pose().last().pose());
    }

    public static void end() {
        LegacyGL.end();
        GRAPHICS.pop();
        graphics = GRAPHICS.peek();
        if (--depth == 0) {
            LegacyGL.swapState(outerState);
            outerState = null;
            LegacyGL.restoreVanillaState();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            // the GUI default of 1.20.4 (GameRenderer#render before Gui / Screen rendering)
            Lighting.setupFor3DItems();
        }
    }

    /**
     * Runs vanilla GuiGraphics drawing at the current legacy modelview (glTranslate / glScale of the 1.12 code
     * applied), e.g. item and entity rendering.
     */
    public static void withLegacyPose(Runnable r) {
        GuiGraphics g = graphics;
        if (g == null) return;
        g.pose().pushPose();
        g.pose().last().pose().set(LegacyGL.modelView());
        LegacyGL.modelView().normal(g.pose().last().normal());
        try {
            r.run();
        } finally {
            g.flush();
            g.pose().popPose();
        }
    }

    /** 1.12 {@code mc.getTextureManager().bindTexture(rl)} */
    public static void bindTexture(ResourceLocation rl) {
        NGTUtilClient.bindTexture(rl);
    }

    /** 1.12 {@code mc.displayWidth} (framebuffer pixels) */
    public static int displayWidth() {
        return Minecraft.getInstance().getWindow().getWidth();
    }

    /** 1.12 {@code mc.displayHeight} (framebuffer pixels) */
    public static int displayHeight() {
        return Minecraft.getInstance().getWindow().getHeight();
    }

    /** 1.12 {@code Minecraft.getSystemTime()} */
    public static long systemTime() {
        return net.minecraft.Util.getMillis();
    }

    /** 1.12 {@code mc.setIngameFocus()} */
    public static void setIngameFocus() {
        Minecraft.getInstance().mouseHandler.grabMouse();
    }
}
