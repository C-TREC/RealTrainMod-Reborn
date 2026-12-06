package tw.com.c_trec.rtmr.render.gpu;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL43C;

/** draw calls from the bound vertex array with the bound program (QUADS draw as triangles through an index buffer) */
@Environment(EnvType.CLIENT)
public final class GpuDraw {
    private GpuDraw() {
    }

    /** {@code count} vertices from {@code first}, no indices */
    public static void arrays(VertexFormat.Mode mode, int first, int count) {
        GL11C.glDrawArrays(mode.asGLMode, first, count);
    }

    /** {@code indexCount} indices of the bound index buffer from byte {@code offset} */
    public static void elements(VertexFormat.Mode mode, int indexCount, VertexFormat.IndexType type, long offset) {
        GL11C.glDrawElements(mode.asGLMode, indexCount, type.asGLType, offset);
    }

    /** as {@link #elements}, every index plus {@code baseVertex} */
    public static void elementsBaseVertex(VertexFormat.Mode mode, int indexCount, VertexFormat.IndexType type, long offset, int baseVertex) {
        GL32C.glDrawElementsBaseVertex(mode.asGLMode, indexCount, type.asGLType, offset, baseVertex);
    }

    // ---- the legacy layer's batched draws. mode / index type are the codes Mojang's VertexFormat.Mode#asGLMode /
    // IndexType#asGLType give (kept as ints in the batch records)

    /** {@code drawCount} indexed draws whose commands (20 bytes each, {@code stride}) are in the bound indirect buffer from {@code offset} */
    public static void multiElementsIndirect(int mode, int indexType, long offset, int drawCount, int stride) {
        GL43C.glMultiDrawElementsIndirect(mode, indexType, offset, drawCount, stride);
    }

    /** {@code drawCount} non-indexed draws whose commands (16 bytes each, {@code stride}) are in the bound indirect buffer from {@code offset} */
    public static void multiArraysIndirect(int mode, long offset, int drawCount, int stride) {
        GL43C.glMultiDrawArraysIndirect(mode, offset, drawCount, stride);
    }

    /** {@link #elementsBaseVertex} {@code instances} times (gl_InstanceID 0..) */
    public static void elementsInstancedBaseVertex(int mode, int indexCount, int indexType, long offset, int instances, int baseVertex) {
        GL32C.glDrawElementsInstancedBaseVertex(mode, indexCount, indexType, offset, instances, baseVertex);
    }

    /** {@link #arrays} {@code instances} times (gl_InstanceID 0..) */
    public static void arraysInstanced(int mode, int first, int count, int instances) {
        GL31C.glDrawArraysInstanced(mode, first, count, instances);
    }

    /** {@code drawCount} indexed draws in one call: index counts, index byte offsets and base vertices at the native addresses given */
    public static void multiElementsBaseVertex(int mode, long countsAddress, int indexType, long offsetsAddress, int drawCount, long baseVerticesAddress) {
        GL32C.nglMultiDrawElementsBaseVertex(mode, countsAddress, indexType, offsetsAddress, drawCount, baseVerticesAddress);
    }

    /** {@code drawCount} non-indexed draws in one call: first vertices and counts at the native addresses given */
    public static void multiArrays(int mode, long firstsAddress, long countsAddress, int drawCount) {
        GL14C.nglMultiDrawArrays(mode, firstsAddress, countsAddress, drawCount);
    }
}
