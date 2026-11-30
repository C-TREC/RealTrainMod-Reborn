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

// KaizPatchX behavior (user decision 2026-11-11): K DataFormControls.kt (DataForm GUI), on the port's 1.12 GUI compat layer.

import jp.ngt.rtm.modelpack.cfg.DataFormConfig
import jp.ngt.rtm.modelpack.cfg.DataFormValidator
import jp.ngt.rtm.modelpack.state.DataEntry
import tw.com.c_trec.rtmr.compat.gui.GuiButton
import tw.com.c_trec.rtmr.compat.gui.GuiTextField
import net.minecraft.client.resources.language.I18n

internal data class DataFormSubmission(
    val entries: Map<String, DataEntry<*>> = emptyMap(),
    val error: String? = null
) {
    val isValid: Boolean
        get() = error == null
}

internal object DataFormControls {
    fun footerButtons(guiLeft: Int, guiTop: Int, width: Int, height: Int): List<GuiButton> {
        val halfWidth = (width - DataFormMetrics.GRID_PADDING * 3) / 2
        return listOf(
            GuiButton(
                DataFormMetrics.APPLY_BUTTON_ID,
                guiLeft + DataFormMetrics.GRID_PADDING,
                guiTop + height - DataFormMetrics.FOOTER_BUTTON_OFFSET,
                halfWidth,
                DataFormMetrics.BUTTON_HEIGHT,
                I18n.get("gui.done")
            ),
            GuiButton(
                DataFormMetrics.CANCEL_BUTTON_ID,
                guiLeft + DataFormMetrics.GRID_PADDING * 2 + halfWidth,
                guiTop + height - DataFormMetrics.FOOTER_BUTTON_OFFSET,
                halfWidth,
                DataFormMetrics.BUTTON_HEIGHT,
                I18n.get("gui.cancel")
            )
        )
    }

    fun validate(
        definition: DataFormConfig?,
        components: Collection<DataFormComponent>
    ): DataFormSubmission {
        val entries = LinkedHashMap<String, DataEntry<*>>(components.size)
        components.filterIsInstance<DataFormValueComponent<*>>().forEach { component ->
            try {
                entries[component.key] = component.entry
            } catch (_: RuntimeException) {
                return DataFormSubmission(error = "Invalid value: ${component.key}")
            }
        }
        val validation = DataFormValidator.validate(definition, entries)
        if (!validation.isValid) {
            return DataFormSubmission(error = validation.error)
        }
        return DataFormSubmission(
            validation.values.associateTo(LinkedHashMap()) { it.key to it.entry }
        )
    }

    fun focusNextTextField(fields: List<GuiTextField>) {
        val currentIndex = fields.indexOfFirst { it.isFocused }
        fields.forEach { it.isFocused = false }
        val next = fields[(currentIndex + 1).mod(fields.size)]
        next.isFocused = true
        next.cursorPosition = next.text.length
    }
}
