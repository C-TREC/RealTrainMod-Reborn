package tw.com.c_trec.rtmr.render.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

/** vertex array objects (attribute layout + the buffers it reads); the layout itself is set by Mojang's VertexFormat */
@Environment(EnvType.CLIENT)
public final class GpuVertexArrays {
    private GpuVertexArrays() {
    }

    public static int create() {
        return GlStateManager._glGenVertexArrays();
    }

    public static void delete(int vao) {
        GlStateManager._glDeleteVertexArrays(vao);
    }

    public static void bind(int vao) {
        GlStateManager._glBindVertexArray(vao);
    }

    /** attribute {@code index} of the bound vertex array: {@code size} floats at {@code offset} of every {@code stride} bytes of the bound vertex buffer, on */
    public static void floatAttribute(int index, int size, int stride, long offset) {
        GL20C.glEnableVertexAttribArray(index);
        GL20C.glVertexAttribPointer(index, size, GL11C.GL_FLOAT, false, stride, offset);
    }

    /** attribute {@code index} of the bound vertex array read from its buffer again (direct) */
    public static void enableAttribute(int index) {
        GL20C.glEnableVertexAttribArray(index);
    }

    /** attribute {@code index} of the bound vertex array not read from its buffer: every vertex gets the constant value (direct) */
    public static void disableAttribute(int index) {
        GL20C.glDisableVertexAttribArray(index);
    }

    /** the constant value of integer attribute {@code index} (ivec2) while it is not read from the buffer (direct) */
    public static void constantInt2(int index, int x, int y) {
        GL30C.glVertexAttribI2i(index, x, y);
    }
}
