package jp.ngt.rtm.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * 1.12 RenderLivingEvent.Pre / Post (RTMEventHandlerClient#renderEntityPre / Post): while the viewer wears the night
 * vision device, other living entities are drawn at full brightness with the color (1.0, 0.5, 0.4).
 * port: 1.12 also disabled the GL lighting (no shading); the 1.20 entity shader keeps its shading.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class NVDEntityRenderMixin {
    private static boolean rtm$nvd(LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && entity != mc.player && jp.ngt.rtm.ClientProxy.getViewMode(mc.player) == jp.ngt.rtm.ClientProxy.ViewMode_NVD;
    }

    @ModifyVariable(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int rtm$nvdLight(int packedLight, LivingEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light) {
        return rtm$nvd(entity) ? 0xF000F0 : packedLight; // 1.12 GLHelper.setLightmapMaxBrightness
    }

    @ModifyArgs(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"))
    private void rtm$nvdColor(Args args, LivingEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        if (rtm$nvd(entity)) {
            args.set(4, (float) args.get(4) * 1.0F);
            args.set(5, (float) args.get(5) * 0.5F);
            args.set(6, (float) args.get(6) * 0.4F);
        }
    }
}
