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

import com.mojang.blaze3d.vertex.PoseStack;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.entity.vehicle.RenderVehicleBase;
import jp.ngt.rtm.util.RenderUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

/**
 * 1.12 RenderSeat through {@link LegacyGL} (render pass 0, as Entity#shouldRenderInPass): seat types 1 / 3 draw
 * {@link ModelCrossSeat} turned by the train's seat rotation, the others nothing; a floor without its vehicle draws
 * the missing model.
 */
@Environment(EnvType.CLIENT)
public class RenderSeat extends EntityRenderer<EntityFloor> {
    public RenderSeat(EntityRendererProvider.Context context) {
        super(context);
    }

    private final ModelCrossSeat model = new ModelCrossSeat();
    private static final ResourceLocation texture = new ResourceLocation("rtm", "textures/train/seat.png");

    @Override
    public void render(EntityFloor entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        net.minecraft.world.phys.Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        double x = Mth.lerp(partialTicks, entity.xOld, entity.getX()) - cam.x;
        double y = Mth.lerp(partialTicks, entity.yOld, entity.getY()) - cam.y;
        double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - cam.z;
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate((float) -x, (float) -y, (float) -z);

        LegacyGL.begin(base);
        try {
            MinecraftForgeClient.setRenderPass(0);
            RenderVehicleBase.beginLegacyEntityState(packedLight);
            this.renderSeat(entity, x, y, z, entityYaw, partialTicks);
        } finally {
            MinecraftForgeClient.setRenderPass(-1);
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }

    private void renderSeat(EntityFloor entity, double par2, double par4, double par6, float par8, float par9) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2, (float) par4, (float) par6);

        RenderUtil.enableCustomLighting(0, 0.0F, 2.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        this.renderSeat(entity);
        RenderUtil.disableCustomLighting(0);

        GL11.glPopMatrix();
    }

    private void renderSeat(EntityFloor entity) {
        byte seatType = entity.getSeatType();
        if (entity.getParentVehicle() == null) {
            RTMCore.proxy.renderMissingModel();
        } else if (seatType == 1 || seatType == 3) {
            //Light[] lights = entity.getTrain().getTrainModelSet().getConfig().interiorLights;

            GL11.glRotatef(entity.getYRot(), 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-entity.getXRot(), 1.0F, 0.0F, 0.0F);
            GL11.glScalef(1.0F, -1.0F, -1.0F);

            NGTUtilClient.bindTexture(texture);
            //-17~+17
            this.model.Shape3.rotateAngleX = (float) Math.toRadians((float) entity.getParentVehicle().seatRotation * 17.0F / (float) EntityVehicleBase.MAX_SEAT_ROTATION);
            this.model.render(entity, 0.0F, 0.0F, -0.1F, 0.0F, 0.0F, 0.0625F);
        } else if (seatType == 3)//寝台
        {
            ;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EntityFloor entity) {
        return texture;
    }
}
