package tw.com.c_trec.rtmr.ngtlib.renderer;

import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.GLObject;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * port addition (pack manager): display lists compiled for the model geometry of model sets (Parts, NGTO / NGTZ
 * models), by the {@code ModelPackManager#generation} of the load that built those sets. When a pack reload replaced a
 * generation, its lists are deleted ({@link #retireUpTo}) so that repeated reloads do not keep the old geometry
 * (LegacyGL lists hold VertexBuffers). Without a reload nothing is ever deleted here.
 * Lists that render scripts create themselves are not tracked (they go with the script's engine only when the engine
 * is collected; LegacyGL keeps them, as GLHelper#deleteGLList never freed lists in 1.12 either).
 */
@Environment(EnvType.CLIENT)
public final class PackGLTracker {
    private static final Map<Integer, List<GLObject>> LISTS = new TreeMap<>();

    private PackGLTracker() {
    }

    public static synchronized void track(int generation, GLObject list) {
        if (generation < 0 || list == null) return;
        LISTS.computeIfAbsent(generation, k -> new ArrayList<>()).add(list);
    }

    /** render thread: deletes the lists of every generation up to {@code generation}; returns the number deleted */
    public static int retireUpTo(int generation) {
        List<GLObject> retired = new ArrayList<>();
        synchronized (PackGLTracker.class) {
            Iterator<Map.Entry<Integer, List<GLObject>>> it = LISTS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, List<GLObject>> e = it.next();
                if (e.getKey() <= generation) {
                    retired.addAll(e.getValue());
                    it.remove();
                }
            }
        }
        int deleted = 0;
        for (GLObject list : retired) {
            if (list.value > 0 && GL11.glIsList(list.value)) {
                GL11.glDeleteLists(list.value, 1);
                ++deleted;
            }
            list.setDelFlag(true);
        }
        GLHelper.forget(retired);
        return deleted;
    }

    public static synchronized int trackedCount() {
        int n = 0;
        for (List<GLObject> l : LISTS.values()) n += l.size();
        return n;
    }
}
