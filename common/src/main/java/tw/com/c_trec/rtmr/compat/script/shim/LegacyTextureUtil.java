package tw.com.c_trec.rtmr.compat.script.shim;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;

import java.awt.image.BufferedImage;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.12 {@code net.minecraft.client.renderer.texture.TextureUtil} for pack scripts (E259 lib_CustomTexture: a GL
 * texture per GIF / PNG frame), with the 1.12 SRG and MCP names, and the TextureManager calls that go with it
 * (see LegacyMappingsRebornClient). Render thread only, as in 1.12.
 */
@Environment(EnvType.CLIENT)
public final class LegacyTextureUtil {
    private LegacyTextureUtil() {
    }

    /** 1.12 TextureUtil#glGenTextures: a new GL texture name */
    public static int func_110996_a() {
        return glGenTextures();
    }

    public static int glGenTextures() {
        RenderSystem.assertOnRenderThreadOrInit();
        return TextureUtil.generateTextureId();
    }

    /**
     * 1.12 TextureUtil#uploadTextureImage(textureId, image) = uploadTextureImageAllocate(id, image, blur false, clamp
     * false): (re)allocates the texture at the image size, uploads the ARGB pixels with GL_NEAREST filtering and
     * GL_REPEAT wrapping, leaves the texture bound; returns the id. 1.12 deleted and re-created the name first, which the
     * core profile does not allow for a bound name, so the storage is re-specified instead (same result).
     */
    public static int func_110987_a(int textureId, BufferedImage image) {
        return uploadTextureImage(textureId, image);
    }

    public static int uploadTextureImage(int textureId, BufferedImage image) {
        RenderSystem.assertOnRenderThreadOrInit();
        int w = image.getWidth(), h = image.getHeight();
        NativeImage pixels = toNativeImage(image);
        // on texture unit 0 (the unit legacy draws take their texture from), whatever unit was active
        int active = tw.com.c_trec.rtmr.render.gpu.GpuTextures.activeUnit();
        RenderSystem.activeTexture(tw.com.c_trec.rtmr.render.gpu.GpuTextures.UNIT0);
        TextureUtil.prepareImage(textureId, 0, w, h);
        pixels.upload(0, 0, 0, 0, 0, w, h, false, false, false, true);
        RenderSystem.activeTexture(active);
        // 1.12 left the texture bound: what the script draws next uses it
        LegacyGL.bindTexture(textureId);
        return textureId;
    }

    /** 1.12 TextureUtil#deleteTexture */
    public static void func_147942_a(int textureId) {
        deleteTexture(textureId);
    }

    public static void deleteTexture(int textureId) {
        RenderSystem.assertOnRenderThreadOrInit();
        TextureUtil.releaseTextureId(textureId);
    }

    /** 1.12 DynamicTexture / TextureUtil uploaded the ARGB ints of the image; NativeImage#setPixelRGBA takes ABGR */
    public static NativeImage toNativeImage(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = argb[y * w + x];
                out.setPixelRGBA(x, y, (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16));
            }
        }
        return out;
    }

    private static final Map<String, int[]> DYNAMIC_COUNTERS = new ConcurrentHashMap<>();

    /**
     * 1.12 TextureManager#getDynamicTextureLocation(name, texture): registers the texture as
     * "minecraft:dynamic/&lt;name&gt;_&lt;n&gt;" (n counts per name from 1); 1.12 ResourceLocation lower-cased the path
     */
    public static ResourceLocation dynamicTextureLocation(TextureManager tm, String name, DynamicTexture texture) {
        int n = ++DYNAMIC_COUNTERS.computeIfAbsent(name, k -> new int[1])[0];
        ResourceLocation rl = new ResourceLocation(String.format(Locale.ROOT, "dynamic/%s_%d", name, n).toLowerCase(Locale.ROOT));
        tm.register(rl, texture);
        return rl;
    }

    /**
     * 1.12 TextureManager#bindTexture(location) inside a legacy draw section: a texture registered with the manager
     * (getDynamicTextureLocation, vanilla ones) by its id, anything else (pack textures) as NGTUtilClient#bindTexture
     */
    public static void bindTexture(TextureManager tm, ResourceLocation rl) {
        AbstractTexture t = rl instanceof jp.ngt.ngtlib.io.ResourceLocationCustom ? null : tm.getTexture(rl, null);
        if (t == null) {
            jp.ngt.ngtlib.util.NGTUtilClient.bindTexture(rl);
        } else if (LegacyGL.isRecording()) {
            LegacyGL.bindTexture(t::getId);
        } else {
            LegacyGL.bindTexture(t.getId());
        }
    }
}
