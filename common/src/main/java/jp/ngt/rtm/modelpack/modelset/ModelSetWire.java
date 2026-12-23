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

package jp.ngt.rtm.modelpack.modelset;

import jp.ngt.ngtlib.util.NGTUtilClient;
import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.WireConfig;
import jp.ngt.rtm.render.ModelObject;
import jp.ngt.rtm.render.PartsRenderer;
import jp.ngt.rtm.render.WirePartsRenderer;
import net.minecraft.client.Minecraft;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

public class ModelSetWire extends ModelSetBase<WireConfig> {
    public ModelSetWire() {
        super();
    }

    public ModelSetWire(WireConfig cfg) {
        super(cfg);
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void constructOnClient() {
        super.constructOnClient();

        if (this.isDummy()) {
            this.modelObj = ModelObject.getDummy();
            this.buttonTexture = PackPaths.toMinecraftTexture(ModelPackManager.INSTANCE.getResource("textures/container/button_19g_JRF_0.png"));
        } else {
            WireConfig cfg = this.getConfig();
            PartsRenderer renderer = null;
            if (cfg.model.rendererPath == null || cfg.model.rendererPath.isEmpty()) {
                renderer = new WirePartsRenderer(false);
            }
            this.modelObj = new ModelObject(cfg.model, this, renderer);
            this.buttonTexture = PackPaths.toMinecraftTexture(ModelPackManager.INSTANCE.getResource(cfg.buttonTexture));
        }
    }

    @Override
    public WireConfig getDummyConfig() {
        return WireConfig.getDummy();
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void renderModelInGui(Minecraft par1) {
        ModelObject mo = this.modelObj;
        NGTUtilClient.bindTexture(mo.textures[0].material.texture);
        mo.model.renderAll(false);
    }
}