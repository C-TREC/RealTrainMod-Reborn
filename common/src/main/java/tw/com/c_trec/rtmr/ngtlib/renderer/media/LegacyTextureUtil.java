package tw.com.c_trec.rtmr.ngtlib.renderer.media;

import tw.com.c_trec.rtmr.render.gpu.GpuTextures;
import com.mojang.blaze3d.platform.TextureUtil;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * port: the three 1.12 {@code net.minecraft.client.renderer.texture.TextureUtil} calls the media classes use, with the
 * same GL results (texture name, RGBA storage of mip level 0 only, GL_NEAREST / GL_REPEAT, pixels as ARGB ints).
 */
@Environment(EnvType.CLIENT)
public final class LegacyTextureUtil {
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
        int active = GpuTextures.activeUnit();
        GpuTextures.activeUnit(GpuTextures.UNIT0);
        TextureUtil.prepareImage(id, width, height);
        GpuTextures.activeUnit(active);
        LegacyGL.bindTexture(id);
    }

    /**
     * 1.12 TextureUtil#uploadTexture(id, data, w, h): bindTexture(id), then uploadTextureSub(level 0, blur = false,
     * clamp = false, mipmap = false): GL_NEAREST min / mag filter, GL_REPEAT wrap, glTexSubImage2D of the ARGB ints as
     * GL_BGRA / GL_UNSIGNED_INT_8_8_8_8_REV (1.12 copied them in strips of 4M pixels through a direct buffer; the
     * result is the same). The legacy GL state keeps the texture bound, as 1.12 GlStateManager did.
     */
    public static void uploadTexture(int id, int[] data, int width, int height) {
        int active = GpuTextures.activeUnit();
        GpuTextures.activeUnit(GpuTextures.UNIT0);
        GpuTextures.bind(id);
        GpuTextures.parameter(GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GpuTextures.parameter(GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GpuTextures.parameter(GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GpuTextures.parameter(GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        // 1.20 NativeImage#upload leaves its own unpack row length / skips set: back to the GL defaults 1.12 relied on
        GpuTextures.pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GpuTextures.pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GpuTextures.pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GpuTextures.pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GpuTextures.writeArgb(width, height, data); // GL_BGRA / GL_UNSIGNED_INT_8_8_8_8_REV, as 1.12 uploadTextureSub
        GpuTextures.activeUnit(active);
        LegacyGL.bindTexture(id);
    }
}
