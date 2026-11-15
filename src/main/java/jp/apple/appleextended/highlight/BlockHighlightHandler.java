/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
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
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

/** 1.12: RenderWorldLastEvent subscriber. port: Fabric WorldRenderEvents.LAST (same point: world done, hand not yet) */
@Environment(EnvType.CLIENT)
public class BlockHighlightHandler {
    public static void register() {
        WorldRenderEvents.LAST.register(BlockHighlightRenderer::onRenderWorldLast);
    }
}
