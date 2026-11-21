package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12 RenderHandEvent (RTMEventHandlerClient#onRenderPlayerHand): the hand is not drawn in the artillery / scope
 * view modes (0..2), and the gun muzzle flash is drawn (first person flag true) with the world camera transform.
 */
@Mixin(GameRenderer.class)
public abstract class GunHandMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void rtm$hand(PoseStack poseStack, Camera camera, float partialTicks, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        byte viewMode = jp.ngt.rtm.ClientProxy.getViewMode(mc.player);
        jp.ngt.rtm.entity.RenderBullet.onPlayerRender(mc.player, true, jp.ngt.rtm.entity.RenderBullet.viewOrigin(poseStack.last().pose(), partialTicks));
        if (viewMode >= 0 && viewMode < 3) {
            ci.cancel();
        }
    }
}
