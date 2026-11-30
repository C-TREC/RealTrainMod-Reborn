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

package jp.ngt.ngtlib.io;

import tw.com.c_trec.rtmr.fixrtm.scripting.FIXScriptUtil;
import jp.ngt.rtm.libs.nashorn.api.scripting.NashornScriptEngineFactory;
import net.minecraft.resources.ResourceLocation;

import javax.script.*;
import java.io.IOException;

public final class ScriptUtil {
    private static ScriptEngineManager SEM;

    private static void init() {
        // port: 1.12.2 added "jdk.nashorn." to the LaunchClassLoader exclusions here; Fabric has no launchwrapper.

        SEM = new ScriptEngineManager(null);
    }

    private static void showScripts(ScriptEngineManager mng) {
        NGTLog.debug("SEF");
        for (ScriptEngineFactory factory : mng.getEngineFactories()) {
            System.out.println("Engine name: " + factory.getEngineName());
            System.out.println("Engine version: " + factory.getEngineVersion());
            System.out.println("Language name: " + factory.getLanguageName());
            System.out.println("Language version: " + factory.getLanguageVersion());

            for (String extension : factory.getExtensions()) {
                System.out.println("Extension: " + extension);
            }
            for (String mimeType : factory.getMimeTypes()) {
                System.out.println("MimeType: " + mimeType);
            }
            for (String name : factory.getNames()) {
                System.out.println("Short name: " + name);
            }
            System.out.println();
        }
    }

    public static ScriptEngine doScript(String s) {
        return doScript(s, null);
    }

    public static ScriptEngine doScript(String s, String fileName) {
        // port addition (per-pack KaizPatchX persona, PackPersona): the pack the script file was loaded from (fixRTM's
        // getScriptAndDoScript sets it while it sets a script up, else looked up by the file name)
        String pack = tw.com.c_trec.rtmr.compat.script.PackPersona.loadingPack();
        return doScript(s, fileName, pack != null ? pack : tw.com.c_trec.rtmr.compat.script.PackPersona.packOf(fileName));
    }

    /**
     * port addition: {@link #doScript(String, String)} for a script of the pack {@code packName} (its file / folder
     * name; null = none): the engine's global is marked for the per-pack KaizPatchX persona before the script runs
     */
    public static ScriptEngine doScript(String s, String fileName, String packName) {
        if (SEM == null) {
            init();
        }

        com.anatawa12.fixRtm.ngtlib.io.ScriptUtil.INSTANCE.prepareSystemProperty();
        ScriptEngine se = new NashornScriptEngineFactory().getScriptEngine(new String[]{"-doe", "--language=es6"}, ScriptUtil.class.getClassLoader());
        tw.com.c_trec.rtmr.compat.script.PackPersona.bindNashorn(se.getBindings(ScriptContext.ENGINE_SCOPE), packName);

        try {
            se.eval("load(\"nashorn:mozilla_compat.js\");");
            se.eval(s);
            if (fileName != null)
                se.put(FIXScriptUtil.SCRIPT_NAME_PROPERTY, fileName);
            return se;
        } catch (ScriptException e) {
            throw new RuntimeException("Script exec error: " + fileName, e);
        }
    }

    public static CompiledScript compile(ScriptEngine engine, ResourceLocation resource) {
        try {
            String script = NGTText.getText(resource, true);
            CompiledScript compiledScript = ((Compilable) engine).compile(script);
            compiledScript.eval();
            return compiledScript;
        } catch (IOException e) {
            throw new RuntimeException("Script load error : " + resource.getPath(), e);
        } catch (ScriptException e) {
            throw new RuntimeException("Script load error : " + resource.getPath(), e);
        }
    }

    public static Object doScriptFunction(ScriptEngine se, String func, Object... args) {
        try {
            return ((Invocable) se).invokeFunction(func, args);
        } catch (NoSuchMethodException e) {
            throw new RuntimeException("Script exec error : " + func + " in file: " + scriptName(se), e);
        } catch (ScriptException e) {
            throw new RuntimeException("Script exec error : " + func + " in file: " + scriptName(se), e);
        }
    }

    private static String scriptName(ScriptEngine engine) {
        try {
            Object name = engine.get(FIXScriptUtil.SCRIPT_NAME_PROPERTY);
            if (name == null) return null;
            return name.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    public static Object doScriptIgnoreError(ScriptEngine se, String func, Object... args) {
        try {
            return doScriptFunction(se, func, args);
        } catch (Throwable e) {
            if (e instanceof VirtualMachineError vme && !(e instanceof StackOverflowError)) throw vme;
            reportError(scriptName(se), func, e);
            return null;
        }
    }

    /**
     * port (user decision 2026-11-22): a pack script called from the game (rendering, ticking, a GUI): whatever it throws
     * (a legacy member without a mapping, a script bug, a missing function) is reported once and fallback returned; it
     * never reaches the game loop (1.12 crashed the game on a render script error)
     */
    public static Object callSafely(ScriptEngine se, String func, Object fallback, Object... args) {
        if (se == null) return fallback;
        try {
            Object r = doScriptFunction(se, func, args);
            return r != null ? r : fallback;
        } catch (Throwable e) {
            if (e instanceof VirtualMachineError vme && !(e instanceof StackOverflowError)) throw vme;
            reportError(scriptName(se), func, e);
            return fallback;
        }
    }

    private static final org.apache.logging.log4j.Logger SCRIPT_LOG = org.apache.logging.log4j.LogManager.getLogger("RTM Script");
    /** errors reported (script + function + message), how often each came again */
    private static final java.util.Map<String, int[]> REPORTED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * a script error: the first of its kind (script, function, message) logged with its cause, then only counted (every
     * 1000th noted), so a script failing each frame does not flood the log
     */
    public static void reportError(String script, String func, Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String msg = String.valueOf(root.getMessage());
        String key = script + "#" + func + "#" + msg;
        int[] n = REPORTED.computeIfAbsent(key, k -> new int[1]);
        int c = ++n[0];
        if (c == 1) {
            SCRIPT_LOG.error("Script error in {} ({}): {} - skipped, the game goes on (repeats of this error are not logged)", script, func, msg, e);
        } else if (c % 1000 == 0) {
            SCRIPT_LOG.warn("Script error in {} ({}) happened {} times: {}", script, func, c, msg);
        }
    }

    /** how many times an error of this script / function was reported (self test) */
    public static int reportedCount(String script, String func) {
        int n = 0;
        for (java.util.Map.Entry<String, int[]> e : REPORTED.entrySet()) {
            if (e.getKey().startsWith(script + "#" + func + "#")) n += e.getValue()[0];
        }
        return n;
    }

    public static Object getScriptField(ScriptEngine se, String fieldName) {
        return se.get(fieldName);
    }

}