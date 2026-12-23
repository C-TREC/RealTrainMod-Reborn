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

package jp.ngt.rtm.entity.train;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.Vec3;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.vehicle.RenderVehicleBase;
import jp.ngt.rtm.modelpack.cfg.VehicleBaseConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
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
 * 1.12 RenderBogie through {@link LegacyGL} (see {@link RenderVehicleBase} for the GL state), render pass 0 only.
 */
@Environment(EnvType.CLIENT)
public final class RenderBogie extends EntityRenderer<EntityBogie> {
    public RenderBogie(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EntityBogie bogie, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        net.minecraft.world.phys.Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        double x = Mth.lerp(partialTicks, bogie.xOld, bogie.getX()) - cam.x;
        double y = Mth.lerp(partialTicks, bogie.yOld, bogie.getY()) - cam.y;
        double z = Mth.lerp(partialTicks, bogie.zOld, bogie.getZ()) - cam.z;
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate((float) -x, (float) -y, (float) -z);

        LegacyGL.begin(base);
        try {
            // 1.12 Entity#shouldRenderInPass: pass 0 only (EntityBogie does not override it)
            MinecraftForgeClient.setRenderPass(0);
            RenderVehicleBase.beginLegacyEntityState(packedLight);
            this.renderBogie(bogie, x, y, z, entityYaw, partialTicks);
        } finally {
            MinecraftForgeClient.setRenderPass(-1);
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }

    /** formation tool, client: a preview bogie drawn at x, y, z into the legacy GL section of the caller */
    public void renderForPreview(EntityBogie bogie, double x, double y, double z, float partialTicks) {
        this.renderBogie(bogie, x, y, z, bogie.getYRot(), partialTicks);
    }

    private final void renderBogie(EntityBogie bogie, double par2, double par4, double par6, float entityYaw, float partialTick) {
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        //台車は線形補間したほうが滑らか(1.12
        //partialTickはMinecraft.timerで算出

        double x = par2;
        double y = par4;
        double z = par6;
        if (bogie.getTrain() != null && !bogie.isDetached()) { // a detached bogie is drawn where it is
            EntityTrainBase train = bogie.getTrain();
            //RenderMngで足されてる補完値を引く
            double bogieFX = bogie.xOld + (bogie.getX() - bogie.xOld) * (double) partialTick;
            double bogieFY = bogie.yOld + (bogie.getY() - bogie.yOld) * (double) partialTick;
            double bogieFZ = bogie.zOld + (bogie.getZ() - bogie.zOld) * (double) partialTick;

            float[][] pos = train.getResourceState().getResourceSet().getConfig().getBogiePos();
            int bogieIndex = bogie.getBogieId();
            Vec3 v31 = new Vec3(pos[bogieIndex][0], pos[bogieIndex][1], pos[bogieIndex][2]);
            v31 = v31.rotateAroundX(train.xRotO + NGTMath.wrapAngle(train.getXRot() - train.xRotO) * partialTick);
            v31 = v31.rotateAroundY(train.yRotO + NGTMath.wrapAngle(train.getYRot() - train.yRotO) * partialTick);
            double newX = v31.getX() + (train.xOld + ((train.getX() - train.xOld) * partialTick));
            double newY = v31.getY() + (train.yOld + ((train.getY() - train.yOld) * partialTick));
            double newZ = v31.getZ() + (train.zOld + ((train.getZ() - train.zOld) * partialTick));
            x = par2 - bogieFX + newX;
            y = par4 - bogieFY + newY;
            z = par6 - bogieFZ + newZ;
        }

        //NGTLog.debug("(R) %d x%5.1f z%5.1f", bogie.getEntityId(), x, z);

        GL11.glTranslatef((float) x, (float) y + EntityTrainBase.TRAIN_HEIGHT, (float) z);
        float yaw = bogie.yRotO + NGTMath.wrapAngle(bogie.getYRot() - bogie.yRotO) * partialTick;
        GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
        float pitch = bogie.xRotO + (bogie.getXRot() - bogie.xRotO) * partialTick;
        GL11.glRotatef(-pitch, 1.0F, 0.0F, 0.0F);
        float roll = bogie.prevRotationRoll + (bogie.rotationRoll - bogie.prevRotationRoll) * partialTick;
        GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);

        byte index = bogie.getBogieId();
        boolean flag = true;
        if (bogie.getTrain() != null) {
            ModelSetTrain modelset = bogie.getTrain().getResourceState().getResourceSet();
            if (!modelset.isDummy()) {
                VehicleBaseConfig cfg = modelset.getConfig();
                modelset.bogieModels[index].render(bogie, cfg, 0, partialTick);
                flag = false;
            }
        }

        if (flag) {
            RTMCore.proxy.renderMissingModel();
        }

        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glPopMatrix();
    }

    @Override
    public ResourceLocation getTextureLocation(EntityBogie entity) {
        return new ResourceLocation("textures/train/bogie.png");
    }
}
