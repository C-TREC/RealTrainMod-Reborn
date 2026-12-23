package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * RTMR server packs: the chat buttons about a downloaded new version of the server's packs ("load now" / "at the next
 * join", {@code /rtm serverpack apply|later}) are answered here on the client, before the click would send the command
 * to the server (there is no such command: the answer is the client's own).
 */
@Mixin(Screen.class)
public abstract class ScreenServerPackClickMixin {
    @Inject(method = "handleComponentClicked", at = @At("HEAD"), cancellable = true)
    private void rtm$serverPackButton(Style style, CallbackInfoReturnable<Boolean> cir) {
        ClickEvent click = style == null ? null : style.getClickEvent();
        if (click != null && click.getAction() == ClickEvent.Action.RUN_COMMAND
                && tw.com.c_trec.rtmr.serverpack.ServerPackHud.handleClick(click.getValue())) {
            cir.setReturnValue(true);
        }
    }
}
