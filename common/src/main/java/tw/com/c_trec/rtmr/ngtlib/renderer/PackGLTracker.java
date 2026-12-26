package tw.com.c_trec.rtmr.ngtlib.renderer;

import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.GLObject;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * display lists compiled for the model geometry of model sets (Parts, NGTO / NGTZ
 * models), by the {@code ModelPackManager#generation} of the load that built those sets. When a pack reload replaced a
 * generation, its lists are deleted ({@link #retireUpTo}) so that repeated reloads do not keep the old geometry
 * (LegacyGL lists hold VertexBuffers). The lists of a model that is garbage collected (an unloaded model set, IdleModelUnload)
 * are deleted by {@link #freeCollected}.
 * Lists that render scripts create themselves are not tracked (they go with the script's engine only when the engine
 * is collected; LegacyGL keeps them, as GLHelper#deleteGLList never freed lists in 1.12 either).
 */
@Environment(EnvType.CLIENT)
public final class PackGLTracker {
    private static final Map<Integer, Set<Tracked>> LISTS = new TreeMap<>();
    private static final ReferenceQueue<Object> COLLECTED = new ReferenceQueue<>();

    /** a list and the object that draws it (which the list does not refer to) */
    private static final class Tracked extends WeakReference<Object> {
        final int generation;
        final GLObject list;

        Tracked(int generation, Object owner, GLObject list) {
            super(owner, COLLECTED);
            this.generation = generation;
            this.list = list;
        }
    }

    private PackGLTracker() {
    }

    /** {@code owner} is the only object that calls {@code list} */
    public static synchronized void track(int generation, Object owner, GLObject list) {
        if (generation < 0 || list == null) return;
        LISTS.computeIfAbsent(generation, k -> new HashSet<>()).add(new Tracked(generation, owner, list));
    }

    /** render thread, outside a list: deletes the lists whose owner was garbage collected */
    public static void freeCollected() {
        List<GLObject> gone = null;
        Tracked t;
        while ((t = (Tracked) COLLECTED.poll()) != null) {
            synchronized (PackGLTracker.class) {
                Set<Tracked> lists = LISTS.get(t.generation);
                if (lists == null || !lists.remove(t)) continue; // its generation was retired
            }
            if (gone == null) gone = new ArrayList<>();
            gone.add(t.list);
        }
        if (gone != null) delete(gone);
    }

    /** render thread: deletes the lists of every generation up to {@code generation}; returns the number deleted */
    public static int retireUpTo(int generation) {
        List<GLObject> retired = new ArrayList<>();
        synchronized (PackGLTracker.class) {
            Iterator<Map.Entry<Integer, Set<Tracked>>> it = LISTS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, Set<Tracked>> e = it.next();
                if (e.getKey() <= generation) {
                    for (Tracked t : e.getValue()) retired.add(t.list);
                    it.remove();
                }
            }
        }
        return delete(retired);
    }

    private static int delete(List<GLObject> lists) {
        int deleted = 0;
        for (GLObject list : lists) {
            if (list.value > 0 && GL11.glIsList(list.value)) {
                GL11.glDeleteLists(list.value, 1);
                ++deleted;
            }
            list.setDelFlag(true);
        }
        GLHelper.forget(lists);
        return deleted;
    }

    public static synchronized int trackedCount() {
        int n = 0;
        for (Set<Tracked> l : LISTS.values()) n += l.size();
        return n;
    }
}
