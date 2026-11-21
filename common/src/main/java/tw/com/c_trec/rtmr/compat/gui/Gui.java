package tw.com.c_trec.rtmr.compat.gui;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.12 {@code net.minecraft.client.gui.Gui}: the immediate drawing helpers of 1.12 GUIs, drawn through the legacy GL
 * layer with the 1.12 GL state changes (so state leaks between calls behave as in 1.12).
 * The static {@code *Z} variants take the zLevel so {@link GuiScreen} / {@link GuiContainer} (which extend vanilla
 * screens, not this class) share the implementation.
 */
@Environment(EnvType.CLIENT)
public class Gui {
    public static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
    public static final ResourceLocation STAT_ICONS = new ResourceLocation("textures/gui/container/stats_icons.png");
    public static final ResourceLocation ICONS = new ResourceLocation("textures/gui/icons.png");

    public float zLevel;

    public Gui() {
    }

    protected void drawHorizontalLine(int startX, int endX, int y, int color) {
        if (endX < startX) {
            int i = startX;
            startX = endX;
            endX = i;
        }
        drawRect(startX, y, endX + 1, y + 1, color);
    }

    protected void drawVerticalLine(int x, int startY, int endY, int color) {
        if (endY < startY) {
            int i = startY;
            startY = endY;
            endY = i;
        }
        drawRect(x, startY + 1, x + 1, endY, color);
    }

    public static void drawRect(int left, int top, int right, int bottom, int color) {
        if (left < right) {
            int i = left;
            left = right;
            right = i;
        }
        if (top < bottom) {
            int j = top;
            top = bottom;
            bottom = j;
        }
        float a = (float) (color >> 24 & 255) / 255.0F;
        float r = (float) (color >> 16 & 255) / 255.0F;
        float g = (float) (color >> 8 & 255) / 255.0F;
        float b = (float) (color & 255) / 255.0F;
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        LegacyGL.color(r, g, b, a);
        LegacyGL.Mesh m = LegacyGL.begin(GL11.GL_QUADS);
        m.vertex(left, bottom, 0.0D);
        m.vertex(right, bottom, 0.0D);
        m.vertex(right, top, 0.0D);
        m.vertex(left, top, 0.0D);
        m.end();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
    }

    protected void drawGradientRect(int left, int top, int right, int bottom, int startColor, int endColor) {
        drawGradientRectZ(left, top, right, bottom, startColor, endColor, this.zLevel);
    }

    public static void drawGradientRectZ(int left, int top, int right, int bottom, int startColor, int endColor, float zLevel) {
        int a1 = startColor >> 24 & 255, r1 = startColor >> 16 & 255, g1 = startColor >> 8 & 255, b1 = startColor & 255;
        int a2 = endColor >> 24 & 255, r2 = endColor >> 16 & 255, g2 = endColor >> 8 & 255, b2 = endColor & 255;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        LegacyGL.Mesh m = LegacyGL.begin(GL11.GL_QUADS);
        m.color(r1, g1, b1, a1);
        m.vertex(right, top, zLevel);
        m.vertex(left, top, zLevel);
        m.color(r2, g2, b2, a2);
        m.vertex(left, bottom, zLevel);
        m.vertex(right, bottom, zLevel);
        m.end();
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    public void drawCenteredString(FontRenderer fontRenderer, String text, int x, int y, int color) {
        fontRenderer.drawStringWithShadow(text, (float) (x - fontRenderer.getStringWidth(text) / 2), (float) y, color);
    }

    public void drawString(FontRenderer fontRenderer, String text, int x, int y, int color) {
        fontRenderer.drawStringWithShadow(text, (float) x, (float) y, color);
    }

    public void drawTexturedModalRect(int x, int y, int textureX, int textureY, int width, int height) {
        drawTexturedModalRectZ(x, y, textureX, textureY, width, height, this.zLevel);
    }

    public static void drawTexturedModalRectZ(float x, float y, int textureX, int textureY, int width, int height, float zLevel) {
        float f = 0.00390625F;
        LegacyGL.Mesh m = LegacyGL.begin(GL11.GL_QUADS);
        m.tex((float) (textureX) * f, (float) (textureY + height) * f);
        m.vertex(x, y + height, zLevel);
        m.tex((float) (textureX + width) * f, (float) (textureY + height) * f);
        m.vertex(x + width, y + height, zLevel);
        m.tex((float) (textureX + width) * f, (float) (textureY) * f);
        m.vertex(x + width, y, zLevel);
        m.tex((float) (textureX) * f, (float) (textureY) * f);
        m.vertex(x, y, zLevel);
        m.end();
    }

    public void drawTexturedModalRect(float xCoord, float yCoord, int minU, int minV, int maxU, int maxV) {
        drawTexturedModalRectZ(xCoord, yCoord, minU, minV, maxU, maxV, this.zLevel);
    }

    public void drawTexturedModalRect(int xCoord, int yCoord, TextureAtlasSprite sprite, int widthIn, int heightIn) {
        drawSpriteZ(xCoord, yCoord, sprite, widthIn, heightIn, this.zLevel);
    }

    public static void drawSpriteZ(int x, int y, TextureAtlasSprite sprite, int w, int h, float zLevel) {
        LegacyGL.Mesh m = LegacyGL.begin(GL11.GL_QUADS);
        m.tex(sprite.getU0(), sprite.getV1());
        m.vertex(x, y + h, zLevel);
        m.tex(sprite.getU1(), sprite.getV1());
        m.vertex(x + w, y + h, zLevel);
        m.tex(sprite.getU1(), sprite.getV0());
        m.vertex(x + w, y, zLevel);
        m.tex(sprite.getU0(), sprite.getV0());
        m.vertex(x, y, zLevel);
        m.end();
    }

    public static void drawModalRectWithCustomSizedTexture(int x, int y, float u, float v, int width, int height, float textureWidth, float textureHeight) {
        float f = 1.0F / textureWidth;
        float f1 = 1.0F / textureHeight;
        LegacyGL.Mesh m = LegacyGL.begin(GL11.GL_QUADS);
        m.tex(u * f, (v + (float) height) * f1);
        m.vertex(x, y + height, 0.0D);
        m.tex((u + (float) width) * f, (v + (float) height) * f1);
        m.vertex(x + width, y + height, 0.0D);
        m.tex((u + (float) width) * f, v * f1);
        m.vertex(x + width, y, 0.0D);
        m.tex(u * f, v * f1);
        m.vertex(x, y, 0.0D);
        m.end();
    }

    public static void drawScaledCustomSizeModalRect(int x, int y, float u, float v, int uWidth, int vHeight, int width, int height, float tileWidth, float tileHeight) {
        float f = 1.0F / tileWidth;
        float f1 = 1.0F / tileHeight;
        LegacyGL.Mesh m = LegacyGL.begin(GL11.GL_QUADS);
        m.tex(u * f, (v + (float) vHeight) * f1);
        m.vertex(x, y + height, 0.0D);
        m.tex((u + (float) uWidth) * f, (v + (float) vHeight) * f1);
        m.vertex(x + width, y + height, 0.0D);
        m.tex((u + (float) uWidth) * f, v * f1);
        m.vertex(x + width, y, 0.0D);
        m.tex(u * f, v * f1);
        m.vertex(x, y, 0.0D);
        m.end();
    }
}
