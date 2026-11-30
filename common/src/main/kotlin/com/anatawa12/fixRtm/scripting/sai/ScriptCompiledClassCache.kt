/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.scripting.sai

import com.anatawa12.fixRtm.Loggers
import com.anatawa12.fixRtm.fixCacheDir
import com.anatawa12.fixRtm.mkParent
import com.anatawa12.fixRtm.utils.DigestUtils
import com.anatawa12.sai.CompilerEnvirons
import com.anatawa12.sai.Context
import com.anatawa12.sai.Script
import com.anatawa12.sai.classfile.ClassFileWriter
import com.anatawa12.sai.optimizer.ClassCompiler
import com.anatawa12.sai.tools.ToolErrorReporter
import java.io.IOException
import java.util.*
import java.util.concurrent.ConcurrentHashMap

object ScriptCompiledClassCache {
    private val compiledClasses = fixCacheDir.resolve("script-compiled-class")

    private val reporter = ToolErrorReporter(true)
    private val compilerEnv = CompilerEnvirons()
    private val compiler = ClassCompiler(compilerEnv)
    private val compileds = ConcurrentHashMap<String, ByteArray>()
    // port: scripts that run interpreted (too large to compile), by class name; compiled once per session
    private val interpreted = ConcurrentHashMap<String, Script>()
    private val basePackage = "com.anatawa12.fixRtm.scripting.compiled.c_"

    init {
        compilerEnv.errorReporter = reporter
        compilerEnv.optimizationLevel = 9
    }

    fun compile(source: String, filename: String): Script {
        val className = getClassName(source, filename)
        interpreted[className]?.let { return it }
        try {
            return Loader.loadClass(className).newInstance() as Script
        } catch (e: ClassNotFoundException) {
        } catch (e: NoClassDefFoundError) {
        } catch (e: ClassCastException) {
        }
        val classFiles = try {
            compiler.compileToClassFiles(source, filename, 1, className)
        } catch (e: ClassFileWriter.ClassFileFormatException) {
            // port: a script too large for one JVM method ("too big jump offset", ...) runs in sai's interpreter, as
            //  Rhino's own Context.compileString does in that case (1.12: the model set failed); not cached on disk
            Loggers.getLogger("ScriptCompiledClassCache").info("{}: {}; interpreted (not compiled)", filename, e.message)
            return usingContext { cx ->
                val level = cx.optimizationLevel
                cx.optimizationLevel = -1
                try {
                    cx.compileString(source, filename, 1, null).also { interpreted[className] = it }
                } finally {
                    cx.optimizationLevel = level
                }
            }
        }
        processCompiled(classFiles).also {
            compileds.putAll(it)
            for ((name, classFile) in it) {
                val hashPart = name.replace('.', '/')
                compiledClasses.resolve("$hashPart.class").mkParent().writeBytes(classFile)
            }
        }

        val clazz = Loader.loadClass(className)
        check(Script::class.java.isAssignableFrom(clazz)) { "compiled code is not Script type" }
        return clazz.newInstance() as Script
    }

    private fun processCompiled(compileToClassFiles: Array<Any>) = compileToClassFiles
        .asSequence()
        .chunked(2)
        .map { (name, code) -> name as String to code as ByteArray }
        .toMap()

    private fun getClassName(source: String, @Suppress("UNUSED_PARAMETER") filename: String): String {
        return basePackage + DigestUtils.sha1Hex(source)
    }

    fun initContext(it: Context) {
        it.applicationClassLoader = Loader
    }

    object Loader : ClassLoader(Loader::class.java.classLoader) {
        val invalids = Collections.newSetFromMap<String>(ConcurrentHashMap())

        /**
         * port (load-time optimization, same result; see ScriptClassLookup): names the parent loader did not find.
         * importPackage / Packages lookups are mostly misses, and Knot searches every mod jar for each of them.
         * Compiled script classes are never remembered (they are defined after a first miss).
         */
        private val missing = Collections.newSetFromMap<String>(ConcurrentHashMap())

        override fun loadClass(name: String?, resolve: Boolean): Class<*> {
            if (name in invalids || name in missing)
                throw ClassNotFoundException(name)
            // port: 1.7.10 / 1.12.2 class names used by pack scripts (Nashorn gets them from NashornContextMixin). Rhino
            //  resolves Packages.x.y.Z with this loader's loadClass, so the class under its 1.20 name is returned here.
            if (name != null) tw.com.c_trec.rtmr.compat.script.LegacyClassAliases.resolve(name)?.let { return it }
            val loaded = try {
                super.loadClass(name, resolve)
            } catch (e: ClassNotFoundException) {
                if (name != null && !name.startsWith(basePackage)) missing.add(name)
                throw e
            }
            if (loaded.name != name) {
                invalids.add(name)
                Loggers.getLogger("ScriptCompiledClassCache.Loader").trace("loaded.name != name: $name")
                throw ClassNotFoundException(name)
            }
            return loaded
        }

        override fun findClass(name: String): Class<*> {
            val hashPart = name.replace('.', '/')
            val bytes = compileds[name] ?: try {
                compiledClasses.resolve("$hashPart.class").readBytes()
            } catch (e: IOException) {
                throw ClassNotFoundException(name)
            }
            val clazz = try {
                defineClass(name, bytes, 0, bytes.size)
            } catch (e: ClassFormatError) {
                throw ClassNotFoundException(name)
            }
            if (Script::class.java.isAssignableFrom(clazz)) {
                @Suppress("UNCHECKED_CAST")
                loadScriptClass(clazz as Class<out Script>)
            }
            return clazz
        }

        private fun loadScriptClass(clazz: Class<out Script>) {
            try {
                val m = clazz.getDeclaredMethod("_reInit", Context::class.java)
                m.isAccessible = true
                usingContext { m.invoke(null, it) }
            } catch (e: NoSuchMethodException) {
                // no method is ignore
            }
        }
    }
}

