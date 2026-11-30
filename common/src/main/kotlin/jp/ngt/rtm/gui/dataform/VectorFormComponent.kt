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

// KaizPatchX behavior (user decision 2026-11-11): K VectorFormComponent.kt (DataForm GUI), on the port's 1.12 GUI compat layer.

import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import jp.ngt.rtm.modelpack.cfg.DataFormField
import jp.ngt.rtm.modelpack.cfg.ResourceConfig
import jp.ngt.rtm.modelpack.state.DataEntry
import jp.ngt.rtm.modelpack.state.DataType
import jp.ngt.rtm.modelpack.state.DataTypeHandlers
import tw.com.c_trec.rtmr.compat.gui.GuiButton
import tw.com.c_trec.rtmr.compat.gui.GuiTextField

@Environment(EnvType.CLIENT)
internal class VectorFormComponent(
    override val field: DataFormField,
    private val definition: ResourceConfig.DMInitValue,
    currentEntry: DataEntry<*>?
) : DataFormValueComponent<String> {
    private var value = currentEntry
        ?.takeIf { it.type == DataType.VEC }
        ?.toString()
        ?: definition.value.orEmpty()
    private var input: VectorFormInput? = null
    private val mutableLabels = ArrayList<DataFormLabel>(1)

    override val rowHeight: Int = DataFormMetrics.ROW_HEIGHT
    override val labels: List<DataFormLabel>
        get() = mutableLabels
    override val textFields: List<GuiTextField>
        get() = input?.fields.orEmpty()

    override fun build(context: DataFormBuildContext) {
        input = null
        mutableLabels.clear()
        context.addMainLabel("${field.resolvedLabel()} (X / Y / Z)", mutableLabels)

        val controlY = context.localY + DataFormMetrics.LABEL_HEIGHT
        if (!context.isControlVisible(controlY, DataFormMetrics.CONTROL_HEIGHT)) {
            return
        }
        input = context.createVectorInput(
            context.guiLeft + context.localX + DataFormMetrics.CONTROL_MARGIN,
            context.guiTop + controlY,
            context.controlWidth,
            parseVector(value)
                ?: parseVector(definition.value)
                ?: listOf("0", "0", "0")
        )
    }

    override fun syncValue() {
        input?.fields?.let { fields ->
            value = fields.joinToString(" ") { it.text.trim() }
        }
    }

    override val fieldValue: String
        get() = value

    override fun createEntry(value: String): DataEntry<*> =
        DataTypeHandlers.get(DataType.VEC).parse(value, definition, 0)

    override fun handleButton(button: GuiButton): DataFormActionResult? {
        val currentInput = input ?: return null
        if (button.id != currentInput.pasteButtonId) {
            return null
        }
        currentInput.pasteClipboard()
        return DataFormActionResult()
    }
}
