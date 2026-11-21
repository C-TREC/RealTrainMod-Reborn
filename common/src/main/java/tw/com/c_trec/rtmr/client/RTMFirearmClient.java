package tw.com.c_trec.rtmr.client;

import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.entity.train.parts.EntityArtillery;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Client hooks of the firearm / cargo port that 1.12 had in RTMTickHandlerClient and ItemNVD (the HUD, FOV, hand and
 * player render hooks are the GunHudMixin / GunFovMixin / GunHandMixin / GunPlayerRenderMixin / NVDEntityRenderMixin).
 */
@Environment(EnvType.CLIENT)
public final class RTMFirearmClient {
    private static final ResourceLocation NVD_TEXTURE = new ResourceLocation("rtm", "textures/models/nvd_layer_1.png");
    private static HumanoidModel<LivingEntity> nvdModel;

    private RTMFirearmClient() {
    }

    public static void register() {
        // 1.12 RTMTickHandlerClient#onRenderTick (RenderTickEvent END, while the game has the focus): aim the riding artillery
        WorldRenderEvents.END.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            Player player = mc.player;
            if (player != null && mc.mouseHandler.isMouseGrabbed() && mc.isWindowActive()) {
                if (player.isPassenger() && player.getVehicle() instanceof EntityArtillery) {
                    ((EntityArtillery) player.getVehicle()).updateYawAndPitch(player);
                }
            }
        });

        // 1.12 ItemNVD#getArmorTexture: "rtm:textures/models/nvd_layer_1.png" on the armor model (layer 1 = the outer one)
        RtmClientPlatform.registerArmorRenderer((poseStack, buffers, stack, entity, slot, light, contextModel) -> {
            if (nvdModel == null) {
                nvdModel = new HumanoidModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
            }
            contextModel.copyPropertiesTo(nvdModel);
            nvdModel.setAllVisible(false);
            nvdModel.head.visible = true;
            nvdModel.hat.visible = true;
            RtmClientPlatform.renderArmorPart(poseStack, buffers, light, stack, nvdModel, NVD_TEXTURE);
        }, RTMItem.nvd);
    }
}
