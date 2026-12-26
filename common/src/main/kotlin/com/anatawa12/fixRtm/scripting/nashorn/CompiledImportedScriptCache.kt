/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.scripting.nashorn

import jp.ngt.rtm.libs.nashorn.api.scripting.NashornScriptEngine
import jp.ngt.rtm.libs.nashorn.internal.runtime.Context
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

    val engines = CopyOnWriteArraySet<NashornScriptEngine>()

    val engine get() = threaded.engine

    fun makeCompiled(script: String, fileName: String): CompiledScript = threaded.makeCompiled(script, fileName)

    fun makeCompiled(engine: NashornScriptEngine?, script: String, fileName: String): CompiledScript =
        threadedByEngine(engine).makeCompiled(script, fileName)

    fun load() {
        // load
    }

    private val contextField by lazy {
        NashornScriptEngine::class.java.getDeclaredField("nashornContext").apply { isAccessible = true }
    }
    private val classCacheField by lazy {
        Context::class.java.getDeclaredField("classCache").apply { isAccessible = true }
    }

    /**
     * Empties Nashorn's own cache of compiled scripts (the last 50 of every engine). The call sites of a compiled
     * script remember the globals it last ran in, and with them the models of those globals; the cache lets go of a
     * script only when memory runs short. Scripts in use are not affected, a later one is compiled again.
     * Waits for a compile that is running: not for the game threads.
     */
    fun forgetCompiled() {
        for (engine in engines) {
            val context = contextField.get(engine)
            // Context#compile, the only user of the cache, holds the same lock
            synchronized(context) {
                (classCacheField.get(context) as MutableMap<*, *>?)?.clear()
            }
        }
    }

    private class Threaded {
        // the same engine as jp.ngt.ngtlib.io.ScriptUtil#doScript makes, so a script reads the same in every
        //  scripting mode
        val engine = jp.ngt.ngtlib.io.ScriptUtil.newEngine() as NashornScriptEngine

        init {
            engines.add(engine)
            threadedByEngine[engine] = this
        }

        fun makeCompiled(script: String, fileName: String): CompiledScript {
            engine.context.setAttribute("javax.script.filename", fileName, ScriptContext.ENGINE_SCOPE)
            val compile = engine.compile(script)
            engine.context.removeAttribute("javax.script.filename", ScriptContext.ENGINE_SCOPE)
            return compile
        }

    }
}
// */
