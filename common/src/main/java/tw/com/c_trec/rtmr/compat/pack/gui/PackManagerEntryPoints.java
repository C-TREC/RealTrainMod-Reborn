package tw.com.c_trec.rtmr.compat.pack.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import tw.com.c_trec.rtmr.platform.client.ScreenEvents;
import tw.com.c_trec.rtmr.platform.client.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/**
 * port addition (pack manager): opens {@link PackManagerScreen} from the pause menu (button top left), the title screen
 * (below AppleExtended's "ReLoad Packs", top right) and a key (category RTM, unbound by default).
 */
@Environment(EnvType.CLIENT)
public final class PackManagerEntryPoints {
    public static final KeyMapping KEY_PACKS = new KeyMapping("key.rtm.packmanager", InputConstants.UNKNOWN.getValue(), "key.rtm.category");
    public static final int BUTTON_W = 100;

    private PackManagerEntryPoints() {
    }

    public static void register() {
        KeyMappingRegistry.register(KEY_PACKS);
        ClientTickEvent.CLIENT_POST.register(mc -> {
            while (KEY_PACKS.consumeClick()) {
                if (!(mc.screen instanceof PackManagerScreen)) {
                    mc.setScreen(new PackManagerScreen(mc.screen));
                }
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof PauseScreen pause && ((tw.com.c_trec.rtmr.mixin.client.PauseScreenAccessor) pause).rtm$showPauseMenu()) {
                Screens.getButtons(screen).add(button(screen, 4, 4));
            } else if (screen instanceof TitleScreen) {
                Screens.getButtons(screen).add(button(screen, w - 105, 29));
            }
        });
    }

    private static Button button(Screen screen, int x, int y) {
        return Button.builder(Component.translatable("rtm.packmgr.button"),
                b -> net.minecraft.client.Minecraft.getInstance().setScreen(new PackManagerScreen(screen))).bounds(x, y, BUTTON_W, 20).build();
    }

    /** dev self-test: the button added to this screen, or null */
    public static Button findButton(Screen screen) {
        String label = Component.translatable("rtm.packmgr.button").getString();
        for (var w : Screens.getButtons(screen)) {
            if (w instanceof Button b && b.getMessage().getString().equals(label)) return b;
        }
        return null;
    }
}
