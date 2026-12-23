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

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.modelpack.ModelPackManager;
import tw.com.c_trec.rtmr.compat.pack.RtmPackManager;

/**
 * Reloads every model pack (AppleExtended "ReLoad Packs" on the title screen, {@link ReloadGuiHandler}) through the
 * staged pack reload of {@link RtmPackManager}: it rescans the pack files, builds the new sets beside the current ones
 * and swaps them in one step, so a world in play never reads emptied maps and added or removed packs are picked up.
 * The 1.12 progress window is kept.
 */
public class PackReloader {
    public static boolean isSystemBusy() {
        ModelPackManager m = ModelPackManager.INSTANCE;

        if (RtmPackManager.isReloading()) return true;

        if (!m.modelLoaded || !m.modelConstructed) return true;

        // 1.12.2: UnconstructSetsQueue.backed read by reflection
        return m.unconstructSets.pendingCount() != 0;
    }

    public static void startReload() {
        if (isSystemBusy()) {
            NGTLog.debug("[AppleLib] System is busy. Ignoring reload request.");
            return;
        }
        RtmPackManager.reloadWithWindow();
    }
}
