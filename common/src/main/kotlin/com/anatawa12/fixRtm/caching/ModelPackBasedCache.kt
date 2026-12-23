/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.caching

import com.anatawa12.fixRtm.fixRTMCommonExecutor
import com.anatawa12.fixRtm.io.FIXFileLoader
import com.anatawa12.fixRtm.io.FIXModelPack
import java.io.File

class ModelPackBasedCache(
    baseDir: File,
    vararg serializers: Pair<Int, TaggedFileManager.Serializer<*>>,
) {
    private val caches: Map<FIXModelPack, FileCache<Any>>
    private val taggedFileManager = TaggedFileManager()

    init {
        for ((id, serializer) in serializers) {
            taggedFileManager.register(id, serializer)
        }
    }

    init {
        val modelName = FIXFileLoader.allModelPacks.mapTo(mutableSetOf()) { it.file.name }

        for (removedNames in (baseDir.list()?.toSet().orEmpty() - modelName)) {
            baseDir.resolve(removedNames).deleteRecursively()
        }

        val caches = mutableMapOf<FIXModelPack, FileCache<Any>>()

        for (modelPack in FIXFileLoader.allModelPacks) {
            // RTMR server packs: no disk cache of anything from a pack received from the server
            if (tw.com.c_trec.rtmr.serverpack.ServerPacks.isVirtual(modelPack)) continue
            val cache = FileCache(
                baseDir = baseDir.resolve(modelPack.file.name),
                baseDigest = modelPack.sha1Hash,
                executor = fixRTMCommonExecutor,
                serialize = taggedFileManager::serialize,
                deserialize = taggedFileManager::deserialize,
                withTwoCharDir = false
            )
            // 1.12 called cache.loadAll() here, which deserialized EVERY cached file on the
            //  common executor while the packs loaded; the unpacked models (full Face / Vertex objects, also those of
            //  models no set asks for) then stayed in the FileCache map, which can exhaust the heap of a client with
            //  many packs. Each file is read when its model is asked for instead (FileCache.getCachedValue reads it
            //  then; the same file, so the same model).
            caches[modelPack] = cache
        }

        this.caches = caches
    }

    fun <T : Any> get(pack: FIXModelPack, sha1: String, serializer: TaggedFileManager.Serializer<T>): T? {
        return serializer.type.cast(caches[pack]?.getCachedValue(sha1))
    }

    fun put(pack: FIXModelPack, sha1: String, model: Any) {
        caches[pack]?.putCachedValue(sha1, model)
    }

    fun discord(pack: FIXModelPack, sha1: String) {
        caches[pack]?.discordCachedValue(sha1)
    }

}
