/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.gui;

import tw.com.c_trec.rtmr.gui.RTMGuiClientInit;

import jp.ngt.ngtlib.io.ScriptUtil;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.ClientProxy;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import net.minecraft.client.Minecraft;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;
import tw.com.c_trec.rtmr.compat.gui.ScaledResolution;
import net.minecraft.world.entity.Entity;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

@Environment(EnvType.CLIENT)
public class GuiIngameCustom extends GuiScreen {
    private static final ResourceLocation TEX_CAB = new ResourceLocation("minecraft", "textures/gui/cab.png");
    private static final ResourceLocation TEX_SCOPE = new ResourceLocation("rtm", "textures/gui/scope.png");
    private static final ResourceLocation TEX_NVD = new ResourceLocation("rtm", "textures/gui/nvd.png");


    public GuiIngameCustom(Minecraft par1) {
        super();
        this.mc = par1;
        this.zLevel = -100.0F;
    }

    /**
     * 1.12 RenderGameOverlayEvent.Pre (RTMEventHandlerClient): HOTBAR (true, drawn before the hotbar) or HELMET (false).
     * port: called from GuiHotbarMixin with the HUD GuiGraphics in a legacy GUI section.
     */
    public void onRenderGui(boolean hotbar) {
        if (hotbar && this.mc.options.renderDebug) {
            // KaizPatchX behavior (user decision 2026-11-11): K ElementType.DEBUG overlay (drawn in the same HUD pass here)
            this.setScale(new ScaledResolution(this.mc));
            this.renderDebugGui();
        }
        if (hotbar) {
            if (!this.mc.player.isPassenger() || !this.mc.options.getCameraType().isFirstPerson()) {
                return;
            }

            this.setScale(new ScaledResolution(this.mc));

            Entity ridingEntity = this.mc.player.getVehicle();
            if (ridingEntity instanceof EntityVehicleBase) {
                this.renderVehicleGui((EntityVehicleBase) ridingEntity);
            }
            else if (ridingEntity instanceof jp.ngt.rtm.entity.train.parts.EntityArtillery) {
                this.renderArtilleryGui((jp.ngt.rtm.entity.train.parts.EntityArtillery) ridingEntity);
            }

            // 1.12 then re-bound Gui.ICONS for the vanilla hotbar; the 1.20 hotbar does not use the legacy binding
        } else {
            // HELMET (port: called from GunHudMixin where vanilla draws the pumpkin overlay; a view mode >= 0 skips it,
            //  as the 1.12 event cancel)
            byte viewMode = ClientProxy.getViewMode(this.mc.player);
            if (viewMode == 4) {
                // 1.12 RTMEventHandlerClient#onRenderGui called Camera#onRenderGameOverlayPre for every
                // RenderGameOverlayEvent.Pre: ALL and HELMET come before this (the later elements: RTMGuiClientInit)
                jp.ngt.rtm.gui.camera.Camera.INSTANCE.onRenderGameOverlayPre();
                jp.ngt.rtm.gui.camera.Camera.INSTANCE.onRenderGameOverlayPre();
            }
            if (viewMode >= 0) {
                ScaledResolution sr = new ScaledResolution(this.mc);
                int w = sr.getScaledWidth();
                int h = sr.getScaledHeight();
                if (viewMode == 3) {
                    this.renderNVD(w, h);
                } else if (viewMode == 1 || viewMode == 2) {
                    this.renderScope(w, h);
                }
            }
            if (viewMode == 4) {
                ScaledResolution sr = new ScaledResolution(this.mc);
                jp.ngt.rtm.gui.camera.Camera.INSTANCE.render(this.mc, sr.getScaledWidth(), sr.getScaledHeight());
            } else {
                jp.ngt.rtm.gui.camera.Camera.INSTANCE.off();
            }
        }
    }

    private void renderArtilleryGui(jp.ngt.rtm.entity.train.parts.EntityArtillery artillery) {
        FontRenderer renderer = FontRenderer.get();
        renderer.drawStringWithShadow("Yaw : " + artillery.getBarrelYaw(), 2, this.height - 40, 16777215);
        renderer.drawStringWithShadow("Pitch : " + -artillery.getBarrelPitch(), 2, this.height - 30, 16777215);
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K GuiIngameCustom#renderVehicleGui: a vehicle with a GUI script
     * runs it (also when notDisplayCab is set), otherwise a train gets the default cab panel. No ATS panel and no
     * timetable box (both AppleExtended additions).
     */
    private void renderVehicleGui(EntityVehicleBase vehicle) {
        ModelSetVehicleBase modelSet = (ModelSetVehicleBase) vehicle.getResourceState().getResourceSet();
        if (modelSet != null && modelSet.guiSE != null) {
            NGTUtilClient.bindTexture(modelSet.guiTexture != null ? modelSet.guiTexture : TEX_CAB);
            // port: a failing GUI script is reported and its unpopped drawing state put back
            int[] gl = tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.snapshot();
            ScriptUtil.callSafely(modelSet.guiSE, "renderGui", null, vehicle, this);
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.restore(gl); // (nothing to do after a script that finished)
        } else if (vehicle instanceof EntityTrainBase) {
            this.renderDefaultTrainGui((EntityTrainBase) vehicle);
        }
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K GuiIngameCustom#renderDefaultTrainGui: the cab panel, or with
     * notDisplayCab the text fallback (Speed / Notch / Signal / Time / Time at the bottom left).
     */
    private void renderDefaultTrainGui(EntityTrainBase train) {
        FontRenderer fontrenderer = FontRenderer.get();
        ModelSetVehicleBase model = (ModelSetVehicleBase) train.getResourceState().getResourceSet();
        if (model != null && !model.getConfig().notDisplayCab) {
            NGTUtilClient.bindTexture(model.guiTexture != null ? model.guiTexture : TEX_CAB);

            int k = this.width / 2;
            this.drawTexturedModalRect(k - 208, this.height - 48, 0, 0, 416, 48);
            this.drawMeterAndLever(train);
            this.drawWatch();

            //Speed
            fontrenderer.drawStringWithShadow(String.valueOf(this.getSpeed(train)), k - 138, this.height - 11, 0x00FF00);
            //Brake
            fontrenderer.drawStringWithShadow(String.valueOf(this.getBrake(train)), k - 178, this.height - 11, 0x00FF00);
            //Time
            fontrenderer.drawStringWithShadow(String.valueOf(this.getWorldTime()), k + 130, this.height - 40, 0x00FF00);
            fontrenderer.drawStringWithShadow(this.getTime(), k + 130, this.height - 30, 0x00FF00);
            // port addition (TrainControl, Render/showControlSource): lever and effective command while they differ
            String control = controlText(train);
            if (control != null) {
                fontrenderer.drawStringWithShadow(control, k - 120, this.height - 58, 0xFFD040);
            }
        } else {
            //speed/3.0F*20F*3.6F*3F
            //2,2が一番上, 文字サイズ10
            fontrenderer.drawStringWithShadow("Speed : " + this.getSpeed(train), 2, this.height - 50, 16777215);
            String control = controlText(train); // port addition (TrainControl): "Notch : P5 -> B4 [ATC]" while they differ
            fontrenderer.drawStringWithShadow("Notch : " + (control != null ? control : String.valueOf(train.getNotch())), 2, this.height - 40, 16777215);
            fontrenderer.drawStringWithShadow("Signal : " + train.getSignal(), 2, this.height - 30, 16777215);
            fontrenderer.drawStringWithShadow("Time : " + this.getWorldTime(), 2, this.height - 20, 16777215);
            fontrenderer.drawStringWithShadow("Time : " + this.getTime(), 2, this.height - 10, 16777215);
        }
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K renderDebugGui (Forge ElementType.DEBUG, i.e. while the F3 screen
     * is shown): world time and clock time at the bottom left. (K's RTMUtil.MESSAGELIST is never filled in K.)
     */
    private void renderDebugGui() {
        FontRenderer fontrenderer = FontRenderer.get();
        fontrenderer.drawStringWithShadow("Time : " + this.getWorldTime(), 2, this.height - 20, 0xFFFFFF);
        fontrenderer.drawStringWithShadow("Time : " + this.getTime(), 2, this.height - 10, 0xFFFFFF);
    }

    /**
     * port addition (TrainControl, user decision 2026-12-10): "P5 → B4 [ATC]" (lever → effective command [channel]) while
     * an automatic system makes the train run otherwise than the lever; null when the lever decides (or the option is off)
     */
    static String controlText(EntityTrainBase train) {
        if (!jp.ngt.rtm.RTMConfig.showControlSource || !train.isControlActive()) {
            return null;
        }
        int lever = train.getNotch(), effective = train.getEffectiveNotch();
        String source = train.getControlSource();
        if (lever == effective && source.isEmpty()) {
            return null;
        }
        int eb = train.getResourceState().getResourceSet().getConfig().getEmergencyNotch();
        String text = notchName(lever, eb) + " → " + notchName(effective, eb);
        if (!source.isEmpty()) {
            int cut = Math.max(source.lastIndexOf('/'), source.lastIndexOf(':'));
            text += " [" + source.substring(cut + 1).toUpperCase(java.util.Locale.ROOT) + "]";
        }
        return text;
    }

    private static String notchName(int notch, int eb) {
        if (notch > 0) return "P" + notch;
        if (notch == 0) return "N";
        return eb < 0 && notch <= eb ? "EB" : "B" + (-notch);
    }

    public int getWidth() {
        return this.width;
    }

    public int getHeight() {
        return this.height;
    }

    public int getSpeed(EntityVehicleBase train) {
        return (int) ((train.getSpeed() * 72.0F) + 0.5F);
    }

    public int getBrake(EntityTrainBase train) {
        return train.brakeCount * 3;
    }

    public int getWorldTime() {
        return (int) this.mc.player.level().getDayTime() % 24000;
    }

    public String getTime() {
        int t0 = this.getWorldTime();
        int hour = ((t0 / 1000) + 6) % 24;
        int minute = (int) ((float) (t0 % 1000) * 0.06F);
        // KaizPatchX behavior (user decision 2026-11-11): K format "%d:%02d" (AppleExtended printed 6:5)
        return String.format("%d:%02d", hour, minute);
    }

    private void setScale(ScaledResolution par1) {
        this.width = par1.getScaledWidth();
        this.height = par1.getScaledHeight();
    }

    private void drawMeterAndLever(EntityTrainBase train) {
        int halfW = this.getWidth() / 2;
        float rMax = 240.0F;
        int startX = halfW - 176;
        int startY = this.height - 29;

        float r1 = rMax * (float) train.brakeAirCount / 2880.0F;
        this.drawMeter(startX, startY, 32, 32, 48, r1, 512);
        float r2 = rMax * (float) this.getBrake(train) / 432.0F;
        this.drawMeter(startX, startY, 32, 0, 48, r2, 512);

        // KaizPatchX behavior (user decision 2026-11-11): full scale = the last maxSpeed entry (K), not maxSpeed[4]
        float[] maxSpeed = (train.getResourceState().getResourceSet().getConfig()).maxSpeed;
        float f3 = maxSpeed[maxSpeed.length - 1];
        float f4 = 270.0F * Math.abs(train.getSpeed()) / f3;
        this.drawMeter(halfW - 136, this.height - 29, 32, 64, 48, f4, 512);

        this.drawLever(train);
    }

    private void drawLever(EntityTrainBase train) {
        int halfW = this.width / 2;
        float d = 1.0F / 512.0F;

        int notch = train.getNotch() * 3;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) (halfW - 104), (float) (this.height + notch) - 19.5F, 0.0F);
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(4.0F, 1.5F, this.zLevel, 8.0F * d, 83.0F * d);
        tessellator.addVertexWithUV(4.0F, -1.5F, this.zLevel, 8.0F * d, 80.0F * d);
        tessellator.addVertexWithUV(-4.0F, -1.5F, this.zLevel, 0.0F, 80.0F * d);
        tessellator.addVertexWithUV(-4.0F, 1.5F, this.zLevel, 0.0F, 83.0F * d);
        tessellator.draw();
        GL11.glPopMatrix();
    }

    private void drawWatch() {
        int startX = (this.width / 2) + 112;
        int startY = this.height - 16;
        int t0 = this.getWorldTime();

        int t1 = ((t0 / 1000) + 6) % 12;
        float hour = 360.0F * (float) t1 / 12.0F;
        this.drawMeter(startX, startY, 32, 96, 48, hour + 135.0F, 512);

        int t2 = (int) ((float) (t0 % 1000) * 0.06F);
        float minute = 360.0F * (float) t2 / 60.0F;
        this.drawMeter(startX, startY, 32, 128, 48, minute + 135.0F, 512);
    }

    @Override
    public void drawTexturedModalRect(int x, int y, int u, int v, int w, int h) {
        this.drawRectangle(x, y, u, v, w, h, 512);
    }

    public void drawRectangle(int x, int y, int u, int v, int w, int h, int texSize) {
        this.drawRectangle(x, y, 0, 0, w, h, u, v, texSize);
    }

    public void drawRectangle(int startX, int startY, int offsetX, int offsetY, int w, int h, int u, int v, int texSize) {
        float fu = 1.0F / (float) texSize;
        float fv = 1.0F / (float) texSize;
        int x = startX + offsetX;
        int y = startY + offsetY;
        float z = (float) this.zLevel;
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV((float) x, (float) (y + h), z, ((float) (u + 0) * fu), ((float) (v + h) * fv));
        tessellator.addVertexWithUV((float) (x + w), (float) (y + h), z, ((float) (u + w) * fu), ((float) (v + h) * fv));
        tessellator.addVertexWithUV((float) (x + w), (float) y, z, ((float) (u + w) * fu), ((float) (v + 0) * fv));
        tessellator.addVertexWithUV((float) x, (float) y, z, ((float) (u + 0) * fu), ((float) (v + 0) * fv));
        tessellator.draw();
    }

    public void drawMeter(int startX, int startY, int size, int u, int v, float rotation, int texSize) {
        int offset = -(size / 2);
        GL11.glPushMatrix();
        GL11.glTranslatef((float) startX, (float) startY, 0.0F);
        GL11.glRotatef(rotation, 0.0F, 0.0F, 1.0F);
        this.drawRectangle(0, 0, offset, offset, size, size, u, v, texSize);
        GL11.glPopMatrix();
    }

    protected void renderScope(int w, int h) {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        float d0 = (float) (w - h) / 2.0F;
        float d1 = -90.0F;
        NGTUtilClient.bindTexture(TEX_SCOPE);
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(d0, (float) h, d1, 0.0F, 1.0F);
        tessellator.addVertexWithUV(d0 + (float) h, (float) h, d1, 1.0F, 1.0F);
        tessellator.addVertexWithUV(d0 + (float) h, 0.0F, d1, 1.0F, 0.0F);
        tessellator.addVertexWithUV(d0, 0.0F, d1, 0.0F, 0.0F);
        tessellator.draw();

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        tessellator.startDrawingQuads();
        tessellator.setColorOpaque_I(0);
        tessellator.addVertexWithUV(0.0F, (float) h, d1, 0.0F, 1.0F);
        tessellator.addVertexWithUV(d0, (float) h, d1, 1.0F, 1.0F);
        tessellator.addVertexWithUV(d0, 0.0F, d1, 1.0F, 0.0F);
        tessellator.addVertexWithUV(0.0F, 0.0F, d1, 0.0F, 0.0F);

        tessellator.addVertexWithUV(d0 + (float) h, (float) h, d1, 0.0F, 1.0F);
        tessellator.addVertexWithUV((float) w, (float) h, d1, 1.0F, 1.0F);
        tessellator.addVertexWithUV((float) w, 0.0F, d1, 1.0F, 0.0F);
        tessellator.addVertexWithUV(d0 + (float) h, 0.0F, d1, 0.0F, 0.0F);
        tessellator.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);

        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    protected void renderNVD(int w, int h) {
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        float d1 = -90.0F;

        NGTTessellator tessellator = NGTTessellator.instance;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        tessellator.startDrawingQuads();
        tessellator.setColorOpaque_I(0x309030);
        tessellator.addVertexWithUV(0.0F, (float) h, d1, 0.0F, 1.0F);
        tessellator.addVertexWithUV((float) w, (float) h, d1, 1.0F, 1.0F);
        tessellator.addVertexWithUV((float) w, 0.0F, d1, 1.0F, 0.0F);
        tessellator.addVertexWithUV(0.0F, 0.0F, d1, 0.0F, 0.0F);
        tessellator.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);

        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        NGTUtilClient.bindTexture(TEX_NVD);
        tessellator.startDrawingQuads();
        float f0 = ((float) h / (float) w) * 0.5F;
        tessellator.addVertexWithUV(0.0F, (float) h, d1, 0.0F, 0.5F + f0);
        tessellator.addVertexWithUV((float) w, (float) h, d1, 1.0F, 0.5F + f0);
        tessellator.addVertexWithUV((float) w, 0.0F, d1, 1.0F, 0.5F - f0);
        tessellator.addVertexWithUV(0.0F, 0.0F, d1, 0.0F, 0.5F - f0);
        tessellator.draw();

        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
