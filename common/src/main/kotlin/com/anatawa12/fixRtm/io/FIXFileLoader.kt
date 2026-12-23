/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.io

import tw.com.c_trec.rtmr.fixrtm.io.BuiltinModelPack

import com.anatawa12.fixRtm.Loggers
import com.anatawa12.fixRtm.MS932
import com.anatawa12.fixRtm.directoryDigestBaseStream
import com.anatawa12.fixRtm.minecraftDir
import com.anatawa12.fixRtm.utils.DigestUtils
import tw.com.c_trec.rtmr.compat.pack.PackLoadMode
import tw.com.c_trec.rtmr.compat.pack.PackSelection
import net.minecraft.resources.ResourceLocation
import dev.architectury.platform.Platform
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.net.URI
import java.net.URL
import java.nio.charset.Charset
import java.util.zip.ZipFile

object FIXFileLoader {
    // the pack list can be scanned again (rescan) for an in-game pack reload; readers see the
    // whole old or the whole new list (both replaced at once)
    @Volatile
    var allModelPacks: Set<FIXModelPack> = emptySet()
        private set
    @Volatile
    private var packs: Map<String, Set<FIXModelPack>> = emptyMap()

    /**
     * [PackLoadMode.RESOURCEPACKS] only: what NGTFileLoader.findFile scans instead of the mods
     * directories, in model registration order (RTM built-in content first, then the enabled packs from the lowest to
     * the highest priority: a later registration of the same model name replaces an earlier one, so the top pack
     * wins). null in [PackLoadMode.MODS] (the 1.12 scan of the mods directories).
     */
    @Volatile
    @JvmStatic
    var packScanRoots: List<File>? = null
        private set

    /** the mode the current pack list was built for */
    @Volatile
    @JvmStatic
    var loadedMode: PackLoadMode = PackLoadMode.MODS
        private set

    private val logger = Loggers.getLogger("FIXFileLoader")

    private class Opened(val pack: FIXModelPack, val length: Long, val lastModified: Long)

    /** zip / jar packs currently open, by absolute path (reused by a rescan while the file is unchanged) */
    private val opened = HashMap<String, Opened>()
    /** packs dropped by a rescan; closed by [closeRetired] once nothing reads them any more */
    private val retired = ArrayList<FIXModelPack>()
    private var builtins: List<BuiltinModelPack> = emptyList()
    private var builtinSearched = false
    /** folder packs by absolute path with their fingerprint (see [folderFingerprint]) */
    private val openedDirs = HashMap<String, OpenedDir>()

    init {
        rescan()
    }

    /**
     * Builds the pack list for the current [PackLoadMode] (at start-up, and for a pack reload). In MODS mode the list
     * is built exactly as before (every file of [getFiles]); in RESOURCEPACKS mode from the enabled packs of
     * resourcepacks/rtm in priority order. Unchanged zip / jar packs keep their open instance; packs no longer in the
     * list (or changed on disk) are kept open until [closeRetired].
     */
    @JvmStatic
    @Synchronized
    fun rescan() {
        val mode = PackLoadMode.current()
        val packs: MutableMap<String, MutableSet<FIXModelPack>>
        val files: List<File>
        if (mode == PackLoadMode.MODS) {
            packs = HashMap()
            files = getFiles()
        } else {
            // priority order: lookups take the first pack that has the file (LinkedHashSet keeps the order)
            packs = LinkedHashMap()
            PackSelection.ensureDir()
            files = PackSelection.enabledFiles()
        }
        val used = HashSet<String>()
        val ordered = ArrayList<FIXModelPack>()

        // RTMR server packs: on a client the packs received from the server it is connected to (held in memory,
        // tw.com.c_trec.rtmr.serverpack), the ones the player did not turn off; in "mods" mode on top of every other pack,
        // in "resourcepacks" mode where the player put them among the local packs (on top unless moved). On a dedicated
        // server the packs of rtm_server_packs/, on top.
        val virtual = tw.com.c_trec.rtmr.serverpack.ServerPacks.activeModelPacks()
        val serverFolder = tw.com.c_trec.rtmr.serverpack.ServerPacks.serverFolderPacks()
        // top first: FIXModelPack (received) or File (opened here)
        val entries: List<Any> = if (mode == PackLoadMode.MODS) virtual + serverFolder + files
        else serverFolder + tw.com.c_trec.rtmr.serverpack.ServerPacks.loadOrder(files)
        // the packs in load order with the scan root of each (packScanRoots)
        val rootsTopFirst = ArrayList<File>()
        for (entry in entries) {
            val pack = if (entry is FIXModelPack) entry else obtainPack(entry as File, used) ?: continue
            ordered += pack
            rootsTopFirst += if (entry is FIXModelPack) tw.com.c_trec.rtmr.serverpack.ServerPacks.scanRoot(entry) else entry as File

            for (domain in pack.domains) {
                packs.computeIfAbsent(domain) { if (mode == PackLoadMode.MODS) HashSet() else LinkedHashSet() }.add(pack)
            }
        }

        // RTM/NGTLib built-in assets (see BuiltinModelPack); after the packs = lowest priority in RESOURCEPACKS mode
        if (!builtinSearched) {
            builtins = BuiltinModelPack.findAll()
            builtinSearched = true
        }
        for (builtin in builtins) {
            for (domain in builtin.domains) {
                packs.computeIfAbsent(domain) { if (mode == PackLoadMode.MODS) HashSet() else LinkedHashSet() }.add(builtin)
            }
        }

        val iterator = opened.entries.iterator()
        while (iterator.hasNext()) {
            val e = iterator.next()
            if (e.key !in used) {
                retired += e.value.pack
                iterator.remove()
            }
        }
        openedDirs.keys.retainAll(used)

        this.packs = packs

        allModelPacks = if (mode == PackLoadMode.MODS) packs.flatMapTo(LinkedHashSet(virtual)) { it.value } else {
            // priority order (top first, built-in last), whatever domains the packs have
            val set = LinkedHashSet<FIXModelPack>(ordered.filter { it.domains.isNotEmpty() })
            set += builtins
            set
        }
        packScanRoots = if (mode == PackLoadMode.MODS) null else {
            val roots = ArrayList<File>()
            for (b in builtins) roots += b.file
            roots += rootsTopFirst.asReversed()
            roots
        }
        loadedMode = mode
        logger.trace("FIXFileLoader loads model packs:")
        for (pack in allModelPacks) {
            logger.trace("${pack.file.name}: ${pack.domains}")
        }
    }

    /**
     * builds the pack list again when it was built for another [PackLoadMode] than the one now in effect. The list is
     * first built when this object is initialized (FixRtm construct); if that happened before config/rtm.cfg was read,
     * a `packLoadMode=resourcepacks` start-up scanned mods/ and never loaded the enabled packs of resourcepacks/rtm.
     * Called by the model pack load thread before the packs are counted / registered. Packs dropped here are closed by
     * the next [closeRetired] (pack reload).
     */
    @JvmStatic
    @Synchronized
    fun ensureMode() {
        val mode = PackLoadMode.current()
        if (loadedMode != mode) {
            logger.warn("pack list was built for packLoadMode={}, config says {}: scanning again", loadedMode.configValue, mode.configValue)
            rescan()
        }
    }

    /**
     * folder packs by absolute path with the fingerprint of their files (path, size, modification time of every file);
     * an unchanged folder keeps its instance, as an unchanged zip does, so that a reload does not treat it as a removed
     * pack (whose textures are released and loaded again)
     */
    private class OpenedDir(val pack: FIXModelPack, val fingerprint: Long)

    private fun folderFingerprint(dir: File): Long {
        var h = 1125899906842597L
        val files = dir.walk().filter(File::isFile).map { it.relativeTo(dir).invariantSeparatorsPath to it }.sortedBy { it.first }.toList()
        for ((rel, f) in files) {
            h = 31 * h + rel.hashCode()
            h = 31 * h + f.length()
            h = 31 * h + f.lastModified()
        }
        return 31 * h + files.size
    }

    private fun obtainPack(file: File, used: MutableSet<String>): FIXModelPack? {
        if (!file.isFile) {
            // folder packs hold no handle and read their files when asked: a new instance sees the current folder
            // the same instance while no file of the folder changed
            if (!file.isDirectory) return loadModelPack(file)
            val key = file.absolutePath
            val fp = folderFingerprint(file)
            val old = openedDirs[key]
            if (old != null && old.fingerprint == fp) {
                used += key
                return old.pack
            }
            val pack = loadModelPack(file) ?: return null
            openedDirs[key] = OpenedDir(pack, fp)
            used += key
            return pack
        }
        val key = file.absolutePath
        val length = file.length()
        val lastModified = file.lastModified()
        val old = opened[key]
        if (old != null && old.length == length && old.lastModified == lastModified) {
            used += key
            return old.pack
        }
        val pack = loadModelPack(file) ?: return null
        if (old != null) retired += old.pack // changed on disk: the old instance goes when the reload is done
        opened[key] = Opened(pack, length, lastModified)
        used += key
        return pack
    }

    /** closes the packs dropped by the last rescans (call when no model set / resource reads them any more) */
    @JvmStatic
    fun closeRetired(): Int {
        val list: List<FIXModelPack>
        synchronized(this) {
            list = ArrayList(retired)
            retired.clear()
        }
        for (pack in list) {
            try {
                pack.close()
            } catch (e: Exception) {
                logger.error("closing model pack ${pack.file}", e)
            }
        }
        return list.size
    }

    /** files of every open zip / jar pack (diagnostics) */
    @JvmStatic
    @Synchronized
    fun openPackFiles(): List<File> = opened.values.map { it.pack.file }

    fun getFiles(): List<File> {
        return getModsOrJars()
    }

    fun getModsOrJars(): List<File> {
        val files = mutableListOf<File>()
        files += minecraftDir.resolve("mods").walk().filter(File::isFile)
        files += minecraftDir.resolve("jar-mods-cache/v1/mods").walk().filter(File::isFile)
        // to find folder packs
        files += minecraftDir.resolve("mods").listFiles()?.filter(File::isDirectory).orEmpty()
        if (Platform.isDevelopmentEnvironment()) {
            val loader = FIXFileLoader::class.java.classLoader
            fun urlToFile(url: java.net.URL, relative: String): File {
                return when (url.protocol) {
                    "zip", "jar" -> File(URI(url.path.substringBefore('!')))
                    "file" -> File(URI(url.toString().dropLast(relative.length)))
                    // Forge: mod jar contents, "union:/C:/.../x.jar%23215!/<relative>" (the module index after %23)
                    "union" -> File(URI("file:" + url.path.substringBefore('!').let { p ->
                        p.lastIndexOf("%23").let { i -> if (i >= 0) p.substring(0, i) else p } }))
                    else -> error("unsupported protocol: ${url.protocol}")
                }
            }
            fun zipUrlToFile(loader: ClassLoader, relative: String): File? = loader.getResource(relative)?.let { urlToFile(it, relative) }
            // add fixRTM, rtm and
            // the dev classes and resources come from one transformed jar in the system temp
            // folder, like the production jar in mods/ (NGTFileLoader#getModsDir does not use its folder)
            zipUrlToFile(loader, FIXFileLoader::class.java.name.replace('.', '/') + ".class")?.let { files += it }
            // built-in RTM/NGTLib assets live under rtm_builtin/ (see BuiltinModelPack); add-ons with their own
            //  marker (dev runs: their resources folder) are scanned the same way
            for (url in loader.getResources(BuiltinModelPack.MARKER)) {
                val f = urlToFile(url, BuiltinModelPack.MARKER)
                files += if (f.isDirectory) f.resolve("rtm_builtin") else f
            }
        }
        return files.filter { it.isDirectory || it.extension == "jar" || it.extension == "zip" }.distinctBy { it.absoluteFile }
    }

    fun getResource(location: ResourceLocation): FIXResource {
        for (fixModelPack in packs[location.namespace].orEmpty()) {
            fixModelPack.getFile(location)?.let { return it }
        }
        throw FileNotFoundException("$location")
    }

    fun getInputStream(location: ResourceLocation): InputStream = getResource(location).inputStream

    private fun loadModelPack(file: File): FIXModelPack? {
        try {
            try {
                if (file.isFile) {
                    if (file.extension != "jar" && file.extension != "zip") return null
                    return ZipModelPack(file)
                } else {
                    return DirectoryModelPack(file)
                }
            } catch (e: Exception) {
                // Java 8 threw IllegalArgumentException for entry names that are not valid UTF-8, Java 17 throws
                // ZipException ("invalid CEN header (bad entry name)") when opening: both retry with MS932
                if (e !is IllegalArgumentException && e !is java.util.zip.ZipException) throw e
                if (file.isFile) {
                    return ZipModelPack(file, MS932)
                } else {
                    throw e
                }
            }
        } catch (e: Throwable) {
            logger.error("trying to construct model pack: ${file.name}", e)
            return null
        }
    }

    private class ZipModelPack(override val file: File, charset: Charset = Charsets.UTF_8) : FIXModelPack {
        // non-UTF-8 packs: the ZipFile object other readers of the same archive use too (SharedZipFile)
        private val zipFile = tw.com.c_trec.rtmr.ngtlib.io.SharedZipFile.open(file, charset)

        // lazy. fixRTM keyed its model cache with it (not ported); hashing every pack
        // file at start-up would only delay the loading. Same value whenever it is read.
        override val sha1Hash: String by lazy { file.inputStream().buffered().use { DigestUtils.sha1Hex(it) } }

        override val domains: Set<String>
        private val ignoreCaseMap: Map<String, String>

        init {
            val domains = mutableSetOf<String>()
            val ignoreCaseMap = mutableMapOf<String, String>()
            for (entry in zipFile.entries()) {
                val parts = entry.name.split("/")
                if (parts[0] == "assets" && parts.size >= 2 && parts[1].isNotEmpty())
                    domains.add(parts[1])
                ignoreCaseMap[entry.name.lowercase()] = entry.name
            }
            this.domains = domains
            this.ignoreCaseMap = ignoreCaseMap
        }

        override val entryNames: Collection<String> get() = ignoreCaseMap.values

        @Volatile
        private var closed = false

        override fun openEntry(name: String): java.io.InputStream? {
            if (closed) return null
            return try {
                zipFile.getEntry(name)?.let { zipFile.getInputStream(it) }
            } catch (e: IllegalStateException) {
                null // closed meanwhile (pack disabled by a reload)
            }
        }

        override fun getFile(location: ResourceLocation): FIXResource? {
            if (closed) return null
            var path = "assets/${location.namespace}/${location.path}"
            path = ignoreCaseMap[path] ?: path
            return try {
                val file = zipFile.getEntry(path) ?: return null
                FIXResource(this, zipFile.getInputStream(file))
            } catch (e: IllegalStateException) {
                null // closed meanwhile
            }
        }

        // size and CRC of the entry (central directory, nothing is read)
        override fun entryStamp(name: String): Long {
            if (closed) return -1L
            return try {
                val e = zipFile.getEntry(name) ?: return -1L
                if (e.size < 0 || e.crc < 0) -1L else (e.size shl 32) xor e.crc
            } catch (e: IllegalStateException) {
                -1L // closed meanwhile
            }
        }

        override fun close() {
            closed = true
            zipFile.close()
        }
    }

    private class DirectoryModelPack(override val file: File) : FIXModelPack {
        override val sha1Hash: String by lazy { DigestUtils.sha1Hex(file.directoryDigestBaseStream()) } // lazy, see ZipModelPack

        override val domains: Set<String>

        init {
            val domains = mutableSetOf<String>()
            file.resolve("assets").listFiles()?.forEach { assetDir ->
                if (assetDir.isDirectory)
                    domains.add(assetDir.name)
            }
            this.domains = domains
            if ("minecraft" in domains) {
                // 1.12.2 did Launch.classLoader.addURL(file.toURI().toURL()) so that vanilla's classpath based
                //  DefaultResourcePack could see assets/minecraft/* of folder packs. Superseded: every pack (zip, jar and
                //  folder, all namespaces) reaches Minecraft through tw.com.c_trec.rtmr.compat.pack.RTMPackResources (entryNames).
            }
        }

        override val entryNames: Collection<String> by lazy {
            file.resolve("assets").walk().filter(File::isFile)
                .map { it.relativeTo(file).invariantSeparatorsPath }.toList()
        }

        override fun openEntry(name: String): java.io.InputStream? =
            file.resolve(name).takeIf(File::isFile)?.inputStream()

        override fun getFile(location: ResourceLocation): FIXResource? {
            val path = "assets/${location.namespace}/${location.path}"
            try {
                return FIXResource(this, file.resolve(path).inputStream())
            } catch (e: FileNotFoundException) {
                return null
            }
        }

        // size and modification time of the file
        override fun entryStamp(name: String): Long {
            val f = file.resolve(name)
            if (!f.isFile) return -1L
            return (f.length() shl 40) xor f.lastModified()
        }
    }

    fun load() {}
}
