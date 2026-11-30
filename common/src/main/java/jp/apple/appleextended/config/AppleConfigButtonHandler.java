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

package jp.apple.appleextended.config;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.ScreenEvents;
import tw.com.c_trec.rtmr.platform.client.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

/**
 * 1.12: adds an "AppleExtended Config" button (200x20, x = width / 2 - 100, y = height / 4 + 128) to the in-game menu;
 * it opens {@link AppleConfigGui}.
 * port: the 1.20 pause menu is a centred grid whose height differs from 1.12, so the button goes 4 pixels below the
 * lowest button of the menu (1.12: 4 pixels below "Save and Quit to Title", which ended at height / 4 + 124);
 * same size and centring. Only on the full pause menu (not the F3+Esc one without buttons).
 */
@Environment(EnvType.CLIENT)
public class AppleConfigButtonHandler {
    public static final String LABEL = "AppleExtended Config";

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof PauseScreen)) {
                return;
            }
            int bottom = -1;
            for (AbstractWidget widget : Screens.getButtons(screen)) {
                bottom = Math.max(bottom, widget.getY() + widget.getHeight());
            }
            if (bottom < 0) {
                return;
            }
            int x = screen.width / 2 - 100;
            Screens.getButtons(screen).add(Button.builder(Component.literal(LABEL),
                    b -> Minecraft.getInstance().setScreen(new AppleConfigGui(screen))).bounds(x, bottom + 4, 200, 20).build());
        });
    }
}
