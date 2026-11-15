package com.anatawa12.fixRtm.io

import net.minecraft.resources.ResourceLocation
import com.anatawa12.fixRtm.directoryDigestBaseStream
import java.io.File
import java.io.InputStream
import java.nio.file.FileSystemAlreadyExistsException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Port-only: RTM / NGTLib / MCTE's own assets. In 1.12 they sat in the mod jar under assets/ and were read like any
 * pack; 1.20.4 rejects their mixed-case paths in the normal mod resource pack, so they live under `rtm_builtin/`
 * in the jar and reach Minecraft through the same bridge as add-on packs.
 */
class BuiltinModelPack private constructor(private val root: Path, override val file: File) : FIXModelPack {
    // 1.12: the mod jar was a pack like any other, so its digest (fixRTM model cache key) changed with the jar
    override val sha1Hash: String by lazy {
        if (file.isDirectory) com.anatawa12.fixRtm.utils.DigestUtils.sha1Hex(file.directoryDigestBaseStream())
        else file.inputStream().buffered().use { com.anatawa12.fixRtm.utils.DigestUtils.sha1Hex(it) }
    }

    override val entryNames: Collection<String> = Files.walk(root).use { s ->
        s.filter(Files::isRegularFile)
            .map { root.relativize(it).toString().replace(java.io.File.separatorChar, '/') }
            .filter { it.startsWith("assets/") }
            .toList()
    }

    private val ignoreCaseMap: Map<String, String> = entryNames.associateBy { it.lowercase() }

    override val domains: Set<String> = entryNames.mapNotNullTo(mutableSetOf()) { it.split('/').getOrNull(1)?.takeIf(String::isNotEmpty) }

    override fun getFile(location: ResourceLocation): FIXResource? {
        var path = "assets/${location.namespace}/${location.path}"
        path = ignoreCaseMap[path.lowercase()] ?: path
        return openEntry(path)?.let { FIXResource(this, it) }
    }

    override fun openEntry(name: String): InputStream? =
        root.resolve(name).takeIf(Files::isRegularFile)?.let(Files::newInputStream)

    companion object {
        fun find(): BuiltinModelPack? {
            val url = BuiltinModelPack::class.java.classLoader.getResource("rtm_builtin/rtm_builtin.marker") ?: return null
            val uri = url.toURI()
            return if (uri.scheme == "jar") {
                val fs = try {
                    FileSystems.newFileSystem(uri, emptyMap<String, Any>())
                } catch (e: FileSystemAlreadyExistsException) {
                    FileSystems.getFileSystem(uri)
                }
                // port: schemeSpecificPart is decoded, so re-parsing it as a URI failed for a path with a space
                //  ("1.20.4 RTM測試伺服器"); quote the decoded path again with the multi-argument URI constructor
                val jarUri = uri.schemeSpecificPart.substringBefore("!")
                val jar = File(java.net.URI("file", null, jarUri.removePrefix("file:"), null))
                BuiltinModelPack(fs.getPath("/rtm_builtin"), jar)
            } else {
                val dir = Paths.get(uri).parent
                BuiltinModelPack(dir, dir.toFile())
            }
        }
    }
}
