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
import net.minecraft.client.gui.screens.Screen;

/**
 * 1.12: the mod's IModGuiFactory (Forge mod list "Config" button of AppleExtended).
 * port: Fabric has no AppleExtended entry in the mod list (it is part of the "rtm" mod), so this is only the factory;
 * the screen is opened from the pause menu button ({@link AppleConfigButtonHandler}) as in 1.12.
 */
@Environment(EnvType.CLIENT)
public class AppleGuiFactory {
    public static boolean hasConfigGui() {
        return true;
    }

    public static Screen createConfigGui(Screen parent) {
        return new AppleConfigGui(parent);
    }
}
