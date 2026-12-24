package tw.com.c_trec.rtmr.client;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.render.gpu.GpuState;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;
import jp.ngt.rtm.gui.GuiIngameCustom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import tw.com.c_trec.rtmr.util.RepeatLog;

/** 1.12 RTMEventHandlerClient#onRenderGameOverlay: GuiIngameCustom before the hotbar (HOTBAR) and the helmet overlay (HELMET) */
@Environment(EnvType.CLIENT)
public final class RTMHud {
    private static GuiIngameCustom guiInGame;

    private RTMHud() {
    }

    private static GuiIngameCustom gui(Minecraft mc) {
        if (guiInGame == null) {
            guiInGame = new GuiIngameCustom(mc);
        }
        return guiInGame;
    }

    public static void renderPreHotbar(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        tw.com.c_trec.rtmr.render.RenderDiag.hud(g);
        GuiIngameCustom gui = gui(mc);
        boolean blend = GpuState.isEnabled(GL11.GL_BLEND);
        LegacyGui.begin(g);
        try {
            gui.onRenderGui(true);
        } catch (RuntimeException e) {
            RepeatLog.error("in-game GUI " + e, "[gui] in-game GUI", e);
        } finally {
            LegacyGui.end();
            if (blend) {
                // LegacyGui.end leaves blend off (restoreVanillaState); Gui#render draws the spyglass scope, pumpkin /
                // powder snow / portal overlays and the hotbar sprite right after these hooks with blend on
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            }
        }
    }

    /** 1.12 RenderGameOverlayEvent.Pre(HELMET): scope / night vision overlays (blend on, as GuiIngameForge) */
    public static void renderHelmet(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        GuiIngameCustom gui = gui(mc);
        boolean blend = GpuState.isEnabled(GL11.GL_BLEND);
        LegacyGui.begin(g);
        try {
            GL11.glEnable(GL11.GL_BLEND);
            gui.onRenderGui(false);
        } catch (RuntimeException e) {
            RepeatLog.error("in-game GUI " + e, "[gui] in-game GUI", e);
        } finally {
            LegacyGui.end();
            if (blend) {
                // LegacyGui.end leaves blend off (restoreVanillaState); Gui#render draws the spyglass scope, pumpkin /
                // powder snow / portal overlays and the hotbar sprite right after these hooks with blend on
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            }
        }
    }
}
