package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.nio.FloatBuffer;

/**
 * 1.12 {@code net.minecraft.client.renderer.GlStateManager} (MCP names) on the legacy GL layer. Pack scripts reach it
 * through the class alias; their SRG names are mapped in {@code LegacyMappingsClient}.
 */
@Environment(EnvType.CLIENT)
public final class GlStateManager {
    private static int activeTexture = 0x84C0; // GL_TEXTURE0

    private GlStateManager() {
    }

    public static void pushAttrib() { LegacyGL.pushAttrib(); }
    public static void popAttrib() { LegacyGL.popAttrib(); }
    public static void disableAlpha() { GL11.glDisable(GL11.GL_ALPHA_TEST); }
    public static void enableAlpha() { GL11.glEnable(GL11.GL_ALPHA_TEST); }
    public static void alphaFunc(int func, float ref) { LegacyGL.alphaFunc(func, ref); }
    public static void enableLighting() { GL11.glEnable(GL11.GL_LIGHTING); }
    public static void disableLighting() { GL11.glDisable(GL11.GL_LIGHTING); }
    public static void enableLight(int light) { GL11.glEnable(GL11.GL_LIGHT0 + light); }
    public static void disableLight(int light) { GL11.glDisable(GL11.GL_LIGHT0 + light); }
    public static void enableColorMaterial() { GL11.glEnable(GL11.GL_COLOR_MATERIAL); }
    public static void disableColorMaterial() { GL11.glDisable(GL11.GL_COLOR_MATERIAL); }
    public static void disableDepth() { GL11.glDisable(GL11.GL_DEPTH_TEST); }
    public static void enableDepth() { GL11.glEnable(GL11.GL_DEPTH_TEST); }
    public static void depthFunc(int func) { LegacyGL.depthFunc(func); }
    public static void depthMask(boolean flag) { LegacyGL.depthMask(flag); }
    public static void disableBlend() { GL11.glDisable(GL11.GL_BLEND); }
    public static void enableBlend() { GL11.glEnable(GL11.GL_BLEND); }
    public static void blendFunc(int src, int dst) { LegacyGL.blendFunc(src, dst); }
    public static void tryBlendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) { LegacyGL.blendFunc(srcRgb, dstRgb); }
    public static void enableFog() { GL11.glEnable(GL11.GL_FOG); }
    public static void disableFog() { GL11.glDisable(GL11.GL_FOG); }
    public static void enableCull() { GL11.glEnable(GL11.GL_CULL_FACE); }
    public static void disableCull() { GL11.glDisable(GL11.GL_CULL_FACE); }
    public static void enablePolygonOffset() { GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL); }
    public static void disablePolygonOffset() { GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL); }
    public static void doPolygonOffset(float factor, float units) { LegacyGL.polygonOffset(factor, units); }
    public static void setActiveTexture(int texture) { activeTexture = texture; }
    /** the unit set by setActiveTexture (port: kept here, GL itself is not switched; glGetInteger(GL_ACTIVE_TEXTURE)) */
    public static int getActiveTexture() { return activeTexture; }
    public static void enableTexture2D() { if (activeTexture == 0x84C0) GL11.glEnable(GL11.GL_TEXTURE_2D); else LegacyGL.setLightmapEnabled(true); }
    public static void disableTexture2D() { if (activeTexture == 0x84C0) GL11.glDisable(GL11.GL_TEXTURE_2D); else LegacyGL.setLightmapEnabled(false); }
    public static void bindTexture(int texture) { if (activeTexture == 0x84C0) LegacyGL.bindTexture(texture); }
    public static void enableNormalize() { GL11.glEnable(GL11.GL_NORMALIZE); }
    public static void disableNormalize() { GL11.glDisable(GL11.GL_NORMALIZE); }
    public static void shadeModel(int mode) { }
    public static void enableRescaleNormal() { GL11.glEnable(0x803A); }
    public static void disableRescaleNormal() { GL11.glDisable(0x803A); }
    public static void viewport(int x, int y, int w, int h) { LegacyGL.onExternalGl(); tw.com.c_trec.rtmr.render.gpu.GpuState.viewport(x, y, w, h); }
    public static void colorMask(boolean r, boolean g, boolean b, boolean a) { LegacyGL.colorMask(r, g, b, a); }
    public static void clear(int mask) { com.mojang.blaze3d.systems.RenderSystem.clear(mask, net.minecraft.client.Minecraft.ON_OSX); }
    public static void matrixMode(int mode) { LegacyGL.matrixMode(mode); }
    public static void loadIdentity() { LegacyGL.loadIdentity(); }
    public static void pushMatrix() { LegacyGL.pushMatrix(); }
    public static void popMatrix() { LegacyGL.popMatrix(); }
    public static void getFloat(int pname, FloatBuffer params) { GL11.glGetFloat(pname, params); }
    public static void ortho(double l, double r, double b, double t, double n, double f) { LegacyGL.ortho(l, r, b, t, n, f); }
    public static void rotate(float angle, float x, float y, float z) { LegacyGL.rotate(angle, x, y, z); }
    public static void scale(float x, float y, float z) { LegacyGL.scale(x, y, z); }
    public static void scale(double x, double y, double z) { LegacyGL.scale((float) x, (float) y, (float) z); }
    public static void translate(float x, float y, float z) { LegacyGL.translate(x, y, z); }
    public static void translate(double x, double y, double z) { LegacyGL.translate((float) x, (float) y, (float) z); }
    public static void multMatrix(FloatBuffer m) { LegacyGL.multMatrix(m); }
    public static void color(float r, float g, float b, float a) { LegacyGL.color(r, g, b, a); }
    public static void color(float r, float g, float b) { LegacyGL.color(r, g, b, 1.0F); }
    public static void resetColor() { LegacyGL.color(1.0F, 1.0F, 1.0F, 1.0F); }
    public static void callList(int list) { LegacyGL.callList(list); }
    public static void glLineWidth(float width) { GL11.glLineWidth(width); }
    public static int glGetInteger(int pname) { return GL11.glGetInteger(pname); }
    public static void glBegin(int mode) { GL11.glBegin(mode); }
    public static void glEnd() { GL11.glEnd(); }
    public static void glVertex3f(float x, float y, float z) { GL11.glVertex3f(x, y, z); }
    public static void glTexCoord2f(float u, float v) { GL11.glTexCoord2f(u, v); }
    public static void glNormal3f(float x, float y, float z) { GL11.glNormal3f(x, y, z); }
}
