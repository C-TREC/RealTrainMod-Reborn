/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.gui.dataform

// KaizPatchX behavior (user decision 2026-11-11): K TextFormComponent.kt (DataForm GUI), on the port's 1.12 GUI compat layer.

import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import jp.ngt.rtm.modelpack.cfg.DataFormField
import tw.com.c_trec.rtmr.compat.gui.FontRenderer
import kotlin.math.max

@Environment(EnvType.CLIENT)
internal class TextFormComponent(
    override val field: DataFormField
) : DataFormComponent {
    private val mutableLabels = ArrayList<DataFormLabel>(1)

    override val rowHeight: Int = DataFormMetrics.TEXT_ROW_HEIGHT
    override val labels: List<DataFormLabel>
        get() = mutableLabels

    override fun measuredRowHeight(fontRenderer: FontRenderer, controlWidth: Int): Int = max(
        DataFormMetrics.TEXT_ROW_HEIGHT,
        DataFormMetrics.CONTROL_MARGIN * 2 +
                wrappedLines(fontRenderer, controlWidth).size * DataFormMetrics.TEXT_LINE_HEIGHT
    )

    override fun build(context: DataFormBuildContext) {
        mutableLabels.clear()
        wrappedLines(context.fontRenderer, context.controlWidth).forEachIndexed { index, line ->
            val lineY = context.localY + DataFormMetrics.CONTROL_MARGIN +
                    index * DataFormMetrics.TEXT_LINE_HEIGHT
            if (context.isControlVisible(lineY, DataFormMetrics.LABEL_HEIGHT)) {
                mutableLabels += DataFormLabel(
                    line,
                    context.localX + DataFormMetrics.CONTROL_MARGIN,
                    lineY,
                    context.controlWidth
                )
            }
        }
    }

    private fun wrappedLines(fontRenderer: FontRenderer, controlWidth: Int): List<String> =
        fontRenderer.listFormattedStringToWidth(field.resolvedText(), max(1, controlWidth))
            .filterIsInstance<String>()
            .ifEmpty { listOf("") }
}
