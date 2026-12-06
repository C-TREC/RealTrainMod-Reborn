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
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.model.ModelBase;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.model.ModelRenderer;
import jp.ngt.ngtlib.util.NGTUtilClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

/** 1.12 RenderTie (render pass 0) */
@Environment(EnvType.CLIENT)
public class RenderTie extends LegacyEntityRenderer<EntityTie> {
    private final ModelBase model = new ModelTie();
    private static final ResourceLocation texture = new ResourceLocation("rtm", "textures/train/tie.png");

    public RenderTie(EntityRendererProvider.Context renderManager) {
        super(renderManager);
    }

    private final void renderTie(EntityTie par1Entity, double par2, double par4, double par6, float par8, float par9) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2, (float) par4, (float) par6);
        GL11.glRotatef(par1Entity.getYRot(), 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-par1Entity.getXRot(), 1.0F, 0.0F, 0.0F);
        GL11.glScalef(1.0F, -1.0F, -1.0F);
        NGTUtilClient.bindTexture(texture);
        this.model.render(null, 0.0F, 0.0F, -0.1F, 0.0F, 0.0F, 0.0625F);
        GL11.glPopMatrix();
    }

    @Override
    public void doRender(EntityTie par1, double par2, double par4, double par6, float par8, float par9) {
        this.renderTie(par1, par2, par4, par6, par8, par9);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityTie entity) {
        return texture;
    }

    public class ModelTie extends ModelBase {
        ModelRenderer shape;

        public ModelTie() {
            this.textureWidth = 256;
            this.textureHeight = 64;

            this.shape = new ModelRenderer(this, 0, 0);
            this.shape.addBox(-20F, -2F, -20F, 40, 2, 40);
            this.shape.setRotationPoint(0F, 0F, 0F);
            this.shape.setTextureSize(256, 64);
            this.shape.mirror = true;
            this.setRotation(this.shape, 0F, 0F, 0F);
        }

        @Override
        public void render(Entity entity, float f, float f1, float f2, float f3, float f4, float f5) {
            super.render((Entity) null, f, f1, f2, f3, f4, f5);
            this.setRotationAngles(f, f1, f2, f3, f4, f5);
            this.shape.render(f5);
        }

        private void setRotation(ModelRenderer model, float x, float y, float z) {
            model.rotateAngleX = x;
            model.rotateAngleY = y;
            model.rotateAngleZ = z;
        }

        public void setRotationAngles(float f, float f1, float f2, float f3, float f4, float f5) {
            super.setRotationAngles(f, f1, f2, f3, f4, f5, null);
        }
    }
}
