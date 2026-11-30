/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.modelpack.model;

import jp.ngt.ngtlib.renderer.model.MCModel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.HashMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
public class RTMClassModels {
    private static final Map<String, MCModel> MODELS = new HashMap<String, MCModel>();

    private static void init() {
        MODELS.put("ModelBogie.class", new ModelBogie());
        MODELS.put("ModelContainer_BigChest.class", new ModelContainer_BigChest());
        MODELS.put("ModelTrain_kiha600.class", new ModelTrain_kiha600());
        MODELS.put("ModelTrain_Minecart.class", new ModelTrain_Minecart());
    }

    // port: synchronized, the client constructs the model sets on fixRTM's thread pool (lazy init + HashMap race)
    public static synchronized MCModel getModel(String key) {
        if (MODELS.isEmpty()) {
            init();
        }
        return MODELS.get(key);
    }
}
