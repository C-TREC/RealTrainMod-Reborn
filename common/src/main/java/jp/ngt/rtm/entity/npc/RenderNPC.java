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

package jp.ngt.rtm.entity.npc;

import tw.com.c_trec.rtmr.entity.npc.NPCGuns;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.vehicle.RenderVehicleBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetNPC;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.Calendar;
import java.util.function.Function;

/**
 * 1.12 RenderNPC (RenderBiped, ModelBiped 64x64) on a 1.20 {@link HumanoidMobRenderer}: the built-in model is the
 * 1.12 biped (64x64 texture, mirrored left limbs, no outer layers = 1.20 HumanoidModel mesh), with the 1.12
 * RenderBiped layers (custom head, elytra, held item; no armor layer) plus the light layer. Models with an NPC model
 * file are drawn by their ModelObject (render script / NPCPartsRenderer) through {@link LegacyGL}, pass 0 only.
 */
@Environment(EnvType.CLIENT)
public class RenderNPC extends HumanoidMobRenderer<EntityNPC, HumanoidModel<EntityNPC>> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(RTMCore.MODID, "npc"), "main");

    private static final ResourceLocation TEXTURE = new ResourceLocation("rtm", "textures/motorman.png");
    private static final ResourceLocation TEX_SANTA = new ResourceLocation("rtm", "textures/motorman_santa.png");
    private static final ResourceLocation TEX_SHISHI = new ResourceLocation("rtm", "textures/motorman_shishi.png");

    private int textureType;

    /** 1.12 ModelBiped(0.0F, 0.0F, 64, 64) */
    public static LayerDefinition createLayer() {
        return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F), 64, 64);
    }

    public RenderNPC(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(LAYER)), 0.5F);

        this.addLayer(new LayerLight(this));

        Calendar calendar = Calendar.getInstance();
        int month = calendar.get(Calendar.MONTH) + 1;
        int day = calendar.get(Calendar.DAY_OF_MONTH);
        if (month == 1 && day >= 1 && day <= 3) {
            this.textureType = 1;
        } else if (month == 12 && day >= 24 && day <= 26) {
            this.textureType = 12;
        }
    }

    /**
     * 1.12 doRender
     */
    @Override
    public void render(EntityNPC entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        if (entity.getResourceState().getResourceSet().modelObj == null) {
            ItemStack heldItem = entity.getHeldItem();
            boolean hasGun = (heldItem != null && NPCGuns.isGun(heldItem));
            boolean usingGun = hasGun && entity.isUsingItem();
            if (usingGun) {
                // 1.12: set on the shared model and never reset (kept)
                this.model.rightArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
            }

            super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
            this.renderNPCBullet(entity, partialTick, poseStack);
        } else {
            this.renderCustomModel(entity, entityYaw, partialTick, poseStack, packedLight);
        }
    }

    /**
     * 1.12 RTMEventHandlerClient#onRenderLiving(RenderLivingEvent.Post): RenderBullet.onNPCRender(npc, x, y, z) for an
     * EntityNPC, fired at the end of RenderLivingBase#doRender (the default model path only; the custom model path
     * did not call it). The GL modelview of the event is the camera transform; x, y, z relative to the camera.
     */
    private void renderNPCBullet(EntityNPC entity, float partialTick, PoseStack poseStack) {
        ItemStack held = entity.getHeldItem();
        if (held == null || !(held.getItem() instanceof jp.ngt.rtm.item.ItemGun)) {
            return; // RenderBullet draws nothing for other items; skip the legacy GL section
        }
        net.minecraft.world.phys.Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        double x = Mth.lerp(partialTick, entity.xOld, entity.getX()) - cam.x;
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY()) - cam.y;
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - cam.z;
        net.minecraft.world.phys.Vec3 offset = this.getRenderOffset(entity, partialTick);
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate((float) -(x + offset.x), (float) -(y + offset.y), (float) -(z + offset.z));
        LegacyGL.begin(base);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            jp.ngt.rtm.entity.RenderBullet.onNPCRender(entity, x, y, z, entity.getHeldItem(), entity.getItemUseCount());
        } finally {
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }

    private void renderCustomModel(EntityNPC entity, float par8, float partialTick, PoseStack poseStack, int packedLight) {
        net.minecraft.world.phys.Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        double x = Mth.lerp(partialTick, entity.xOld, entity.getX()) - cam.x;
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY()) - cam.y;
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - cam.z;
        // the dispatcher translated the pose to the entity; 1.12 renderers got the camera transform + x, y, z
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate((float) -x, (float) -y, (float) -z);

        LegacyGL.begin(base);
        try {
            MinecraftForgeClient.setRenderPass(0);
            RenderVehicleBase.beginLegacyEntityState(packedLight);
            GL11.glPushMatrix();
            GL11.glEnable(32826); // GL_RESCALE_NORMAL
            GL11.glTranslatef((float) x, (float) y, (float) z);

            ModelSetNPC modelSet = entity.getResourceState().getResourceSet();
            modelSet.modelObj.render(entity, modelSet.getConfig(), 0, partialTick);

            GL11.glPopMatrix();
        } finally {
            MinecraftForgeClient.setRenderPass(-1);
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }

    private static boolean missingTextureLogged;

    @Override
    public ResourceLocation getTextureLocation(EntityNPC entity) {
        if (entity.isMotorman()) {
            switch (this.textureType) {
                case 1:
                    return TEX_SHISHI;
                case 12:
                    return TEX_SANTA;
                default:
                    return TEXTURE;
            }
        } else {
            ResourceLocation tex = entity.getResourceState().getResourceSet().texture;
            if (tex == null) {
                // 1.12: binding the null texture of a model without "texture" threw a NullPointerException
                if (!missingTextureLogged) {
                    missingTextureLogged = true;
                    RTMCore.LOGGER.error("[npc] NPC model {} has no texture (1.12 NullPointerException)", entity.getResourceState().getResourceName());
                }
                return MissingTextureAtlasSprite.getLocation();
            }
            return tex;
        }
    }

    /**
     * 1.12 LayerLight: the light texture drawn again additively (blendFunc(ONE, ONE), no alpha test, lighting on,
     * full brightness lightmap, depth mask on).
     */
    public static class LayerLight extends RenderLayer<EntityNPC, HumanoidModel<EntityNPC>> {
        private static final Function<ResourceLocation, RenderType> LIGHT = Util.memoize(LightType::create);

        /** access to the protected render state classes (never instantiated) */
        private abstract static class LightType extends RenderType {
            private LightType() {
                super(null, null, null, 0, false, false, null, null);
            }

            static RenderType create(ResourceLocation tex) {
                return RenderType.create("rtm_npc_light", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true,
                        RenderType.CompositeState.builder()
                                .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                                .setTextureState(new TextureStateShard(tex, false, false))
                                .setTransparencyState(ADDITIVE_TRANSPARENCY)
                                .setCullState(NO_CULL)
                                .setLightmapState(LIGHTMAP)
                                .setOverlayState(OVERLAY)
                                .setWriteMaskState(COLOR_DEPTH_WRITE)
                                .createCompositeState(true));
            }
        }

        public LayerLight(RenderLayerParent<EntityNPC, HumanoidModel<EntityNPC>> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, EntityNPC entity, float limbSwing, float limbSwingAmount,
                           float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isMotorman()) {
                return;
            }
            ResourceLocation tex = entity.getResourceState().getResourceSet().lightTexture;
            if (tex == null) {
                return;
            }

            // 1.12 setLightmapTextureCoords(61680 % 65536, 61680 / 65536): block coordinate beyond the lightmap (clamped
            // to block light 15), sky 0 = 1.20 packed light (15, 0)
            int light = net.minecraft.client.renderer.LightTexture.pack(15, 0);
            this.getParentModel().renderToBuffer(poseStack, buffers.getBuffer(LIGHT.apply(tex)), light,
                    OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        }
    }
}
