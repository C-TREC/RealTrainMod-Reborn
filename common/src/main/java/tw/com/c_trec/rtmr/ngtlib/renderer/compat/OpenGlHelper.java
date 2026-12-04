package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * 1.12 {@code net.minecraft.client.renderer.OpenGlHelper} (MCP names) on the legacy GL layer, for pack scripts (class
 * alias; SRG names in {@code LegacyMappingsClient}). Used by RTMBodyMotion (lightmap save / restore around its rollsign
 * drawing), NGTOBuilder / SuperRailBuilderX (lib_NGTOBuilderUtilClient) and NPCCarsPack ({@code func_148821_a}).
 * Without it every such access failed and fell back through script try/catch, throwing several exceptions per car per
 * frame.
 */
@Environment(EnvType.CLIENT)
public final class OpenGlHelper {
    /** GL_TEXTURE0 / GL_TEXTURE1 (1.12 with GL 1.3 multitexture) */
    public static int defaultTexUnit = 0x84C0;
    public static int lightmapTexUnit = 0x84C1;
    /** last lightmap coordinates set (1.12: by setLightmapTextureCoords on the lightmap unit; port: LegacyGL#lightmap) */
    public static float lastBrightnessX;
    public static float lastBrightnessY;

    private OpenGlHelper() {
    }

    public static boolean isFramebufferEnabled() {
        return true;
    }

    public static void setActiveTexture(int texture) {
        GlStateManager.setActiveTexture(texture);
    }

    /** the client-array texture unit (LegacyClientArrays: only unit 0's coordinate array is drawn) */
    public static void setClientActiveTexture(int texture) {
        LegacyClientArrays.clientActiveTexture(texture);
    }

    /** 1.12: glMultiTexCoord2f(target, x, y); only the lightmap unit has a meaning here */
    public static void setLightmapTextureCoords(int target, float x, float y) {
        if (target == lightmapTexUnit) {
            LegacyGL.lightmap(x, y);
        }
    }

    /** 1.12: glBlendFuncSeparate; separate alpha factors are not emulated (as GlStateManager#tryBlendFuncSeparate) */
    public static void glBlendFunc(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
        LegacyGL.blendFunc(srcRgb, dstRgb);
    }
}
