package tw.com.c_trec.rtmr.forge.mixin;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Screens#getButtons on Forge (tw.com.c_trec.rtmr.platform.client.forge.RtmClientPlatformImpl) */
@Mixin(Screen.class)
public interface ScreenInvoker {
    @Invoker("addRenderableWidget")
    <T extends GuiEventListener & net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.narration.NarratableEntry> T rtm$addRenderableWidget(T widget);

    @Invoker("removeWidget")
    void rtm$removeWidget(GuiEventListener widget);
}
