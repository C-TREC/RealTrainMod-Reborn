package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.render.gpu.GpuTextures;

/**
 * port (perf, retained renderer P0): glTexParameteri of pack scripts (LegacyGL#texParameter) without binding the texture:
 * direct state access (OpenGL 4.5 / ARB_direct_state_access), and only when the value is not the one LegacyGL last set
 * on that texture. A script that sets the same filter / wrap mode every frame then makes no GL call at all, does not end
 * the Iris program carry and stays recordable (LegacyDrawRecorder keeps the call in its record and repeats it on replay,
 * through here). The values known are forgotten when anything else sets a texture parameter or deletes a texture
 * (GlStateManagerBatchMixin). Without direct state access the old path (bind + parameter) is taken. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class TexParams {
    private TexParams() {
    }

    /** (texture << 32 | pname) -> value LegacyGL set */
    private static final Long2IntOpenHashMap KNOWN = new Long2IntOpenHashMap();
    /** statistics: calls, GL calls made */
    public static long CALLS, SET;

    static {
        KNOWN.defaultReturnValue(Integer.MIN_VALUE);
    }

    /** direct state access available */
    static boolean direct() {
        return GpuTextures.canSetUnbound();
    }

    /** sets {@code pname} of texture {@code tex} to {@code param} unless LegacyGL set that value last */
    static void apply(int tex, int pname, int param) {
        CALLS++;
        long key = ((long) tex << 32) | (pname & 0xFFFFFFFFL);
        if (KNOWN.get(key) == param) return;
        // the pending batched draws come before it (they may sample this texture)
        LegacyGL.flushBatch();
        GpuTextures.parameterOf(tex, pname, param);
        if (KNOWN.size() > 4096) KNOWN.clear();
        KNOWN.put(key, param);
        SET++;
    }

    /** a texture parameter set / a texture deleted by something else (GlStateManager): the known values may be stale */
    public static void forget() {
        if (!KNOWN.isEmpty() && RenderSystem.isOnRenderThread()) KNOWN.clear();
    }
}
