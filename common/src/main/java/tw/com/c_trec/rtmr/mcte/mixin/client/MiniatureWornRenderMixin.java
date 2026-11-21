package tw.com.c_trec.rtmr.mcte.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.ngt.mcte.item.RenderItemMiniature;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12 RenderItemMiniature event handlers: RenderPlayerEvent.Pre (players) and RenderLivingEvent.Specials.Pre for an
 * EntityLiving with a RenderBiped (1.20 HumanoidMobRenderer): a miniature worn in the chest slot.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class MiniatureWornRenderMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void mcte$wornMiniature(LivingEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int packedLight, CallbackInfo ci) {
        Object self = this;
        if (self instanceof PlayerRenderer) {
            RenderItemMiniature.INSTANCE.renderWorn(entity, false, poseStack, packedLight);
        } else if (self instanceof HumanoidMobRenderer && entity instanceof Mob) {
            RenderItemMiniature.INSTANCE.renderWorn(entity, true, poseStack, packedLight);
        }
    }
}
