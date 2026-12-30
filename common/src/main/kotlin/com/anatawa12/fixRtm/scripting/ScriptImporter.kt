/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.scripting

import com.anatawa12.fixRtm.io.FIXFileLoader
import com.anatawa12.sai.ScriptRuntime
import jp.ngt.ngtlib.io.ResourceLocationCustom
import net.minecraft.resources.ResourceLocation
import java.util.concurrent.ConcurrentHashMap


object ScriptImporter {
    const val importScriptFunctionName = "__\$\$fixrtm_internal_function_importScript\$\$__"

    private val allDependenceScripts = ConcurrentHashMap<ResourceLocation, Map<ResourceLocation, String>>()

    fun getAllDependenceScripts(name: String): Map<ResourceLocation, String> {
        val scriptPath = ResourceLocationCustom(name)
        val script = readScript(scriptPath)
        return getAllDependenceScripts(scriptPath, script)
    }

    private fun readScript(scriptPath: ResourceLocation): String =
        FIXFileLoader.getInputStream(scriptPath).reader().use { it.readText() }

    fun getAllDependenceScripts(scriptPath: ResourceLocation, script: String): Map<ResourceLocation, String> {
        allDependenceScripts[scriptPath]?.let { return it }
        val dependencies = mutableMapOf<ResourceLocation, String>()
        dependencies[scriptPath] = script
        for (matchResult in jsIncludePath.findAll(script)) {
            val includeScriptName = matchResult.groupValues[1]
            dependencies += getAllDependenceScripts(includeScriptName)
        }
        allDependenceScripts[scriptPath] = dependencies
        return dependencies
    }

    private val jsIncludePath = "//include <(.+)>".toRegex()

    private val functionName = """\bfunction\s+([\w$]+)\s*\(""".toRegex()

    /**
     * An include becomes a call that runs the included script. The functions of a script exist before its first
     * statement runs, so with the call an included function would replace one of the same name written below the
     * include. RTM puts the text in place of the include, where the lower one counts: a script that has such a function
     * gets the text.
     */
    fun preprocessScript(rawScript: String): String {
        if (redefinesIncluded(rawScript)) return withIncludedText(rawScript)
        return jsIncludePath.replace(rawScript) { result ->
            """;$importScriptFunctionName("${ScriptRuntime.escapeString(result.groupValues[1])}");"""
        }
    }

    private fun redefinesIncluded(rawScript: String): Boolean = jsIncludePath.findAll(rawScript).any { include ->
        val below = functionNames(rawScript.substring(include.range.last + 1))
        below.isNotEmpty() && functionNames(includedText(include.groupValues[1])).any { it in below }
    }

    private fun functionNames(script: String): Set<String> =
        functionName.findAll(script).mapTo(HashSet()) { it.groupValues[1] }

    private fun withIncludedText(script: String): String =
        jsIncludePath.replace(script) { includedText(it.groupValues[1]) }

    private fun includedText(name: String): String = withIncludedText(readScript(ResourceLocationCustom(name)))
}
