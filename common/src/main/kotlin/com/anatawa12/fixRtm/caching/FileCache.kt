/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.caching

import com.anatawa12.fixRtm.mkParent
import java.io.*
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService

class FileCache<TValue>(
    private val baseDir: File,
    private val baseDigest: String,
    private val executor: ExecutorService,
    private val serialize: (OutputStream, TValue) -> Unit,
    private val deserialize: (InputStream) -> TValue,
    private val withTwoCharDir: Boolean = true,
) {
    private val cache = ConcurrentHashMap<String, TValue>()
    private var writings = Collections.newSetFromMap<String>(ConcurrentHashMap())
    // port (memory): values already returned by getCachedValue are not kept in [cache] (see getCachedValue)
    private val handedOut = Collections.newSetFromMap<String>(ConcurrentHashMap())
    private val baseDigestFile = baseDir.resolve("base-digest")
    val cacheDiscarded: Boolean

    init {
        if (!baseDir.exists() || !baseDigestFile.exists()) {
            cacheDiscarded = false
        } else if (baseDigest != baseDigestFile.readText()) {
            cacheDiscarded = true
            baseDir.deleteRecursively()
            baseDir.mkdirs()
            baseDir.resolve("base-digest").writeText(baseDigest)
        } else {
            cacheDiscarded = false
        }
    }

    fun loadAll() {
        baseDir.listFiles()
            ?.asSequence().orEmpty()
            .let { filesInBaseDir ->
                if (withTwoCharDir) {
                    filesInBaseDir
                        .filter { it.isDirectory }
                        .filter { isHex2(it.name) }
                        .flatMap { it.listFiles()?.asSequence().orEmpty() }
                } else {
                    filesInBaseDir
                }
            }
            .filter { it.isFile }
            .filter { isHex40(it.name) }
            .forEach { file ->
                executor.submit {
                    if (cache[file.name] == null && file.name !in handedOut)
                        readCache(file, file.name)
                }
            }
    }

    private fun getCacheValue(sha1: String) = cache[sha1]

    /**
     * port (memory): 1.12 kept every value in [cache] for the whole session, so a model handed to a model set stayed
     * referenced twice and a model of every cached file stayed in memory. Here a value is removed from [cache] when it is
     * returned; asking again reads the same file again (equal value; 1.12 returned the same instance).
     */
    fun getCachedValue(sha1: String): TValue? {
        require(isHex40IgnoreCase(sha1)) { "invalid sha hash" }
        val key = sha1.lowercase()
        handedOut.add(key)
        cache.remove(key)?.let { return it }
        if (sha1 in writings) return null
        val file = getFile(sha1)
        if (!file.exists()) return null
        return readCache(file, key, keep = false)
    }

    private fun readCache(file: File, sha1: String, keep: Boolean = true): TValue? {
        try {
            // port: the stream is closed (1.12 left it to the GC, which keeps the file locked on Windows)
            return file.inputStream().buffered().use { deserialize(it) }
                .also { if (keep && sha1 !in handedOut) cache[sha1] = it }
        } catch (e: IOException) {
            file.delete()
            return null
        } finally {
        }
    }

    /**
     * port: the value is serialized on the calling thread and only the file is written on [executor] (1.12 serialized
     * on the executor too). A model is packed (PackedGeometry) right after loading; serializing it later would read it
     * while it is being packed. Same bytes, same file.
     */
    fun putCachedValue(sha1: String, value: TValue) {
        require(isHex40IgnoreCase(sha1)) { "invalid sha hash" }
        val bas = ByteArrayOutputStream()
        val serialized = try {
            serialize(bas, value)
            true
        } catch (e: IOException) {
            false
        } catch (throwable: Throwable) {
            throwable.printStackTrace()
            false
        }
        executor.submit {
            val file = getFile(sha1).prepare()
            writings.add(sha1)
            try {
                if (!serialized) throw IOException("not serialized")
                file.outputStream().buffered().use { bas.writeTo(it) }
            } catch (e: IOException) {
                file.delete()
            } catch (throwable: Throwable) {
                throwable.printStackTrace()
            } finally {
                writings.remove(sha1)
            }
        }
    }

    fun discordCachedValue(sha1: String) {
        require(isHex40IgnoreCase(sha1)) { "invalid sha hash" }
        getFile(sha1).delete()
    }

    private fun getFile(sha1In: String): File {
        val sha1 = sha1In.lowercase()
        if (withTwoCharDir) {
            return baseDir.resolve(sha1.substring(0, 2))
                .resolve(sha1)
        } else {
            return baseDir.resolve(sha1)
        }
    }

    private fun File.prepare(): File = apply {
        if (!baseDir.exists()) {
            baseDir.mkdirs()
            baseDigestFile.writeText(baseDigest)
        }
        mkParent()
    }

    companion object {
        private fun hexDigest(c: Char) = c in '0'..'9' || c in 'a'..'f'
        private fun isHex2(v: String) = v.length == 2 && v.all { hexDigest(it) }
        private fun isHex40(v: String) = v.length == 40 && v.all { hexDigest(it) }

        private fun hexDigestIgnoreCase(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
        private fun isHex40IgnoreCase(v: String) = v.length == 40 && v.all { hexDigestIgnoreCase(it) }
    }
}
