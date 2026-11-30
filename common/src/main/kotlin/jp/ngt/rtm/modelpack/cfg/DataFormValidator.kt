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

package jp.ngt.rtm.modelpack.cfg

import jp.ngt.rtm.modelpack.state.DataEntry
import jp.ngt.rtm.modelpack.state.DataType
import jp.ngt.rtm.modelpack.state.DataTypeHandlers

// KaizPatchX behavior (user decision 2026-11-11): K DataFormValidator.kt, unchanged.
data class ValidatedDataFormValue(
    val key: String,
    val entry: DataEntry<*>
)

data class DataFormValidationResult(
    val values: List<ValidatedDataFormValue> = emptyList(),
    val error: String? = null
) {
    val isValid: Boolean
        get() = error == null
}

object DataFormValidator {
    @JvmStatic
    fun validate(
        form: DataFormConfig?,
        input: Map<String, DataEntry<*>>
    ): DataFormValidationResult {
        if (form == null || !form.isValid) {
            return invalid("form definition is not valid")
        }

        val fields = form.getValueFieldList()
        val expectedKeys = fields.map { it.resolvedKey() }.toSet()
        if (input.keys != expectedKeys) {
            return invalid("Field keys do not match the form definition")
        }

        val values = ArrayList<ValidatedDataFormValue>(fields.size)
        for (field in fields) {
            val key = field.resolvedKey()
            val inputValue = input[key] ?: return invalid("Missing field: $key")
            val definition = form.getDefaultValue(key) ?: return invalid("Missing default value: $key")
            val type = DataType.getType(definition.type) ?: return invalid("Unknown field type: $key")
            if (inputValue.type != type) {
                return invalid("Field type does not match the form definition: $key")
            }
            if (type != DataType.LIST && inputValue.toString().length > DataFormConfig.MAX_SCALAR_VALUE_LENGTH) {
                return invalid("Field value is too long: $key")
            }
            val handler = DataTypeHandlers.get(type)
            val error = handler.validateConstraints(definition) ?: handler.validateEntry(inputValue, definition)
            if (error != null) {
                return invalid("$error: $key")
            }
            values += ValidatedDataFormValue(key, inputValue)
        }
        return DataFormValidationResult(values)
    }

    private fun invalid(error: String) = DataFormValidationResult(error = error)
}
