package tw.com.c_trec.rtmr.forge.mixin;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Screens#getButtons on Forge (tw.com.c_trec.rtmr.platform.client.forge.RtmClientPlatformImpl). addRenderableWidget is
 * not here: the annotation processor cannot map that generic method, see RtmClientPlatformImpl#addRenderableWidget.
 */
@Mixin(Screen.class)
public interface ScreenInvoker {
    @Invoker("removeWidget")
    void rtm$removeWidget(GuiEventListener widget);
}
