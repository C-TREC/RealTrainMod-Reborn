package tw.com.c_trec.rtmr.render.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

import java.nio.FloatBuffer;

/** RTMR's own render targets (Mojang's RenderTarget for the main one) */
@Environment(EnvType.CLIENT)
public final class GpuFramebuffers {
    private GpuFramebuffers() {
    }

    public static int create() {
        return GlStateManager.glGenFramebuffers();
    }

    /** draws (and reads) then go to {@code fbo} */
    public static void bind(int fbo) {
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fbo);
    }

    /** level 0 of 2D texture {@code texture} as the colour target of the bound framebuffer */
    public static void attachColor(int texture) {
        GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, texture, 0);
    }

    /** reads the depth of the bound framebuffer ({@code width} x {@code height} from 0, 0) as floats 0..1 into {@code dst} (waits for the GPU) */
    public static void readDepth(int width, int height, FloatBuffer dst) {
        GL11C.glReadPixels(0, 0, width, height, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, dst);
    }
}
