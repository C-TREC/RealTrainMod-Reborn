package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * LWJGL2 {@code org.lwjgl.opengl.GL13} for pack scripts (class alias), on the legacy GL layer like {@link GL11}.
 * Without it scripts got LWJGL3's GL13 itself: {@code glActiveTexture} switched the GL unit behind RenderSystem's
 * cache, and the compatibility-profile calls ({@code glMultiTexCoord*}, {@code glClientActiveTexture}) have no function
 * in the core profile, so LWJGL aborted the JVM ("No context is current or a function that is not available"):
 * SuperRailBuilderX's tool GUI restores the texture coordinates of both units with them every frame.
 * <p>
 * The active unit is the one {@link OpenGlHelper#setActiveTexture} keeps (GlStateManager, not switched in GL;
 * {@code GL11.glGetInteger(GL_ACTIVE_TEXTURE)} answers it); texture coordinates go where the legacy layer has them:
 * unit 0 = the current texture coordinate ({@code GL11.glTexCoord*}), the lightmap unit = the lightmap coordinates
 * (1.12 OpenGlHelper#setLightmapTextureCoords was glMultiTexCoord2f on it); other units have no meaning here.
 */
@Environment(EnvType.CLIENT)
public final class GL13 {
    private GL13() {
    }

    public static final int GL_TEXTURE0 = 0x84C0, GL_TEXTURE1 = 0x84C1, GL_TEXTURE2 = 0x84C2, GL_TEXTURE3 = 0x84C3, GL_TEXTURE4 = 0x84C4,
            GL_TEXTURE5 = 0x84C5, GL_TEXTURE6 = 0x84C6, GL_TEXTURE7 = 0x84C7, GL_TEXTURE8 = 0x84C8, GL_TEXTURE9 = 0x84C9, GL_TEXTURE10 = 0x84CA,
            GL_TEXTURE11 = 0x84CB, GL_TEXTURE12 = 0x84CC, GL_TEXTURE13 = 0x84CD, GL_TEXTURE14 = 0x84CE, GL_TEXTURE15 = 0x84CF;
    public static final int GL_ACTIVE_TEXTURE = 0x84E0, GL_CLIENT_ACTIVE_TEXTURE = 0x84E1, GL_MAX_TEXTURE_UNITS = 0x84E2;
    public static final int GL_MULTISAMPLE = 0x809D, GL_SAMPLE_ALPHA_TO_COVERAGE = 0x809E, GL_SAMPLE_ALPHA_TO_ONE = 0x809F, GL_SAMPLE_COVERAGE = 0x80A0;
    public static final int GL_TEXTURE_CUBE_MAP = 0x8513, GL_CLAMP_TO_BORDER = 0x812D;
    public static final int GL_COMBINE = 0x8570, GL_COMBINE_RGB = 0x8571, GL_COMBINE_ALPHA = 0x8572, GL_SOURCE0_RGB = 0x8580,
            GL_SOURCE1_RGB = 0x8581, GL_SOURCE2_RGB = 0x8582, GL_SOURCE0_ALPHA = 0x8588, GL_SOURCE1_ALPHA = 0x8589, GL_SOURCE2_ALPHA = 0x858A,
            GL_OPERAND0_RGB = 0x8590, GL_OPERAND1_RGB = 0x8591, GL_OPERAND2_RGB = 0x8592, GL_OPERAND0_ALPHA = 0x8598, GL_OPERAND1_ALPHA = 0x8599,
            GL_OPERAND2_ALPHA = 0x859A, GL_RGB_SCALE = 0x8573, GL_ADD_SIGNED = 0x8574, GL_INTERPOLATE = 0x8575, GL_SUBTRACT = 0x84E7,
            GL_CONSTANT = 0x8576, GL_PRIMARY_COLOR = 0x8577, GL_PREVIOUS = 0x8578, GL_DOT3_RGB = 0x86AE, GL_DOT3_RGBA = 0x86AF;

    public static void glActiveTexture(int texture) {
        GlStateManager.setActiveTexture(texture);
    }

    /** the unit {@link GL11#glTexCoordPointer} / GL_TEXTURE_COORD_ARRAY apply to (only unit 0's array is drawn) */
    public static void glClientActiveTexture(int texture) {
        OpenGlHelper.setClientActiveTexture(texture);
    }

    public static void glMultiTexCoord2f(int target, float s, float t) {
        if (target == OpenGlHelper.defaultTexUnit) {
            GL11.glTexCoord2f(s, t);
        } else {
            OpenGlHelper.setLightmapTextureCoords(target, s, t);
        }
    }

    public static void glMultiTexCoord4f(int target, float s, float t, float r, float q) {
        if (target == OpenGlHelper.defaultTexUnit) {
            GL11.glTexCoord4f(s, t, r, q);
        } else if (q != 0.0F) {
            OpenGlHelper.setLightmapTextureCoords(target, s / q, t / q);
        }
    }

    public static void glMultiTexCoord1f(int target, float s) {
        glMultiTexCoord2f(target, s, 0.0F);
    }

    public static void glMultiTexCoord3f(int target, float s, float t, float r) {
        glMultiTexCoord2f(target, s, t);
    }

    public static void glMultiTexCoord2d(int target, double s, double t) {
        glMultiTexCoord2f(target, (float) s, (float) t);
    }
}
