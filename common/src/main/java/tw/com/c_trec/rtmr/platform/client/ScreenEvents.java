package tw.com.c_trec.rtmr.platform.client;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** screen hooks (Fabric: ScreenEvents.AFTER_INIT and the per-screen afterRender event) */
@Environment(EnvType.CLIENT)
public final class ScreenEvents {
    /** after Screen#init (also on resize) */
    public static final PlatformEvent<AfterInit> AFTER_INIT = new PlatformEvent<>();

    private ScreenEvents() {
    }

    /** the after-render event of this screen instance (registered from AFTER_INIT, as with Fabric) */
    public static Registration<AfterRender> afterRender(Screen screen) {
        return listener -> RtmClientPlatform.registerAfterRender(screen, listener);
    }

    @FunctionalInterface
    public interface AfterInit {
        void afterInit(Minecraft client, Screen screen, int scaledWidth, int scaledHeight);
    }

    @FunctionalInterface
    public interface AfterRender {
        void afterRender(Screen screen, GuiGraphics drawContext, int mouseX, int mouseY, float tickDelta);
    }

    @FunctionalInterface
    public interface Registration<T> {
        void register(T listener);
    }
}
