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

/**
 * 1.12: subscribed to Forge's OnConfigChangedEvent and re-synced the config when the event was for "appleextended".
 * port: no such event on Fabric; the RTM config screen (RTMConfigGuiFactory, AppleExtended rows) calls {@link #onConfigChanged()} when Done
 * is pressed with changed values.
 */
public class AppleConfigHandler {
    public static void onConfigChanged() {
        AppleConfig.sync(false);
    }
}
