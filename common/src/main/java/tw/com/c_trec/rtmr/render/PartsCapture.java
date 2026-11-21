package tw.com.c_trec.rtmr.render;

import jp.ngt.rtm.render.Parts;
import jp.ngt.rtm.render.PartsRenderer;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import jp.ngt.ngtlib.renderer.model.IModelNGT;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.joml.Matrix4f;

/**
 * Extension point (port, add-ons): while a sink is set, {@link Parts#render} reports each part it is asked to draw with
 * the current model-view matrix and draws nothing. Lets an add-on find out where a model's parts are for given entity
 * values (e.g. which parts move with the pantograph value) without drawing. Render thread only. When no sink is set
 * (always, unless an add-on starts a capture) nothing changes.
 */
@Environment(EnvType.CLIENT)
public final class PartsCapture {
    public interface Sink {
        /**
         * a part the renderer would draw: its object names in the model, the model, the model-view matrix (a copy), the
         * material being drawn (only the faces of that material are drawn) and its texture (null: none)
         */
        void part(Parts parts, IModelNGT model, Matrix4f modelView, int material, net.minecraft.resources.ResourceLocation texture);
    }

    public static Sink sink;

    private PartsCapture() {
    }

    /** starts reporting (render thread); always pair with {@link #stop()} */
    public static void start(Sink s) {
        sink = s;
    }

    public static void stop() {
        sink = null;
    }

    public static boolean isActive() {
        return sink != null;
    }

    public static void report(Parts parts, PartsRenderer<?, ?> renderer) {
        int mat = renderer.currentMatId;
        net.minecraft.resources.ResourceLocation tex = null;
        for (jp.ngt.ngtlib.renderer.model.TextureSet t : renderer.modelObj.textures) {
            if (t.material.id == mat) {
                tex = t.material.texture;
                break;
            }
        }
        sink.part(parts, renderer.modelObj.model, new Matrix4f(LegacyGL.modelView()), mat, tex);
    }
}
