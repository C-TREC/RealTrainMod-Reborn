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

package jp.apple.appleextended.highlight;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;

/** 1.12: RenderWorldLastEvent subscriber. port: Fabric WorldRenderEvents.LAST (same point: world done, hand not yet) */
@Environment(EnvType.CLIENT)
public class BlockHighlightHandler {
    public static void register() {
        WorldRenderEvents.LAST.register(BlockHighlightRenderer::onRenderWorldLast);
    }
}
