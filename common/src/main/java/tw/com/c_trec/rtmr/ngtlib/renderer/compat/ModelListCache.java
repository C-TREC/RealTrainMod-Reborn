package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.PolygonModel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.PackedGeometry;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * port (perf, RenderPerf.modelcache): PolygonModel#renderAll drawn outside a display list (immediate: wires draw their
 * model once per section every frame, RenderElectricalWiring / WirePartsRenderer#renderWireStraight; 1.12 too) is
 * recorded into a display list the first time and replayed after that. The tessellator output of the model is the same
 * every time (NGTTessellator#startDrawing resets its color / brightness / normal state; every vertex of a packed group
 * has its own normal, so nothing depends on the GL current normal), and LegacyGL replays a list draw with the state of
 * the moment exactly as an immediate draw (texture, color, lightmap, matrices, shade model, the current normal
 * afterwards). Not while a list is being compiled (the draws stay inline in that list, as before), not in GL_SELECT
 * picking, only for models whose groups are all packed (PackedGeometry). The lists of a model are deleted after the
 * model is garbage collected (pack reload).
 */
@Environment(EnvType.CLIENT)
public final class ModelListCache {
    private static final Map<PolygonModel, Lists> MAP = new WeakHashMap<>();
    private static final ReferenceQueue<PolygonModel> QUEUE = new ReferenceQueue<>();
    private static final Set<Ref> REFS = new HashSet<>();
    /** list compilations / replays (statistics) */
    public static long COMPILED, REPLAYED;

    private static final class Lists {
        int flat, smooth;
        /** some group is not packed: never cached */
        boolean refused;
    }

    private static final class Ref extends WeakReference<PolygonModel> {
        final Lists lists;

        Ref(PolygonModel model, Lists lists) {
            super(model, QUEUE);
            this.lists = lists;
        }
    }

    private ModelListCache() {
    }

    /**
     * renderAll's tessellation and draw (between the shade model calls) from the model's list
     *
     * @return false when the caller has to tessellate and draw directly
     */
    public static boolean render(PolygonModel model, boolean smoothing) {
        if (!RenderPerf.modelcache || LegacyGL.isRecording() || LegacyGL.isSelectMode() || !RenderSystem.isOnRenderThread()) {
            return false;
        }
        purge();
        Lists lists = MAP.get(model);
        if (lists == null) {
            lists = new Lists();
            for (GroupObject g : model.groupObjects) {
                if (g != null && !(g.faces instanceof PackedGeometry.FaceList)) {
                    lists.refused = true;
                    break;
                }
            }
            MAP.put(model, lists);
            REFS.add(new Ref(model, lists));
        }
        if (lists.refused) {
            return false;
        }
        int id = smoothing ? lists.smooth : lists.flat;
        if (id == 0) {
            id = LegacyGL.genLists(1);
            LegacyGL.newList(id, GL11.GL_COMPILE);
            try {
                model.tessellateAndDraw(smoothing);
            } finally {
                LegacyGL.endList();
            }
            if (smoothing) {
                lists.smooth = id;
            } else {
                lists.flat = id;
            }
            ++COMPILED;
        }
        LegacyGL.callList(id);
        ++REPLAYED;
        return true;
    }

    /** deletes every list (render thread): compiled again on the next render of each model (mesh format change) */
    public static void clear() {
        for (Ref r : REFS) {
            if (r.lists.flat != 0) LegacyGL.deleteLists(r.lists.flat, 1);
            if (r.lists.smooth != 0) LegacyGL.deleteLists(r.lists.smooth, 1);
            r.lists.flat = 0;
            r.lists.smooth = 0;
        }
    }

    /** deletes the lists of collected models (render thread) */
    private static void purge() {
        Ref r;
        while ((r = (Ref) QUEUE.poll()) != null) {
            REFS.remove(r);
            if (r.lists.flat != 0) LegacyGL.deleteLists(r.lists.flat, 1);
            if (r.lists.smooth != 0) LegacyGL.deleteLists(r.lists.smooth, 1);
        }
    }
}
