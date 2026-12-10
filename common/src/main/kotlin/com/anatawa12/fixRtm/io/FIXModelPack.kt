/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.io

import net.minecraft.resources.ResourceLocation
import java.io.File

interface FIXModelPack {
    val sha1Hash: String
    val file: File
    val domains: Set<String>
    fun getFile(location: ResourceLocation): FIXResource?

    /** raw entry names ("assets/<domain>/...") of every file in the pack; used by the 1.20.4 resource bridge */
    val entryNames: Collection<String>

    /** opens a raw entry name as listed in [entryNames] */
    fun openEntry(name: String): java.io.InputStream?

    /**
     * port (pack manager): releases the file handles of the pack (a disabled / removed pack must not stay open, so
     * that it can be deleted or replaced while the game runs). Lookups on a closed pack find nothing.
     */
    fun close() {}

    /**
     * port (pack manager, resource reload skip): a value that changes when the content of the raw entry [name] changes
     * (zip: size and CRC, folder: size and modification time), -1 when the pack cannot tell
     */
    fun entryStamp(name: String): Long = -1L
}
