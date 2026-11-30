/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.scripting.sai

import com.anatawa12.fixRtm.caching.ModelPackBasedCache
import com.anatawa12.fixRtm.fixCacheDir
import com.anatawa12.fixRtm.io.FIXModelPack
import com.anatawa12.fixRtm.io.FIXResource
import com.anatawa12.fixRtm.scripting.ExecutedScript
import com.anatawa12.fixRtm.scripting.IScriptRuntime
import com.anatawa12.fixRtm.utils.DigestUtils
import com.anatawa12.sai.Script
import com.anatawa12.sai.ScriptableObject
import com.anatawa12.sai.TopLevel
import jp.ngt.ngtlib.io.ResourceLocationCustom
import net.minecraft.resources.ResourceLocation

object SaiScriptRuntimeImpl : IScriptRuntime<Script, FIXSaiScriptEngine> {
    /**
     * port: fixRTM's cache of the executed scope (top-level code not run again on the next start) is off unless
     * -Dfixrtm.sai.scopeCache=true: a restored scope skips the script's top-level side effects and keeps only what
     * serializes, so scripts would not behave as under Nashorn. The compiled classes are cached either way.
     */
    private val scopeCache = java.lang.Boolean.getBoolean("fixrtm.sai.scopeCache")

    override fun getCachedEngine(
        filePath: ResourceLocation,
        resource: FIXResource,
        dependencies: Map<ResourceLocation, String>,
    ): FIXSaiScriptEngine? {
        if (!scopeCache) return null
        return getScriptAndDoScriptByCache(filePath, resource.pack, makeDependenciesData(dependencies))
            ?.let { scope ->
                // port addition (per-pack KaizPatchX persona): the restored global of a script of this pack
                tw.com.c_trec.rtmr.compat.script.PackPersona.bind(scope, resource.pack.file.name)
                FIXSaiScriptEngine().also { it.scope = scope }
            }
    }

    override fun compile(script: String, fileName: String, engine: FIXSaiScriptEngine?): Script = usingContext {
        return ScriptCompiledClassCache.compile(script, fileName)
    }

    override fun exec(script: Script): FIXSaiScriptEngine {
        val engine = FIXSaiScriptEngine()
        usingContext { cx ->
            val scope = makeNewScope()
            // port addition (per-pack KaizPatchX persona): this script's own global, before its top-level code runs
            tw.com.c_trec.rtmr.compat.script.PackPersona.bind(scope, tw.com.c_trec.rtmr.compat.script.PackPersona.loadingPack())

            script.exec(cx, scope)

            engine.scope = scope
        }

        return engine
    }

    override fun cache(
        pack: FIXModelPack,
        filePath: ResourceLocation,
        dependencies: Map<ResourceLocation, String>,
        engine: FIXSaiScriptEngine,
    ) {
        if (!scopeCache) return
        ExecutedScriptCache.add(pack, filePath, makeExecutedScript(makeDependenciesData(dependencies), engine.scope))
    }

    val baseScope = usingContext {
        val scope = TopLevel()

        it.initStandardObjects(scope)

        ImportScriptSaiFunctionImpl.init(scope)
        // port: Nashorn's Java object (Java.type / from / to / extend ...), which pack scripts use (1.12: not defined)
        tw.com.c_trec.rtmr.compat.script.SaiCompat.defineJava(it, scope)

        scope.sealObject()

        scope
    }

    ////////////////////////////////////////////////////////////////

    private fun makeNewScope(): ScriptableObject = usingContext {
        ScriptCompiledClassCache.initContext(it)

        // port: mozilla_compat's importPackage / importClass as the Nashorn path has them (SaiCompat.ScriptScope)
        val scope = tw.com.c_trec.rtmr.compat.script.SaiCompat.ScriptScope(it)
        scope.prototype = baseScope
        return scope
    }

    private fun makeNewScopeWithCache(cache: ExecutedScript): ScriptableObject? = usingContext {
        ScriptCompiledClassCache.initContext(it)

        return cache.getScope(baseScope)
    }

    private fun makeExecutedScript(dependencies: Map<String, ByteArray>, scope: ScriptableObject): ExecutedScript =
        usingContext {
            ScriptCompiledClassCache.initContext(it)

            return ExecutedScript(dependencies, scope, baseScope)
        }

    private fun getScriptAndDoScriptByCache(
        filePath: ResourceLocation,
        pack: FIXModelPack,
        dependencies: Map<String, ByteArray>,
    ): ScriptableObject? {
        val cache = ExecutedScriptCache.getScript(pack, filePath) ?: return null

        // verify cache
        if (cache.dependencies.keys != dependencies.keys) return null

        for ((name, hash) in dependencies) {
            if (!cache.dependencies[name]!!.contentEquals(hash)) return null
        }

        // load cache

        val newScope = makeNewScopeWithCache(cache)
        if (newScope == null) {
            ExecutedScriptCache.discord(pack, filePath)
        }
        return newScope
    }

    private fun makeDependenciesData(dependencies: Map<ResourceLocation, String>): Map<String, ByteArray> {
        val data = mutableMapOf<String, ByteArray>()
        for ((name, script) in dependencies) {
            data[name.toString()] = DigestUtils.sha1(script)
        }
        return data
    }
}

object ExecutedScriptCache {
    private val cache = ModelPackBasedCache(
        fixCacheDir.resolve("excluded-script"),
        0x0000 to ExecutedScript.Serializer
    )

    fun getScript(pack: FIXModelPack, filePath: ResourceLocation): ExecutedScript? {
        return cache.get(pack, DigestUtils.sha1Hex(filePath.toString()), ExecutedScript.Serializer)
    }

    fun add(pack: FIXModelPack, filePath: ResourceLocation, executedScript: ExecutedScript) {
        cache.put(pack, DigestUtils.sha1Hex(filePath.toString()), executedScript)
    }

    fun discord(pack: FIXModelPack, filePath: ResourceLocation) {
        cache.discord(pack, DigestUtils.sha1Hex(filePath.toString()))
    }

    fun load() {}
}


