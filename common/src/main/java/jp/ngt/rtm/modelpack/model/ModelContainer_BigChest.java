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
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.model.ModelChest;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

@Environment(EnvType.CLIENT)
public final class ModelContainer_BigChest extends MCModel {
    private ModelChest model = new ModelChest();

    public ModelContainer_BigChest() {
        this.setSizeBox(-1.5F, 0.0F, -1.5F, 1.5F, 3.0F, 1.5F);
    }

    @Override
    public void renderAll(boolean smoothing) {
        GL11.glPushMatrix();
        GL11.glScalef(1.0F, -1.0F, -1.0F);
        GL11.glTranslatef(-1.5F, -3.0F, -1.5F);
        float scale = 3.0F;
        GL11.glScalef(scale, scale, scale);
        this.model.renderAll();
        GL11.glPopMatrix();
    }
}