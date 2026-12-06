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

package jp.ngt.rtm.entity.train.parts;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyEntityRenderer;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.modelset.ModelSetContainer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

/**
 * 1.12 RenderContainer (render pass 0: Entity#shouldRenderInPass default). 1.12 bug kept: the interpolated yaw is
 * passed to the parts renderer as the partial tick.
 */
@Environment(EnvType.CLIENT)
public class RenderContainer extends LegacyEntityRenderer<EntityContainer> {
    public RenderContainer(EntityRendererProvider.Context renderManager) {
        super(renderManager);
    }

    private final void renderContainer(EntityContainer entity, double par2, double par4, double par6, float par8, float par9) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2, (float) par4, (float) par6);
        GL11.glRotatef(entity.getYRot(), 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-entity.getXRot(), 1.0F, 0.0F, 0.0F);
        ModelSetContainer modelSet = entity.getResourceState().getResourceSet();
        if (modelSet == null || modelSet.isDummy()) {
            RTMCore.proxy.renderMissingModel();
        } else {
            int pass = MinecraftForgeClient.getRenderPass();
            modelSet.modelObj.render(entity, modelSet.getConfig(), pass, par8);
        }
        GL11.glPopMatrix();
    }

    @Override
    public void doRender(EntityContainer par1, double par2, double par4, double par6, float par8, float par9) {
        this.renderContainer(par1, par2, par4, par6, par8, par9);
    }
}
