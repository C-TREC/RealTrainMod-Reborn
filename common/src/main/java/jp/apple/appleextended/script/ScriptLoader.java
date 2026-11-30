/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2026 Applepie and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, licensed under the GNU Lesser General Public License version 3
 *  * (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.script;

import tw.com.c_trec.rtmr.fixrtm.scripting.FIXScriptUtil;

import javax.script.ScriptEngine;

/**
 * The script loader of the model sets (render / server / GUI / sound scripts).
 * port (user decision 2026-11-28): AppleExtended's Groovy scripts (".groovy", compiled by the bundled Groovy 4 runtime)
 * are not supported any more; no RTM 1.7.10 / 1.12.2 or KaizPatchX pack uses them. A ".groovy" script path fails to
 * load like a broken script: the model set is skipped and listed in the load report, the game goes on.
 */
public final class ScriptLoader {

    private ScriptLoader() {
    }

    public static ScriptEngine load(String scriptPath) {
        if (scriptPath == null) {
            return null;
        }

        if (scriptPath.endsWith(".groovy")) {
            throw new RuntimeException("Groovy scripts are not supported: " + scriptPath);
        }
        return FIXScriptUtil.getScriptAndDoScript(scriptPath);
    }
}
