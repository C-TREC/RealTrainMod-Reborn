/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

@file:JvmName("FIXScriptUtil")
@file:JvmMultifileClass

package tw.com.c_trec.rtmr.fixrtm.scripting

import com.anatawa12.fixRtm.scripting.IScriptRuntime
import com.anatawa12.fixRtm.scripting.ScriptImporter

import com.anatawa12.fixRtm.asm.config.MainConfig
import com.anatawa12.fixRtm.io.FIXFileLoader
import com.anatawa12.fixRtm.scripting.nashorn.NashornScriptRuntimeImpl
import com.anatawa12.fixRtm.scripting.sai.SaiScriptRuntimeImpl
import jp.ngt.ngtlib.io.ResourceLocationCustom
import jp.ngt.rtm.modelpack.ModelPackManager
import javax.script.ScriptEngine

val scriptRuntime: IScriptRuntime<*, *> by lazy {
    // port: lazy (1.12: initialized with the FIXScriptUtil facade class) so that the sai runtime and its caches are
    //  only created when that mode is selected; the selected runtime is the same.
    when (MainConfig.scriptingMode) {
        MainConfig.ScriptingMode.CacheWithSai -> SaiScriptRuntimeImpl
        MainConfig.ScriptingMode.BetterWithNashorn -> NashornScriptRuntimeImpl
        MainConfig.ScriptingMode.UseRtmNormal -> IScriptRuntime.AssertingRuntime
    }
}

@Suppress("unused")
fun ModelPackManager.getScriptAndDoScript(fileName: String): ScriptEngine =
    tw.com.c_trec.rtmr.fixrtm.scripting.getScriptAndDoScript(fileName)

@Suppress("unused")
fun getScriptAndDoScript(fileName: String): ScriptEngine {
    return if (MainConfig.useOurScripting) {
        getScriptAndDoScript(scriptRuntime, fileName)
    } else {
        jp.ngt.ngtlib.io.ScriptUtil.doScript(ModelPackManager.INSTANCE.getScript(fileName), fileName)
    }
}

@Suppress("unused")
fun <CompiledScript, Engine : ScriptEngine> getScriptAndDoScript(
    runtime: IScriptRuntime<CompiledScript, Engine>,
    fileName: String,
): ScriptEngine {
    // port: ResourceLocationCustom (1.12 ResourceLocation accepted any pack path)
    val filePath = ResourceLocationCustom(fileName)
    val resource = FIXFileLoader.getResource(filePath)
    val scriptStr = resource.inputStream.reader().use { it.readText() }
    val dependencies = ScriptImporter.getAllDependenceScripts(filePath, scriptStr)

    // port addition (per-pack KaizPatchX persona): the runtime marks the script's global for its pack while setting it up
    val previousPack = tw.com.c_trec.rtmr.compat.script.PackPersona.loading(resource.pack.file.name)
    val cached: Engine?
    val engine: Engine
    try {
        cached = runtime.getCachedEngine(filePath, resource, dependencies)
        engine = cached ?: runtime.exec(
            // then evalute
            runtime.compile(filePath, scriptStr, resource.pack)
        )
    } finally {
        tw.com.c_trec.rtmr.compat.script.PackPersona.loadingDone(previousPack)
    }
    if (cached != null) return cached
    engine.put(SCRIPT_NAME_PROPERTY, fileName)

    // add to cache

    runtime.cache(resource.pack, filePath, dependencies, engine)

    return engine
}
