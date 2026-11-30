/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.scripting.nashorn

import com.anatawa12.fixRtm.utils.DigestUtils
import jp.ngt.rtm.libs.nashorn.api.scripting.NashornScriptEngine
import jp.ngt.rtm.libs.nashorn.api.scripting.NashornScriptEngineFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import javax.script.CompiledScript
import javax.script.ScriptContext

//*
object CompiledImportedScriptCache {
    private val local = ThreadLocal.withInitial { Threaded() }
    private val threaded get() = local.get()!!
    private val threadedByEngine = ConcurrentHashMap<NashornScriptEngine, Threaded>()

    private fun threadedByEngine(engine: NashornScriptEngine?): Threaded {
        if (engine == null) return threaded
        else return threadedByEngine[engine] ?: throw IllegalArgumentException("the engine is not threaded")
    }

    val engineFactory = NashornScriptEngineFactory()
    val engines = CopyOnWriteArraySet<NashornScriptEngine>()

    val engine get() = threaded.engine

    fun makeCompiled(script: String, fileName: String): CompiledScript = threaded.makeCompiled(script, fileName)

    fun makeCompiled(engine: NashornScriptEngine?, script: String, fileName: String): CompiledScript =
        threadedByEngine(engine).makeCompiled(script, fileName)

    fun load() {
        // load
    }

    private class Threaded {
        // port: the class loader of the mod (Knot), as jp.ngt.ngtlib.io.ScriptUtil#doScript: Nashorn looks up script
        //  classes and the legacy name linker (META-INF/services) through it. Default options (no -doe / es6) as in 1.12.
        val engine = engineFactory.getScriptEngine(jp.ngt.ngtlib.io.ScriptUtil::class.java.classLoader) as NashornScriptEngine

        init {
            engines.add(engine)
            threadedByEngine[engine] = this
        }

        private val compiledScripts = mutableMapOf<String, CompiledScript>()

        fun makeCompiled(script: String, fileName: String): CompiledScript {
            engine.context.setAttribute("javax.script.filename", fileName, ScriptContext.ENGINE_SCOPE)
            val compile = engine.compile(script)
            compiledScripts[DigestUtils.sha1Hex(script)] = compile
            engine.context.removeAttribute("javax.script.filename", ScriptContext.ENGINE_SCOPE)
            return compile
        }

    }
}
// */
