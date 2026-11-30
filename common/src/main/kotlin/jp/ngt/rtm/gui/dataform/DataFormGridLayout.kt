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

// KaizPatchX behavior (user decision 2026-11-11): K DataFormGridLayout.kt (DataForm GUI), on the port's 1.12 GUI compat layer.

import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import jp.ngt.rtm.modelpack.cfg.DataFormConfig
import tw.com.c_trec.rtmr.compat.gui.FontRenderer
import kotlin.math.max

@Environment(EnvType.CLIENT)
internal class DataFormGridLayout(
    definition: DataFormConfig,
    components: Collection<DataFormComponent>,
    fontRenderer: FontRenderer,
    cellWidth: Int
) {
    val rowOffsets: IntArray
    val contentHeight: Int

    init {
        val heights = IntArray(definition.rowCount)
        val spanningComponents = ArrayList<Pair<DataFormComponent, Int>>()
        components.forEach { component ->
            val row = component.field.row
            if (row in heights.indices) {
                val controlWidth = max(
                    20,
                    cellWidth * component.field.columnSpan - DataFormMetrics.CONTROL_MARGIN * 2
                )
                val measuredHeight = component.measuredRowHeight(fontRenderer, controlWidth)
                if (component.field.rowSpan == 1) {
                    heights[row] = max(heights[row], measuredHeight)
                } else {
                    spanningComponents += component to measuredHeight
                }
            }
        }

        heights.indices.forEach { row ->
            if (heights[row] == 0) {
                heights[row] = DataFormMetrics.ROW_HEIGHT
            }
        }
        spanningComponents
            .sortedWith(compareBy({ it.first.field.rowSpan }, { it.first.field.row }, { it.first.field.column }))
            .forEach { (component, measuredHeight) ->
                ensureSpannedHeight(
                    heights,
                    component.field.row,
                    component.field.rowSpan,
                    measuredHeight
                )
            }

        rowOffsets = IntArray(heights.size)
        var offset = 0
        heights.forEachIndexed { index, height ->
            rowOffsets[index] = offset
            offset += height
        }
        contentHeight = offset
    }
}

private fun ensureSpannedHeight(heights: IntArray, startRow: Int, rowSpan: Int, requiredHeight: Int) {
    val endRow = (startRow + rowSpan).coerceAtMost(heights.size)
    val actualSpan = endRow - startRow
    if (actualSpan <= 0) {
        return
    }

    val currentHeight = (startRow until endRow).sumOf { heights[it] }
    val missingHeight = requiredHeight - currentHeight
    if (missingHeight <= 0) {
        return
    }

    val heightPerRow = missingHeight / actualSpan
    val remainder = missingHeight % actualSpan
    repeat(actualSpan) { offset ->
        heights[startRow + offset] += heightPerRow + if (offset < remainder) 1 else 0
    }
}
