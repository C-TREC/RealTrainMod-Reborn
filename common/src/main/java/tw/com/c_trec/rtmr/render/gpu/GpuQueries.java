package tw.com.c_trec.rtmr.render.gpu;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/** GPU timer queries (measurement only) */
@Environment(EnvType.CLIENT)
public final class GpuQueries {
    private GpuQueries() {
    }

    /** fills {@code ids} with new query names */
    public static void create(int[] ids) {
        GL15C.glGenQueries(ids);
    }

    /** records the GPU time when the commands before it have run */
    public static void timestamp(int id) {
        GL33C.glQueryCounter(id, GL33C.GL_TIMESTAMP);
    }

    /** the recorded GPU time in nanoseconds (waits for it) */
    public static long result(int id) {
        return GL33C.glGetQueryObjecti64(id, GL15C.GL_QUERY_RESULT);
    }
}
