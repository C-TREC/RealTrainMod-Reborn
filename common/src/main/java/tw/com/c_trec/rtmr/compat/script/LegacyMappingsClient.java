package tw.com.c_trec.rtmr.compat.script;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.field;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.method;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticMethod;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GlStateManager;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.Gui;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiContainer;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;

/**
 * Client-only legacy members (classes that do not exist on a dedicated server), see {@link LegacyMappings}.
 */
@Environment(EnvType.CLIENT)
public final class LegacyMappingsClient {
    private static boolean done;

    private LegacyMappingsClient() {
    }

    public static synchronized void init() {
        if (done) return;
        done = true;
        // Minecraft.entityRenderer (1.7.10 / 1.12.2) = 1.20 gameRenderer
        field(Minecraft.class, mc -> mc.gameRenderer, null, "field_71460_t", "entityRenderer");
        field(Minecraft.class, mc -> mc.screen, null, "field_71462_r", "currentScreen");
        LegacyMappingsClientExtra.register();
        tw.com.c_trec.rtmr.compat.script.LegacyMappingsRebornClient.register();
        // EntityRenderer#disableLightmap / enableLightmap (1.7.10 with a double argument, 1.12.2 without)
        method(GameRenderer.class, (g, a) -> {
            LegacyGL.setLightmapEnabled(false);
            return null;
        }, "func_78483_a", "func_175072_h", "disableLightmap");
        method(GameRenderer.class, (g, a) -> {
            LegacyGL.setLightmapEnabled(true);
            return null;
        }, "func_78463_b", "func_180436_i", "enableLightmap");
        gui();
    }

    /** SRG names of the 1.12 OpenGlHelper members pack scripts use (MCP names resolve on the compat class itself) */
    private static void openGlHelperSrg() {
        Class<?> h = tw.com.c_trec.rtmr.ngtlib.renderer.compat.OpenGlHelper.class;
        LegacyMembers.staticField(h, () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.OpenGlHelper.lightmapTexUnit, "field_77476_b");
        staticMethod(h, a -> {
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.OpenGlHelper.setLightmapTextureCoords(i(a[0]), f(a[1]), f(a[2]));
            return null;
        }, "func_77475_a");
        staticMethod(h, a -> {
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.OpenGlHelper.glBlendFunc(i(a[0]), i(a[1]), i(a[2]), i(a[3]));
            return null;
        }, "func_148821_a");
        staticMethod(h, a -> {
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.OpenGlHelper.setActiveTexture(i(a[0]));
            return null;
        }, "func_77473_a");
        staticMethod(h, a -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.OpenGlHelper.isFramebufferEnabled(), "func_148822_b");
    }

    private static int i(Object o) {
        return LegacyMembers.toInt32(o);
    }

    private static float f(Object o) {
        return (float) LegacyMembers.toNumber(o);
    }

    private static boolean b(Object o) {
        return (Boolean) o;
    }

    /**
     * 1.12 GUI API for pack scripts (SuperRailBuilderX: Java.extend(GuiScreen), Gui#drawTexturedModalRect,
     * fontRenderer drawing, displayGuiScreen; render scripts: currentScreen). Classes resolve to
     * jp.ngt.rtm.compat.gui, whose MCP-named members work directly; SRG names and members inherited from 1.20 classes
     * are mapped here.
     */
    private static void gui() {
        LegacyClassAliases.register("net.minecraft.client.gui.GuiScreen", () -> tw.com.c_trec.rtmr.compat.gui.GuiScreen.class);
        LegacyClassAliases.register("net.minecraft.client.gui.Gui", () -> tw.com.c_trec.rtmr.compat.gui.Gui.class);
        LegacyClassAliases.register("net.minecraft.client.gui.GuiButton", () -> tw.com.c_trec.rtmr.compat.gui.GuiButton.class);
        LegacyClassAliases.register("net.minecraft.client.gui.GuiTextField", () -> tw.com.c_trec.rtmr.compat.gui.GuiTextField.class);
        LegacyClassAliases.register("net.minecraft.client.gui.FontRenderer", () -> tw.com.c_trec.rtmr.compat.gui.FontRenderer.class);
        LegacyClassAliases.register("net.minecraft.client.gui.ScaledResolution", () -> tw.com.c_trec.rtmr.compat.gui.ScaledResolution.class);
        LegacyClassAliases.register("net.minecraft.client.gui.inventory.GuiContainer", () -> tw.com.c_trec.rtmr.compat.gui.GuiContainer.class);
        LegacyClassAliases.register("net.minecraft.client.renderer.GlStateManager", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.GlStateManager.class);
        LegacyClassAliases.register("net.minecraft.client.renderer.RenderHelper", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper.class);
        LegacyClassAliases.register("net.minecraft.client.renderer.OpenGlHelper", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.OpenGlHelper.class);
        // the 1.12 tesselator on the legacy GL layer (its SRG names resolve to the MCP names of the shims)
        LegacyClassAliases.register("net.minecraft.client.renderer.Tessellator", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.Tessellator.class);
        LegacyClassAliases.register("net.minecraft.client.renderer.BufferBuilder", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.BufferBuilder.class);
        LegacyClassAliases.register("net.minecraft.client.renderer.vertex.DefaultVertexFormats", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.DefaultVertexFormats.class);
        openGlHelperSrg();
        LegacyClassAliases.register("org.lwjgl.util.glu.Project", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.Project.class);
        LegacyClassAliases.register("org.lwjgl.util.glu.GLU", () -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.Project.class);
        // Forge's weather renderer (SHM 05C02 rain shield: its own rain, stopped at the car roofs)
        LegacyClassAliases.register("net.minecraftforge.client.IRenderHandler", () -> tw.com.c_trec.rtmr.compat.script.shim.LegacyRenderHandler.class);

        // Minecraft
        field(Minecraft.class, mc -> FontRenderer.get(), null, "field_71466_p", "fontRenderer", "fontRendererObj");
        field(Minecraft.class, mc -> mc.getWindow().getWidth(), null, "field_71443_c", "displayWidth");
        field(Minecraft.class, mc -> mc.getWindow().getHeight(), null, "field_71440_d", "displayHeight");
        field(Minecraft.class, mc -> mc.options, null, "field_71474_y", "gameSettings");
        field(net.minecraft.client.Options.class, o -> o.guiScale().get(), null, "field_74335_Z", "guiScale");
        method(Minecraft.class, (mc, a) -> {
            mc.setScreen((net.minecraft.client.gui.screens.Screen) a[0]);
            return null;
        }, "func_147108_a", "displayGuiScreen");
        method(Minecraft.class, (mc, a) -> {
            mc.mouseHandler.grabMouse();
            return null;
        }, "func_71381_h", "setIngameFocus");

        // GuiScreen / GuiContainer: members inherited from the 1.20 Screen
        field(net.minecraft.client.gui.screens.Screen.class, s -> s.width, (s, v) -> s.width = i(v), "field_146294_l", "width");
        field(net.minecraft.client.gui.screens.Screen.class, s -> s.height, (s, v) -> s.height = i(v), "field_146295_m", "height");
        field(GuiScreen.class, s -> s.mc, null, "field_146297_k");
        field(GuiContainer.class, s -> s.mc, null, "field_146297_k");

        // Gui
        method(Gui.class, (g, a) -> {
            g.drawTexturedModalRect(i(a[0]), i(a[1]), i(a[2]), i(a[3]), i(a[4]), i(a[5]));
            return null;
        }, "func_73729_b");
        staticMethod(Gui.class, a -> {
            Gui.drawRect(i(a[0]), i(a[1]), i(a[2]), i(a[3]), i(a[4]));
            return null;
        }, "func_73734_a");
        method(Gui.class, (g, a) -> {
            g.drawCenteredString((FontRenderer) a[0], String.valueOf(a[1]), i(a[2]), i(a[3]), i(a[4]));
            return null;
        }, "func_73732_a");
        method(Gui.class, (g, a) -> {
            g.drawString((FontRenderer) a[0], String.valueOf(a[1]), i(a[2]), i(a[3]), i(a[4]));
            return null;
        }, "func_73731_b");
        field(Gui.class, g -> g.zLevel, (g, v) -> g.zLevel = f(v), "field_73735_i");

        // FontRenderer
        method(FontRenderer.class, (fr, a) -> fr.getStringWidth(String.valueOf(a[0])), "func_78256_a");
        method(FontRenderer.class, (fr, a) -> fr.drawStringWithShadow(String.valueOf(a[0]), f(a[1]), f(a[2]), i(a[3])), "func_175063_a", "func_78261_a");
        method(FontRenderer.class, (fr, a) -> a.length >= 5
                ? fr.drawString(String.valueOf(a[0]), f(a[1]), f(a[2]), i(a[3]), b(a[4]))
                : fr.drawString(String.valueOf(a[0]), i(a[1]), i(a[2]), i(a[3])), "func_78276_b", "func_175065_a");
        method(FontRenderer.class, (fr, a) -> fr.getUnicodeFlag(), "func_82883_a");
        method(FontRenderer.class, (fr, a) -> a.length >= 3
                ? fr.trimStringToWidth(String.valueOf(a[0]), i(a[1]), b(a[2]))
                : fr.trimStringToWidth(String.valueOf(a[0]), i(a[1])), "func_78269_a", "func_78262_a");
        method(FontRenderer.class, (fr, a) -> fr.listFormattedStringToWidth(String.valueOf(a[0]), i(a[1])), "func_78271_c");
        method(FontRenderer.class, (fr, a) -> {
            fr.drawSplitString(String.valueOf(a[0]), i(a[1]), i(a[2]), i(a[3]), i(a[4]));
            return null;
        }, "func_78279_b");
        field(FontRenderer.class, fr -> fr.FONT_HEIGHT, null, "field_78288_b");

        // GuiButton
        field(GuiButton.class, bt -> bt.id, (bt, v) -> bt.id = i(v), "field_146127_k");
        field(GuiButton.class, bt -> bt.enabled, (bt, v) -> bt.enabled = b(v), "field_146124_l");
        field(GuiButton.class, bt -> bt.x, (bt, v) -> bt.x = i(v), "field_146128_h", "xPosition");
        field(GuiButton.class, bt -> bt.y, (bt, v) -> bt.y = i(v), "field_146129_i", "yPosition");
        field(GuiButton.class, bt -> bt.displayString, (bt, v) -> bt.displayString = String.valueOf(v), "field_146126_j");
        field(GuiButton.class, bt -> bt.visible, (bt, v) -> bt.visible = b(v), "field_146125_m");
        field(GuiButton.class, bt -> bt.width, (bt, v) -> bt.width = i(v), "field_146120_f");
        field(GuiButton.class, bt -> bt.height, (bt, v) -> bt.height = i(v), "field_146121_g");

        // GlStateManager (SRG names used by pack scripts)
        Class<?> gsm = GlStateManager.class;
        staticMethod(gsm, a -> { GlStateManager.setActiveTexture(i(a[0])); return null; }, "func_179138_g");
        staticMethod(gsm, a -> { GlStateManager.enableBlend(); return null; }, "func_179147_l");
        staticMethod(gsm, a -> { GlStateManager.disableBlend(); return null; }, "func_179084_k");
        staticMethod(gsm, a -> { GlStateManager.enableLighting(); return null; }, "func_179145_e");
        staticMethod(gsm, a -> { GlStateManager.disableLighting(); return null; }, "func_179140_f");
        staticMethod(gsm, a -> { GlStateManager.bindTexture(i(a[0])); return null; }, "func_179144_i");
        staticMethod(gsm, a -> { GlStateManager.depthFunc(i(a[0])); return null; }, "func_179143_c");
        staticMethod(gsm, a -> { GlStateManager.enableAlpha(); return null; }, "func_179141_d");
        staticMethod(gsm, a -> { GlStateManager.disableAlpha(); return null; }, "func_179118_c");
        staticMethod(gsm, a -> { GlStateManager.colorMask(b(a[0]), b(a[1]), b(a[2]), b(a[3])); return null; }, "func_179135_a");
        staticMethod(gsm, a -> { GlStateManager.depthMask(b(a[0])); return null; }, "func_179132_a");
        staticMethod(gsm, a -> { GlStateManager.color(f(a[0]), f(a[1]), f(a[2]), a.length > 3 ? f(a[3]) : 1.0F); return null; }, "func_179131_c", "func_179124_c");
        staticMethod(gsm, a -> { GlStateManager.disableCull(); return null; }, "func_179129_p");
        staticMethod(gsm, a -> { GlStateManager.enableCull(); return null; }, "func_179089_o");
        staticMethod(gsm, a -> { GlStateManager.enableFog(); return null; }, "func_179127_m");
        staticMethod(gsm, a -> { GlStateManager.disableFog(); return null; }, "func_179106_n");
        staticMethod(gsm, a -> { GlStateManager.enableDepth(); return null; }, "func_179126_j");
        staticMethod(gsm, a -> { GlStateManager.disableDepth(); return null; }, "func_179097_i");
        staticMethod(gsm, a -> { GlStateManager.tryBlendFuncSeparate(i(a[0]), i(a[1]), i(a[2]), i(a[3])); return null; }, "func_179120_a");
        staticMethod(gsm, a -> { GlStateManager.enableTexture2D(); return null; }, "func_179098_w");
        staticMethod(gsm, a -> { GlStateManager.disableTexture2D(); return null; }, "func_179090_x");
        staticMethod(gsm, a -> { GlStateManager.alphaFunc(i(a[0]), f(a[1])); return null; }, "func_179092_a");
        staticMethod(gsm, a -> { GlStateManager.pushMatrix(); return null; }, "func_179094_E");
        staticMethod(gsm, a -> { GlStateManager.popMatrix(); return null; }, "func_179121_F");
        staticMethod(gsm, a -> { GlStateManager.resetColor(); return null; }, "func_179117_G"); // CR400AF-2001 JS: after its LED scroller
    }
}
