package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * LWJGL2 {@code org.lwjgl.util.glu.Project} / {@code GLU} subset on the legacy matrix stacks ({@link LegacyGL}).
 * Same matrices as LWJGL2's implementation.
 */
@Environment(EnvType.CLIENT)
public final class Project {
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

    private Project() {
    }

    public static void gluPerspective(float fovy, float aspect, float zNear, float zFar) {
        float radians = fovy / 2.0F * (float) Math.PI / 180.0F;
        float deltaZ = zFar - zNear;
        float sine = (float) Math.sin(radians);
        if (deltaZ == 0.0F || sine == 0.0F || aspect == 0.0F) {
            return;
        }
        float cotangent = (float) Math.cos(radians) / sine;
        float[] m = new float[16];
        m[0] = cotangent / aspect;
        m[5] = cotangent;
        m[10] = -(zFar + zNear) / deltaZ;
        m[11] = -1.0F;
        m[14] = -2.0F * zNear * zFar / deltaZ;
        m[15] = 0.0F;
        mult(m);
    }

    public static void gluPickMatrix(float x, float y, float deltaX, float deltaY, IntBuffer viewport) {
        if (deltaX <= 0.0F || deltaY <= 0.0F) {
            return;
        }
        int p = viewport.position();
        GL11.glTranslatef((viewport.get(p + 2) - 2.0F * (x - viewport.get(p))) / deltaX,
                (viewport.get(p + 3) - 2.0F * (y - viewport.get(p + 1))) / deltaY, 0.0F);
        GL11.glScalef(viewport.get(p + 2) / deltaX, viewport.get(p + 3) / deltaY, 1.0F);
    }

    public static void gluLookAt(float eyex, float eyey, float eyez, float centerx, float centery, float centerz,
                                 float upx, float upy, float upz) {
        float fx = centerx - eyex, fy = centery - eyey, fz = centerz - eyez;
        float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= fl;
        fy /= fl;
        fz /= fl;
        float sx = fy * upz - fz * upy, sy = fz * upx - fx * upz, sz = fx * upy - fy * upx;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        sx /= sl;
        sy /= sl;
        sz /= sl;
        float ux = sy * fz - sz * fy, uy = sz * fx - sx * fz, uz = sx * fy - sy * fx;
        float[] m = new float[16];
        m[0] = sx;
        m[4] = sy;
        m[8] = sz;
        m[1] = ux;
        m[5] = uy;
        m[9] = uz;
        m[2] = -fx;
        m[6] = -fy;
        m[10] = -fz;
        m[15] = 1.0F;
        mult(m);
        GL11.glTranslatef(-eyex, -eyey, -eyez);
    }

    private static void mult(float[] m) {
        MATRIX.clear();
        MATRIX.put(m);
        MATRIX.flip();
        LegacyGL.multMatrix(MATRIX);
    }
}
