/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.reloader;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.ScreenEvents;
import tw.com.c_trec.rtmr.platform.client.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/**
 * "ReLoad Packs" button at the top right of the title screen ({@link PackReloader}).
 * port: Forge GuiScreenEvent InitGuiEvent.Post / DrawScreenEvent.Post / ActionPerformedEvent.Post on GuiMainMenu
 * -> Fabric ScreenEvents.AFTER_INIT / afterRender and the button's press action on {@link TitleScreen}.
 */
@Environment(EnvType.CLIENT)
public class ReloadGuiHandler {

    /** 1.12.2 GuiButton id; 1.20.4 buttons have no id (the press action is bound to the button instead) */
    private static final int BUTTON_ID = 9927;
    public static final String LABEL = "§bReLoad Packs";
    public static final String LABEL_BUSY = "§7Loading...";

    private Button reloadButton;

    /** port: 1.12.2 ClientProxy registered an instance on the Forge event bus */
    public static void register() {
        ReloadGuiHandler handler = new ReloadGuiHandler();
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> handler.onGuiInit(screen));
    }

    private void onGuiInit(Screen gui) {
        if (gui instanceof TitleScreen) {

            int x = gui.width - 105;
            int y = 5;


            this.reloadButton = Button.builder(Component.literal(LABEL), b -> this.onActionPerformed(gui))
                    .bounds(x, y, 100, 20).build();

            Screens.getButtons(gui).add(this.reloadButton);
            ScreenEvents.afterRender(gui).register((screen, graphics, mouseX, mouseY, tickDelta) -> this.onDrawScreen(screen));
        }
    }

    private void onDrawScreen(Screen gui) {
        if (gui instanceof TitleScreen && this.reloadButton != null) {

            boolean busy = PackReloader.isSystemBusy();


            this.reloadButton.active = !busy;

            if (busy) {
                this.reloadButton.setMessage(Component.literal(LABEL_BUSY));
            } else {
                this.reloadButton.setMessage(Component.literal(LABEL));
            }
        }
    }

    private void onActionPerformed(Screen gui) {
        if (gui instanceof TitleScreen) {

            if (!PackReloader.isSystemBusy()) {
                PackReloader.startReload();
            }
        }
    }

    /** port (self-test): the button on the current title screen, null if there is none */
    public static Button findButton(Screen gui) {
        if (!(gui instanceof TitleScreen)) return null;
        for (net.minecraft.client.gui.components.AbstractWidget w : Screens.getButtons(gui)) {
            if (w instanceof Button b && w.getX() == gui.width - 105 && w.getY() == 5
                    && (b.getMessage().getString().equals(LABEL) || b.getMessage().getString().equals(LABEL_BUSY))) {
                return b;
            }
        }
        return null;
    }
}
