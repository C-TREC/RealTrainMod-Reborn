package tw.com.c_trec.rtmr.api.model;

import jp.ngt.ngtlib.renderer.model.IModelNGT;
import jp.ngt.rtm.render.PartsRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModel;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModelTextures;

/**
 * Script access to Blockbench (.bbmodel) models. In a pack script:
 * <pre>
 * var BB = Packages.tw.com.c_trec.rtmr.api.model.BBModels;
 * var p = BB.pivot(renderer, "door_L"); // [x, y, z] in model coordinates (blocks), or null
 * </pre>
 * Never throws: a model that is not a .bbmodel, or a group name it does not have, gives null and one log line.
 */
@Environment(EnvType.CLIENT)
public final class BBModels {
    private BBModels() {
    }

    /** the pivot (origin) of the Blockbench group in the renderer's model, as the model is drawn; null if none */
    public static float[] pivot(PartsRenderer<?, ?> renderer, String group) {
        IModelNGT model = renderer == null || renderer.modelObj == null ? null : renderer.modelObj.model;
        return pivot(model, group, renderer == null ? "?" : renderer.getModelName());
    }

    /** the pivot of the Blockbench group in the model; null if the model is no .bbmodel or has no such group */
    public static float[] pivot(IModelNGT model, String group) {
        return pivot(model, group, model instanceof BBModel bb ? bb.fileName : String.valueOf(model));
    }

    /** whether the renderer draws a Blockbench model */
    public static boolean isBBModel(PartsRenderer<?, ?> renderer) {
        return renderer != null && renderer.modelObj != null && renderer.modelObj.model instanceof BBModel;
    }

    private static float[] pivot(IModelNGT model, String group, String name) {
        if (!(model instanceof BBModel bb)) {
            BBModelTextures.warn("BBModels.pivot(\"" + group + "\"): " + name + " is not a .bbmodel");
            return null;
        }
        float[] p = bb.getPivot(group);
        if (p == null) {
            BBModelTextures.warn("BBModels.pivot: " + bb.fileName + " has no group \"" + group + "\" (groups: " + bb.getPivotNames() + ")");
        }
        return p;
    }
}
