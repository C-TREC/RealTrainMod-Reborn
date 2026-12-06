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

package jp.ngt.rtm.entity;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyEntityRenderer;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import jp.ngt.rtm.modelpack.cfg.MachineConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetMachine;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

@Environment(EnvType.CLIENT)
public class RenderEntityInstalledObject extends LegacyEntityRenderer<EntityInstalledObject> {
    public RenderEntityInstalledObject(EntityRendererProvider.Context renderManager) {
        super(renderManager);
    }

    /*@Override
    public boolean isStaticEntity()//DisplayListに入れられる
    {
        return true;//たまにStack overflow
    }*/

    @Override
    protected boolean shouldRenderInPass(EntityInstalledObject entity, int pass) {
        return entity.shouldRenderInPass(pass);
    }

    @Override
    public void doRender(EntityInstalledObject entity, double par2, double par4, double par6, float par8, float par9) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2, (float) par4, (float) par6);
        GL11.glRotatef(entity.getYRot(), 0.0F, 1.0F, 0.0F);
        ModelSetMachine modelSet = entity.getResourceState().getResourceSet();
        MachineConfig cfg = modelSet.getConfig();
        if (cfg.followRailAngle) {
            GL11.glRotatef(entity.getXRot(), 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(entity.rotationRoll, 0.0F, 0.0F, 1.0F);
        }
        int pass = MinecraftForgeClient.getRenderPass();
        modelSet.modelObj.render(entity, cfg, pass, par9);
        GL11.glPopMatrix();
    }
}
