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
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.model.ModelBase;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.model.ModelMinecart;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

@Environment(EnvType.CLIENT)
public final class ModelTrain_Minecart extends MCModel {
    private ModelBase model = new ModelMinecart();

    public ModelTrain_Minecart() {
        this.setSizeBox(-1.5F, 0.0F, -1.5F, 1.5F, 3.0F, 1.5F);
    }

    @Override
    public void renderAll(boolean smoothing) {
        GL11.glPushMatrix();
        GL11.glScalef(1.0F, -1.0F, -1.0F);
        GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
        this.model.render(null, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F * 3.0F);
        GL11.glPopMatrix();
    }
}