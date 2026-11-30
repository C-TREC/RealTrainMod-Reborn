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

// KaizPatchX behavior (user decision 2026-11-11): K VectorFormInput.kt (DataForm GUI), on the port's 1.12 GUI compat layer.

import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import tw.com.c_trec.rtmr.compat.gui.GuiScreen
import tw.com.c_trec.rtmr.compat.gui.GuiTextField
import kotlin.math.max
import kotlin.math.min

@Environment(EnvType.CLIENT)
internal class VectorFormInput(
    val fields: List<GuiTextField>,
    val pasteButtonId: Int
) {
    fun pasteClipboard(): Boolean {
        val components = parseClipboardVector(GuiScreen.getClipboardString()) ?: return false
        fields.forEachIndexed { index, field ->
            field.text = components[index]
        }
        return true
    }
}

@Environment(EnvType.CLIENT)
internal fun DataFormBuildContext.createVectorInput(
    x: Int,
    y: Int,
    width: Int,
    components: List<String>
): VectorFormInput {
    val minimumFieldsWidth = DataFormMetrics.VECTOR_COMPONENT_COUNT +
            DataFormMetrics.VECTOR_FIELD_GAP * (DataFormMetrics.VECTOR_COMPONENT_COUNT - 1)
    val pasteGap = min(
        DataFormMetrics.VECTOR_FIELD_GAP,
        max(0, width - minimumFieldsWidth - 1)
    )
    val buttonWidth = min(
        DataFormMetrics.VECTOR_PASTE_BUTTON_WIDTH,
        max(1, width - minimumFieldsWidth - pasteGap)
    )
    val fieldsWidth = max(1, width - buttonWidth - pasteGap)
    val fields = createVectorFields(x, y, fieldsWidth, components)
    val buttonId = allocateControlId()
    addButton(
        createButton(
            buttonId,
            x + width - buttonWidth,
            y,
            buttonWidth,
            DataFormMetrics.CONTROL_HEIGHT,
            DataFormMetrics.VECTOR_PASTE_BUTTON_TEXT
        )
    )
    return VectorFormInput(fields, buttonId)
}

internal fun parseClipboardVector(value: String?): List<String>? {
    val groups = value
        ?.let(CLIPBOARD_VECTOR_REGEX::matchEntire)
        ?.groupValues
        ?: return null
    val components = if (groups[2].isNotEmpty()) {
        listOf(groups[1], groups[2], groups[3])
    } else {
        listOf(groups[1], groups[4], groups[5])
    }
    return components.takeIf { values ->
        values.all { it.toDoubleOrNull()?.isFinite() == true }
    }
}

private const val VECTOR_NUMBER_PATTERN =
    """[+-]?(?:\d+(?:\.\d*)?|\.\d+)"""

private val CLIPBOARD_VECTOR_REGEX = Regex(
    """^\s*($VECTOR_NUMBER_PATTERN)(?:\s*,\s*($VECTOR_NUMBER_PATTERN)\s*,\s*""" +
            """($VECTOR_NUMBER_PATTERN)|\s+($VECTOR_NUMBER_PATTERN)\s+""" +
            """($VECTOR_NUMBER_PATTERN))\s*$"""
)
