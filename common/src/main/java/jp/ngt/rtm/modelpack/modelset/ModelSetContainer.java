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

import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.ContainerConfig;
import jp.ngt.rtm.render.ModelObject;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

public class ModelSetContainer extends ModelSetBase<ContainerConfig> {
    public ModelSetContainer() {
        super();
    }

    public ModelSetContainer(ContainerConfig par1) {
        super(par1);
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void constructOnClient() {
        super.constructOnClient();

        if (this.isDummy()) {
            this.modelObj = ModelObject.getDummy();
            this.buttonTexture = PackPaths.toMinecraftTexture(ModelPackManager.INSTANCE.getResource("textures/container/button_19g_JRF_0.png"));
        } else {
            ContainerConfig cfg = this.getConfig();
            this.modelObj = new ModelObject(cfg.model, this, null);
            this.buttonTexture = PackPaths.toMinecraftTexture(ModelPackManager.INSTANCE.getResource(cfg.buttonTexture));
        }
    }

    @Override
    public ContainerConfig getDummyConfig() {
        return ContainerConfig.getDummy();
    }
}