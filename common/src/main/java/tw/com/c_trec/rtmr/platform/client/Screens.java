package tw.com.c_trec.rtmr.platform.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** Fabric: Screens */
@Environment(EnvType.CLIENT)
public final class Screens {
    private Screens() {
    }

    /** the screen's widgets; adding / removing one adds it to / removes it from the screen (children, drawables) */
    public static List<AbstractWidget> getButtons(Screen screen) {
        return RtmClientPlatform.getButtons(screen);
    }
}
