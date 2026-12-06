package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * The OpenGL 1.2 constants the ported 1.12 renderers name (GL_RESCALE_NORMAL for {@link GL11#glEnable}, clamp /
 * pixel formats), so that they need not refer to LWJGL (GPU backend seam, tw.com.c_trec.rtmr.render.gpu). Pack scripts
 * still get LWJGL's own GL12 for the name {@code org.lwjgl.opengl.GL12}.
 */
@Environment(EnvType.CLIENT)
public final class GL12 {
    private GL12() {
    }

    public static final int GL_RESCALE_NORMAL = 0x803A, GL_CLAMP_TO_EDGE = 0x812F;
    public static final int GL_BGR = 0x80E0, GL_BGRA = 0x80E1;
    public static final int GL_UNSIGNED_BYTE_3_3_2 = 0x8032, GL_UNSIGNED_SHORT_4_4_4_4 = 0x8033, GL_UNSIGNED_SHORT_5_5_5_1 = 0x8034,
            GL_UNSIGNED_INT_8_8_8_8 = 0x8035, GL_UNSIGNED_INT_10_10_10_2 = 0x8036, GL_UNSIGNED_BYTE_2_3_3_REV = 0x8362,
            GL_UNSIGNED_SHORT_5_6_5 = 0x8363, GL_UNSIGNED_SHORT_5_6_5_REV = 0x8364, GL_UNSIGNED_SHORT_4_4_4_4_REV = 0x8365,
            GL_UNSIGNED_SHORT_1_5_5_5_REV = 0x8366, GL_UNSIGNED_INT_8_8_8_8_REV = 0x8367, GL_UNSIGNED_INT_2_10_10_10_REV = 0x8368;
    public static final int GL_TEXTURE_MIN_LOD = 0x813A, GL_TEXTURE_MAX_LOD = 0x813B, GL_TEXTURE_BASE_LEVEL = 0x813C, GL_TEXTURE_MAX_LEVEL = 0x813D;
    public static final int GL_LIGHT_MODEL_COLOR_CONTROL = 0x81F8, GL_SINGLE_COLOR = 0x81F9, GL_SEPARATE_SPECULAR_COLOR = 0x81FA;
}
