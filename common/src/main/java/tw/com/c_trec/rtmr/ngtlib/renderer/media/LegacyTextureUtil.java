package tw.com.c_trec.rtmr.ngtlib.renderer.media;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;

/**
 * port: the three 1.12 {@code net.minecraft.client.renderer.texture.TextureUtil} calls the media classes use, with the
 * same GL results (texture name, RGBA storage of mip level 0 only, GL_NEAREST / GL_REPEAT, pixels as ARGB ints).
 */
@Environment(EnvType.CLIENT)
public final class LegacyTextureUtil {
    /** 1.12 GL_BGRA / GL_UNSIGNED_INT_8_8_8_8_REV: an int[] of ARGB pixels as uploaded by TextureUtil#uploadTextureSub */
    private static final int FORMAT = GL12C.GL_BGRA;
    private static final int TYPE = GL12C.GL_UNSIGNED_INT_8_8_8_8_REV;

    private LegacyTextureUtil() {
    }

    /** 1.12 TextureUtil#glGenTextures */
    public static int glGenTextures() {
        return TextureUtil.generateTextureId();
    }

    /**
     * 1.12 TextureUtil#allocateTexture(id, w, h) = allocateTextureImpl(id, 0, w, h): delete + bind, MAX_LEVEL / MIN_LOD /
     * MAX_LOD 0, LOD_BIAS 0, glTexImage2D(level 0, GL_RGBA, w, h, null). 1.20 TextureUtil#prepareImage(id, w, h) sets
     * the same (port: without the glDeleteTextures, which would make the name unusable in a core profile; the
     * glTexImage2D replaces the storage the same way).
     */
    public static void allocateTexture(int id, int width, int height) {
        int active = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
        TextureUtil.prepareImage(id, width, height);
        GlStateManager._activeTexture(active);
        LegacyGL.bindTexture(id);
    }

    /**
     * 1.12 TextureUtil#uploadTexture(id, data, w, h): bindTexture(id), then uploadTextureSub(level 0, blur = false,
     * clamp = false, mipmap = false): GL_NEAREST min / mag filter, GL_REPEAT wrap, glTexSubImage2D of the ARGB ints as
     * GL_BGRA / GL_UNSIGNED_INT_8_8_8_8_REV (1.12 copied them in strips of 4M pixels through a direct buffer; the
     * result is the same). The legacy GL state keeps the texture bound, as 1.12 GlStateManager did.
     */
    public static void uploadTexture(int id, int[] data, int width, int height) {
        int active = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
        GlStateManager._bindTexture(id);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL11C.GL_REPEAT);
        // 1.20 NativeImage#upload leaves its own unpack row length / skips set: back to the GL defaults 1.12 relied on
        GlStateManager._pixelStore(GL11C.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 4);
        GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, width, height, FORMAT, TYPE, data);
        GlStateManager._activeTexture(active);
        LegacyGL.bindTexture(id);
    }
}
