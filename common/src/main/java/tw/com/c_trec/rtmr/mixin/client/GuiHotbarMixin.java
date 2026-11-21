package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.12 RenderGameOverlayEvent.Pre(HOTBAR) for RTM's in-cab HUD (RTMEventHandlerClient -> GuiIngameCustom) */
@Mixin(Gui.class)
public abstract class GuiHotbarMixin {
    @Inject(method = "renderHotbar", at = @At("HEAD"))
    private void rtm$preHotbar(float partialTick, GuiGraphics guiGraphics, CallbackInfo ci) {
        tw.com.c_trec.rtmr.client.RTMHud.renderPreHotbar(guiGraphics);
    }
}
