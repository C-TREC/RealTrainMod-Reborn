package tw.com.c_trec.rtmr.render.gpu;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;

/** what the driver offers the legacy layer's batched draw paths (LegacyGL.Batch) */
@Environment(EnvType.CLIENT)
public final class GpuCaps {
    private GpuCaps() {
    }

    /**
     * @param multiDrawIndirect  multi draw indirect (arrays + elements)
     * @param separatePrograms   uniforms of a program not in use (separate shader objects)
     * @param drawParameters     the draw index in the vertex shader (ARB_shader_draw_parameters)
     * @param uniformRange       a range of a buffer as uniform block
     * @param instanced          instanced draws (arrays + elements with base vertex)
     * @param uniformBlocks      uniform block index / binding
     * @param multiDraw          multi draws with per-draw first vertex / base vertex (no indirect buffer)
     * @param transformFeedback  transform feedback (the gl_VertexID check, {@link GpuProbes})
     */
    public record Batch(boolean multiDrawIndirect, boolean separatePrograms, boolean drawParameters, boolean uniformRange,
                        boolean instanced, boolean uniformBlocks, boolean multiDraw, boolean transformFeedback) {
    }

    public static Batch batch() {
        GLCapabilities caps = GL.getCapabilities();
        // Minecraft asks for a 3.2 core context (drivers keep GL_VERSION at 3.2): the newer functions come as
        // extensions of that context; the function pointers must be there too
        boolean mdi = (caps.OpenGL43 || (caps.GL_ARB_multi_draw_indirect && caps.GL_ARB_draw_indirect))
                && caps.glMultiDrawArraysIndirect != 0L && caps.glMultiDrawElementsIndirect != 0L;
        boolean sso = (caps.OpenGL41 || caps.GL_ARB_separate_shader_objects) && caps.glProgramUniform1iv != 0L
                && caps.glProgramUniformMatrix4fv != 0L;
        boolean range = caps.glBindBufferRange != 0L;
        // uniform buffers / instanced draws (3.1) and base vertex (3.2) are core in the 3.2 context
        boolean inst = caps.glDrawArraysInstanced != 0L && caps.glDrawElementsInstancedBaseVertex != 0L;
        boolean blocks = caps.glGetUniformBlockIndex != 0L && caps.glUniformBlockBinding != 0L;
        // glMultiDrawArrays (1.4) / glMultiDrawElementsBaseVertex (3.2); transform feedback (3.0)
        boolean md = caps.glMultiDrawArrays != 0L && caps.glMultiDrawElementsBaseVertex != 0L;
        boolean tf = caps.glTransformFeedbackVaryings != 0L && caps.glBeginTransformFeedback != 0L;
        return new Batch(mdi, sso, caps.GL_ARB_shader_draw_parameters, range, inst, blocks, md, tf);
    }
}
