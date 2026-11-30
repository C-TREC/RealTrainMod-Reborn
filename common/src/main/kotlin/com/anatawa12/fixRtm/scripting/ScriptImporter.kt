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
        val script = FIXFileLoader.getInputStream(scriptPath).reader().use { it.readText() }
        return getAllDependenceScripts(scriptPath, script)
    }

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

    fun preprocessScript(rawScript: String): String {
        return jsIncludePath.replace(rawScript) { result ->
            """;$importScriptFunctionName("${ScriptRuntime.escapeString(result.groupValues[1])}");"""
        }
    }
}
