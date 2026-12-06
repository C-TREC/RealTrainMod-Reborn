package tw.com.c_trec.rtmr.render.gpu;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.Arrays;

/** checks of driver behaviour the specification promises but drivers may get wrong (run once, on the render thread) */
@Environment(EnvType.CLIENT)
public final class GpuProbes {
    private GpuProbes() {
    }

    /**
     * gl_VertexID must include the first vertex of each draw of glMultiDrawArrays and the base vertex of each draw of
     * glMultiDrawElementsBaseVertex (as the GL spec says; the multi draw fallback of LegacyGL.Batch finds its records by
     * it): checked with transform feedback of four points. Throws IllegalStateException when it does not hold. GL state
     * it touches is put back.
     */
    public static void multiDrawVertexId() {
        int prevProgram = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
        int prevVao = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
        int prevArray = GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
        int prevTf = GL11C.glGetInteger(GL30C.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING);
        int vs = 0, fs = 0, p = 0, vao = 0, vbo = 0, ebo = 0, tfb = 0;
        boolean feedback = false;
        try {
            vs = compile(GL20C.GL_VERTEX_SHADER, "#version 150\nin vec4 Pad;\nflat out int legacyVid;\nvoid main() {\n"
                    + "    legacyVid = gl_VertexID;\n    gl_Position = Pad;\n}\n");
            fs = compile(GL20C.GL_FRAGMENT_SHADER, "#version 150\nout vec4 fragColor;\nvoid main() {\n    fragColor = vec4(1.0);\n}\n");
            p = GL20C.glCreateProgram();
            GL20C.glAttachShader(p, vs);
            GL20C.glAttachShader(p, fs);
            GL20C.glBindAttribLocation(p, 0, "Pad");
            GL30C.glTransformFeedbackVaryings(p, "legacyVid", GL30C.GL_INTERLEAVED_ATTRIBS);
            GL20C.glLinkProgram(p);
            if (GL20C.glGetProgrami(p, GL20C.GL_LINK_STATUS) == GL11C.GL_FALSE) {
                throw new IllegalStateException("gl_VertexID check: link: " + GL20C.glGetProgramInfoLog(p));
            }
            // a vertex array with attribute 0 enabled (16 vertices) and the element indices 0, 1
            vao = GL30C.glGenVertexArrays();
            GL30C.glBindVertexArray(vao);
            vbo = GL15C.glGenBuffers();
            GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, new float[16 * 4], GL15C.GL_STATIC_DRAW);
            GL20C.glEnableVertexAttribArray(0);
            GL20C.glVertexAttribPointer(0, 4, GL11C.GL_FLOAT, false, 16, 0L);
            ebo = GL15C.glGenBuffers();
            GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL15C.glBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, new int[]{0, 1}, GL15C.GL_STATIC_DRAW);
            tfb = GL15C.glGenBuffers();
            GL15C.glBindBuffer(GL30C.GL_TRANSFORM_FEEDBACK_BUFFER, tfb);
            GL15C.glBufferData(GL30C.GL_TRANSFORM_FEEDBACK_BUFFER, 16L, GL15C.GL_STREAM_READ);
            GL30C.glBindBufferBase(GL30C.GL_TRANSFORM_FEEDBACK_BUFFER, 0, tfb);
            GL20C.glUseProgram(p);
            GL11C.glEnable(GL30C.GL_RASTERIZER_DISCARD);
            GL30C.glBeginTransformFeedback(GL11C.GL_POINTS);
            feedback = true;
            try (MemoryStack st = MemoryStack.stackPush()) {
                IntBuffer cnt = st.ints(1, 1);
                // vertices 3 and 7; then index 0 + base 5 and index 1 + base 9
                GL14C.glMultiDrawArrays(GL11C.GL_POINTS, st.ints(3, 7), cnt);
                GL32C.glMultiDrawElementsBaseVertex(GL11C.GL_POINTS, cnt, GL11C.GL_UNSIGNED_INT, st.pointers(0L, 4L), st.ints(5, 9));
            }
            GL30C.glEndTransformFeedback();
            feedback = false;
            int[] got = new int[4];
            GL15C.glGetBufferSubData(GL30C.GL_TRANSFORM_FEEDBACK_BUFFER, 0L, got);
            if (!Arrays.equals(got, new int[]{3, 7, 5, 10})) {
                throw new IllegalStateException("gl_VertexID of multi draws is " + Arrays.toString(got) + ", expected [3, 7, 5, 10]");
            }
        } finally {
            if (feedback) GL30C.glEndTransformFeedback();
            GL11C.glDisable(GL30C.GL_RASTERIZER_DISCARD);
            GL20C.glUseProgram(prevProgram);
            GL30C.glBindVertexArray(prevVao);
            GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, prevArray);
            GL30C.glBindBufferBase(GL30C.GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
            GL15C.glBindBuffer(GL30C.GL_TRANSFORM_FEEDBACK_BUFFER, prevTf);
            if (tfb != 0) GL15C.glDeleteBuffers(tfb);
            if (ebo != 0) GL15C.glDeleteBuffers(ebo);
            if (vbo != 0) GL15C.glDeleteBuffers(vbo);
            if (vao != 0) GL30C.glDeleteVertexArrays(vao);
            if (p != 0) GL20C.glDeleteProgram(p);
            if (vs != 0) GL20C.glDeleteShader(vs);
            if (fs != 0) GL20C.glDeleteShader(fs);
        }
    }

    private static int compile(int stage, String src) {
        try {
            return GpuPrograms.compile(stage, src);
        } catch (GpuPrograms.CompileException e) {
            throw new IllegalStateException("compile: " + e.getMessage());
        }
    }
}
