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

package jp.ngt.mcte.editor.filter;

import jp.ngt.mcte.editor.Editor;
import jp.ngt.ngtlib.io.ScriptUtil;

import javax.script.ScriptEngine;

public class EditFilterCustom extends EditFilterBase {
    private final ScriptEngine script;
    private final String scriptText;

    public EditFilterCustom(String data) {
        this.script = ScriptUtil.doScript(data);
        this.scriptText = data;
    }

    @Override
    public void init(Config par1) {
        super.init(par1);
        ScriptUtil.callSafely(this.script, "initFilter", null, par1); // port: a failing filter script is reported, not thrown
    }

    @Override
    public String getFilterName() {
        return String.valueOf(ScriptUtil.callSafely(this.script, "getFilterName", "custom"));
    }

    @Override
    public boolean edit(Editor editor) {
        return Boolean.TRUE.equals(ScriptUtil.callSafely(this.script, "edit", Boolean.FALSE, editor, this));
    }

    public String getScriptText() {
        return this.scriptText;
    }
}