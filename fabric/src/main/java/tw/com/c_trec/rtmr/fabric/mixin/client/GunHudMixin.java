package tw.com.c_trec.rtmr.fabric.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.12 RenderGameOverlayEvent.Pre(HELMET) (RTMEventHandlerClient -> GuiIngameCustom): the scope / night vision
 * overlays are drawn where 1.20 draws the camera overlays (after the vignette); a RTM view mode cancels the helmet
 * element, i.e. the carved pumpkin overlay.
 */
@Mixin(Gui.class)
public abstract class GunHudMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getCameraType()Lnet/minecraft/client/CameraType;", ordinal = 0))
    private void rtm$helmet(GuiGraphics guiGraphics, float partialTick, CallbackInfo ci) {
        tw.com.c_trec.rtmr.client.RTMHud.renderHelmet(guiGraphics);
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z", ordinal = 0))
    private boolean rtm$pumpkin(ItemStack stack, Item item) {
        if (jp.ngt.rtm.ClientProxy.getViewMode(net.minecraft.client.Minecraft.getInstance().player) >= 0) {
            return false; // 1.12: the HELMET event was canceled
        }
        return stack.is(item);
    }
}
