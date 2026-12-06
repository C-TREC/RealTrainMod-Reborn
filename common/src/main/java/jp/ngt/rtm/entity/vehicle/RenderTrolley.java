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

package jp.ngt.rtm.entity.vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyTranslucentPass;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

/**
 * port: like {@link RenderVehicleBase#render}, the 1.12 renderer runs inside a LegacyGL section with the camera
 * relative x, y, z, for render pass 0, then pass 1 (translucent entity pass) through LegacyTranslucentPass.
 */
@Environment(EnvType.CLIENT)
public final class RenderTrolley extends EntityRenderer<EntityTrolley> {
    public RenderTrolley(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EntityTrolley vehicle, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        double x = Mth.lerp(partialTicks, vehicle.xOld, vehicle.getX()) - cam.x;
        double y = Mth.lerp(partialTicks, vehicle.yOld, vehicle.getY()) - cam.y;
        double z = Mth.lerp(partialTicks, vehicle.zOld, vehicle.getZ()) - cam.z;
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate((float) -x, (float) -y, (float) -z);

        LegacyGL.begin(base);
        try {
            MinecraftForgeClient.setRenderPass(0);
            RenderVehicleBase.beginLegacyEntityState(packedLight);
            this.renderVehicle(vehicle, x, y, z, entityYaw, partialTicks);
        } finally {
            MinecraftForgeClient.setRenderPass(-1);
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
        LegacyTranslucentPass.renderOrDefer(LegacyTranslucentPass.Group.GLOBAL, base, packedLight,
                () -> this.renderVehicle(vehicle, x, y, z, entityYaw, partialTicks));
    }

    private void renderVehicle(EntityTrolley vehicle, double par2, double par4, double par6, float entityYaw, float par9) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        //partialTick補完するとガクガク(1.9)
        double x = par2;// + (vehicle.posX - vehicle.prevPosX) * par9;
        double y = par4;// + (vehicle.posY - vehicle.prevPosY) * par9;
        double z = par6;// + (vehicle.posZ - vehicle.prevPosZ) * par9;
        GL11.glTranslatef((float) x, (float) y, (float) z);

        //バニラのトロッコは運動ベクトルからyaw算出してるようだ
        double d0 = vehicle.xOld + (vehicle.getX() - vehicle.xOld) * (double) par9;
        double d1 = vehicle.yOld + (vehicle.getY() - vehicle.yOld) * (double) par9;
        double d2 = vehicle.zOld + (vehicle.getZ() - vehicle.zOld) * (double) par9;
        double d3 = 0.30000001192092896D;
        Vec3 vec3d = vehicle.getPos(d0, d1, d2);
        float entityPitch = vehicle.xRotO + (vehicle.getXRot() - vehicle.xRotO) * par9;
        if (vec3d != null) {
            Vec3 vec3d1 = vehicle.getPosOffs(d0, d1, d2, 0.30000001192092896D);
            Vec3 vec3d2 = vehicle.getPosOffs(d0, d1, d2, -0.30000001192092896D);

            if (vec3d1 == null) {
                vec3d1 = vec3d;
            }

            if (vec3d2 == null) {
                vec3d2 = vec3d;
            }

            x += vec3d.x - d0;
            y += (vec3d1.y + vec3d2.y) / 2.0D - d1;
            z += vec3d.z - d2;
            Vec3 vec3d3 = vec3d2.add(-vec3d1.x, -vec3d1.y, -vec3d1.z);

            if (vec3d3.length() != 0.0D) {
                vec3d3 = vec3d3.normalize();
                entityYaw = (float) (Math.atan2(vec3d3.z, vec3d3.x) * 180.0D / Math.PI);
                entityPitch = (float) (Math.atan(vec3d3.y) * 73.0D);
            }
        }

        //float yaw =  vehicle.prevRotationYaw + NGTMath.wrapAngle(vehicle.rotationYaw - vehicle.prevRotationYaw) * par9;
        //GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(90.0F - entityYaw, 0.0F, 1.0F, 0.0F);
        //float pitch =  vehicle.prevRotationPitch + (vehicle.rotationPitch - vehicle.prevRotationPitch) * par9;
        //GL11.glRotatef(-pitch, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(-entityPitch, 1.0F, 0.0F, 0.0F);
        //float roll = vehicle.prevRotationRoll + (vehicle.rotationRoll - vehicle.prevRotationRoll) * par9;
        //GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);

        ModelSetVehicleBase modelSet = (ModelSetVehicleBase) vehicle.getResourceState().getResourceSet();
        if (modelSet != null) {
            float[] fa = modelSet.getConfig().offset;
            GL11.glTranslated(fa[0], fa[1], fa[2]);
            int pass = MinecraftForgeClient.getRenderPass();
            modelSet.modelObj.render(vehicle, modelSet.getConfig(), pass, par9);
        } else {
            RTMCore.proxy.renderMissingModel();
        }

        GL11.glPopMatrix();
    }

    /**
     * 1.12 Render#shouldRender (frustum check of the entity box)
     */
    @Override
    public boolean shouldRender(EntityTrolley entity, Frustum camera, double camX, double camY, double camZ) {
        return super.shouldRender(entity, camera, camX, camY, camZ);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityTrolley entity) {
        return null;
    }
}
