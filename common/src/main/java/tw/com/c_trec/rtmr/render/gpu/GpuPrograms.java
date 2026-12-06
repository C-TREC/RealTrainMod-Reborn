package tw.com.c_trec.rtmr.render.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL41C;

import java.nio.FloatBuffer;

/**
 * RTMR's own shader programs (GLSL vertex + fragment source) and their uniforms. Uniform locations are the backend's
 * handles for a named uniform of a program (-1 = not in the program; setting it does nothing).
 */
@Environment(EnvType.CLIENT)
public final class GpuPrograms {
    private GpuPrograms() {
    }

    /** a shader stage that did not compile (message: the compiler's log) */
    public static final class CompileException extends Exception {
        public CompileException(String log) {
            super(log);
        }
    }

    /** a program that did not link (message: the linker's log) */
    public static final class LinkException extends Exception {
        public LinkException(String log) {
            super(log);
        }
    }

    public static final int VERTEX = GL20C.GL_VERTEX_SHADER, FRAGMENT = GL20C.GL_FRAGMENT_SHADER;

    /** compiles one stage ({@link #VERTEX} / {@link #FRAGMENT}); on failure the shader is deleted */
    public static int compile(int stage, String source) throws CompileException {
        int s = GL20C.glCreateShader(stage);
        GL20C.glShaderSource(s, source);
        GL20C.glCompileShader(s);
        if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == GL11C.GL_FALSE) {
            String log = GL20C.glGetShaderInfoLog(s);
            GL20C.glDeleteShader(s);
            throw new CompileException(log);
        }
        return s;
    }

    /**
     * links a program of compiled {@code vertex} and {@code fragment}, attribute i named {@code attributes[i]};
     * {@code deleteShaders}: the stages are deleted after linking (they stay attached until the program goes). On a
     * link failure the program is deleted when {@code deleteOnFailure}.
     */
    public static int link(int vertex, int fragment, String[] attributes, boolean deleteShaders, boolean deleteOnFailure) throws LinkException {
        int[] at = new int[attributes.length];
        for (int i = 0; i < at.length; ++i) at[i] = i;
        return link(vertex, fragment, attributes, at, deleteShaders, deleteOnFailure);
    }

    /** as {@link #link(int, int, String[], boolean, boolean)}, attribute {@code attributes[i]} at {@code locations[i]} (< 0: left to the linker) */
    public static int link(int vertex, int fragment, String[] attributes, int[] locations, boolean deleteShaders, boolean deleteOnFailure) throws LinkException {
        int p = GL20C.glCreateProgram();
        GL20C.glAttachShader(p, vertex);
        GL20C.glAttachShader(p, fragment);
        for (int i = 0; i < attributes.length; ++i) if (locations[i] >= 0) GL20C.glBindAttribLocation(p, locations[i], attributes[i]);
        GL20C.glLinkProgram(p);
        if (deleteShaders) {
            GL20C.glDeleteShader(vertex);
            GL20C.glDeleteShader(fragment);
        }
        if (GL20C.glGetProgrami(p, GL20C.GL_LINK_STATUS) == GL11C.GL_FALSE) {
            String log = GL20C.glGetProgramInfoLog(p);
            if (deleteOnFailure) GL20C.glDeleteProgram(p);
            throw new LinkException(log);
        }
        return p;
    }

    public static void delete(int program) {
        GL20C.glDeleteProgram(program);
    }

    /** a compiled stage no longer needed (one that is attached stays until its program goes) */
    public static void deleteShader(int shader) {
        GL20C.glDeleteShader(shader);
    }

    /** the program the draws then use (0: none) */
    public static void use(int program) {
        GlStateManager._glUseProgram(program);
    }

    public static int location(int program, String name) {
        return GL20C.glGetUniformLocation(program, name);
    }

    // uniforms of the program in use
    public static void set1i(int location, int v) {
        GL20C.glUniform1i(location, v);
    }

    public static void set1f(int location, float v) {
        GL20C.glUniform1f(location, v);
    }

    public static void set4f(int location, float x, float y, float z, float w) {
        GL20C.glUniform4f(location, x, y, z, w);
    }

    /** float array uniform from {@code v}'s remaining elements */
    public static void set1fv(int location, FloatBuffer v) {
        GL20C.glUniform1fv(location, v);
    }

    /** vec3 array uniform */
    public static void set3fv(int location, FloatBuffer v) {
        GL20C.glUniform3fv(location, v);
    }

    /** vec4 array uniform */
    public static void set4fv(int location, FloatBuffer v) {
        GL20C.glUniform4fv(location, v);
    }

    /** mat4 uniform, column major */
    public static void setMatrix4(int location, FloatBuffer m) {
        GL20C.glUniformMatrix4fv(location, false, m);
    }

    /** makes {@code program} current directly (not through Mojang's GlStateManager: no RTMR batch flush) */
    public static void useDirect(int program) {
        GL20C.glUseProgram(program);
    }

    /** the location the linker gave attribute {@code name} of {@code program}, -1 = none */
    public static int attributeLocation(int program, String name) {
        return GL20C.glGetAttribLocation(program, name);
    }

    /** index of uniform block {@code name} of {@code program}, < 0 = none */
    public static int uniformBlock(int program, String name) {
        return GL31C.glGetUniformBlockIndex(program, name);
    }

    /** uniform block {@code block} of {@code program} reads uniform buffer binding {@code binding} */
    public static void bindUniformBlock(int program, int block, int binding) {
        GL31C.glUniformBlockBinding(program, block, binding);
    }

    // uniforms of a program that need not be in use (separate shader objects)
    public static void set1iOf(int program, int location, int v) {
        GL41C.glProgramUniform1i(program, location, v);
    }

    /** int / ivec2..4 (array) uniform, {@code components} 1..4 */
    public static void setIntsOf(int program, int location, int components, int[] v) {
        switch (components) {
            case 1 -> GL41C.glProgramUniform1iv(program, location, v);
            case 2 -> GL41C.glProgramUniform2iv(program, location, v);
            case 3 -> GL41C.glProgramUniform3iv(program, location, v);
            default -> GL41C.glProgramUniform4iv(program, location, v);
        }
    }

    /** float / vec2..4 (array) uniform, {@code components} 1..4 */
    public static void setFloatsOf(int program, int location, int components, float[] v) {
        switch (components) {
            case 1 -> GL41C.glProgramUniform1fv(program, location, v);
            case 2 -> GL41C.glProgramUniform2fv(program, location, v);
            case 3 -> GL41C.glProgramUniform3fv(program, location, v);
            default -> GL41C.glProgramUniform4fv(program, location, v);
        }
    }

    /** mat2 / mat3 / mat4 uniform ({@code size} 2..4), column major */
    public static void setMatrixOf(int program, int location, int size, float[] v) {
        switch (size) {
            case 2 -> GL41C.glProgramUniformMatrix2fv(program, location, false, v);
            case 3 -> GL41C.glProgramUniformMatrix3fv(program, location, false, v);
            default -> GL41C.glProgramUniformMatrix4fv(program, location, false, v);
        }
    }
}
