/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm

import com.anatawa12.fixRtm.utils.ArrayPool
import com.anatawa12.fixRtm.utils.closeScope
import com.anatawa12.fixRtm.utils.sortedWalk
import com.google.common.collect.Iterators
import dev.architectury.platform.Platform
import java.io.*
import java.nio.charset.Charset
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger

// port: the Minecraft-dependent helpers of the original Utils.kt are at the end of this file.


fun getThreadGroup() = System.getSecurityManager()?.threadGroup ?: Thread.currentThread().threadGroup!!

fun threadFactoryWithPrefix(prefix: String, group: ThreadGroup = getThreadGroup()) = object : ThreadFactory {
    private val threadNumber = AtomicInteger(1)

    override fun newThread(r: Runnable?): Thread {
        val t = Thread(group, r,
            "$prefix-" + threadNumber.getAndIncrement(),
            0)
        if (t.isDaemon) t.isDaemon = false
        if (t.priority != Thread.NORM_PRIORITY) t.priority = Thread.NORM_PRIORITY
        return t
    }
}

fun <E> List<E?>.isAllNotNull(): Boolean = all { it != null }
fun <E> Array<E?>.isAllNotNull(): Boolean = all { it != null }

// Forge: Loader.instance().configDir.parentFile (= the game directory)
val minecraftDir = Platform.getGameFolder().toFile().absoluteFile!!
val fixCacheDir = minecraftDir.resolve("fixrtm-cache")
val MS932 = Charset.forName("MS932")
// port: daemon threads. The 1.12 Forge server ended with System.exit; a Fabric dedicated server ends when the last
//  non-daemon thread does, and these idle pool threads (model / script cache files) kept it running after "stop".
private val fixRTMCommonThreadFactory = threadFactoryWithPrefix("fixrtm-common-executor")
val fixRTMCommonExecutor = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors()) { r ->
    // port (user decision 2026-11-13): below normal priority like the other pack-loading threads (model / script cache
    // files are read and written here while the packs load; about 2 s of CPU for the whole 55-pack test set)
    fixRTMCommonThreadFactory.newThread(r).also { it.isDaemon = true; it.priority = tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads.PRIORITY }
}

fun File.directoryDigestBaseStream() = SequenceInputStream(Iterators.asEnumeration(
    this.sortedWalk()
        .flatMap {
            sequenceOf(
                it.toRelativeString(this).byteInputStream(),
                it.inputStream().buffered()
            )
        }
        .iterator()
))

fun DataOutput.writeUTFNullable(string: String?) = closeScope {
    if (string == null) return writeShort(0xFFFF)

    var utflen = 0

    for (c in string) {
        @Suppress("NAME_SHADOWING")
        val c = c.code
        if (c in 0x0001..0x007F) {
            utflen++
        } else if (c <= 0x07FF) {
            utflen += 2
        } else {
            utflen += 3
        }
    }

    val bytes = ArrayPool.bytePool.request(utflen).closer().array

    if (utflen >= 0xFFFF)
        throw UTFDataFormatException("encoded string too long: $utflen bytes")

    var count = 0
    for (c in string) {
        @Suppress("NAME_SHADOWING")
        val c = c.code
        if (c >= 0x0001 && c <= 0x007F) {
            bytes[count++] = c.toByte()
        } else if (c > 0x07FF) {
            bytes[count++] = (0xE0 or (c shr 12 and 0x0F)).toByte()
            bytes[count++] = (0x80 or (c shr 6 and 0x3F)).toByte()
            bytes[count++] = (0x80 or (c shr 0 and 0x3F)).toByte()
        } else {
            bytes[count++] = (0xC0 or (c shr 6 and 0x1F)).toByte()
            bytes[count++] = (0x80 or (c shr 0 and 0x3F)).toByte()
        }
    }

    write(bytes)
}

fun DataInput.readUTFNullable(): String? = closeScope {
    val length = readUnsignedShort()
    if (length == 0xFFFF) return null
    val bytes = ArrayPool.bytePool.request(length).closer().array
    val chars = ArrayPool.charPool.request(length).closer().array

    readFully(bytes)
    var byteI = 0
    var charI = 0

    while (byteI < length) {
        val c = bytes.get(byteI).toInt() and 0xff
        when (c shr 4) {
            0, 1, 2, 3, 4, 5, 6, 7 -> {
                /* 0xxxxxxx*/byteI++
                chars[charI++] = c.toChar()
            }
            12, 13 -> {
                /* 110x xxxx   10xx xxxx*/
                byteI += 2
                if (byteI > length) throw UTFDataFormatException("malformed input: partial character at end")
                val char2 = bytes[byteI - 1].toInt()
                if (char2 and 0xC0 != 0x80) throw UTFDataFormatException("malformed input around byte $byteI")
                chars[charI++] = (c and 0x1F shl 6)
                    .or(char2 and 0x3F)
                    .toChar()
            }
            14 -> {
                /* 1110 xxxx  10xx xxxx  10xx xxxx */
                byteI += 3
                if (byteI > length) throw UTFDataFormatException("malformed input: partial character at end")
                val char2 = bytes[byteI - 2].toInt()
                val char3 = bytes[byteI - 1].toInt()
                if (char2 and 0xC0 != 0x80 || char3 and 0xC0 != 0x80) throw UTFDataFormatException("malformed input around byte " + (byteI - 1))
                chars[charI++] = (c and 0x0F shl 12)
                    .or(char2 and 0x3F shl 6)
                    .or(char3 and 0x3F shl 0)
                    .toChar()
            }
            else -> throw UTFDataFormatException(
                "malformed input around byte $byteI")
        }
    }

    return String(chars, 0, charI)
}

fun File.mkParent(): File = apply { parentFile.mkdirs() }

private const val START = 0
private const val KEY = 1
private const val STR_BS = 2
private const val STR_BS_U0 = 3 // \u|0000
private const val STR_BS_U1 = 4 // \u0|000
private const val STR_BS_U2 = 5 // \u00|00
private const val STR_BS_U3 = 6 // \u000|0
private const val STR = 7

fun joinLinesForJsonReading(lines: List<String>): String = buildString {
    var stat = START
    var shouldAddNewLine = false
    for (line in lines) {
        for (c in line) {
            val preStat = stat
            when (stat) {
                START -> {
                    if (c in '0'..'9' || c in 'a'..'z' || c in 'A'..'Z' || c == '+' || c == '-' || c == '.')
                        stat = KEY
                    else if (c == '"')
                        stat = STR
                }
                KEY -> {
                    if (c in '0'..'9' || c in 'a'..'z' || c in 'A'..'Z' || c == '+' || c == '-' || c == '.')
                        stat = KEY
                    else
                        stat = START
                }
                STR -> {
                    when (c) {
                        '\\' -> stat = STR_BS
                        '"' -> stat = START
                    }
                }
                STR_BS -> {
                    when (c) {
                        'u' -> stat = STR_BS_U0
                        else -> stat = STR
                    }
                }
                STR_BS_U0, STR_BS_U1, STR_BS_U2, STR_BS_U3 -> {
                    stat++
                }
            }
            if (shouldAddNewLine && (preStat == START || stat == START)) append('\n')
            shouldAddNewLine = false
            append(c)
        }
        shouldAddNewLine = true
    }
}


fun <T> T.addEntityCrashInfoAboutModelSet(
    category: net.minecraft.CrashReportCategory,
    configGetter: T.() -> jp.ngt.rtm.modelpack.cfg.ResourceConfig?,
) = try {
    val cfg = configGetter()
    if (cfg == null) {
        category.setDetail("Parent Train ModelSet Name", "no modelpack detected")
    } else {
        category.setDetail("Parent Train ModelSet Name", cfg.name)
        category.setDetail("Parent Train ModelSet Source JSON Path", cfg.file ?: "no source")
    }
} catch (t: Throwable) {
    category.setDetailError("Error Getting ModelSet", t)
}

// fixRTM GUI ids (GuiHandler registered for "fix-rtm" on tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler)
fun net.minecraft.world.entity.player.Player.openGui(fixGuiId: com.anatawa12.fixRtm.gui.GuiId, world: net.minecraft.world.level.Level, pos: net.minecraft.core.Vec3i) {
    tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(this, "fix-rtm", fixGuiId.ordinal, world, pos.x, pos.y, pos.z)
}

fun net.minecraft.world.entity.player.Player.openGui(fixGuiId: com.anatawa12.fixRtm.gui.GuiId, world: net.minecraft.world.level.Level, x: Int, y: Int, z: Int) {
    tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(this, "fix-rtm", fixGuiId.ordinal, world, x, y, z)
}

/**
 * 1.12: the mod list of the client from the FML handshake (NetworkDispatcher). port: Fabric has no mod list
 * handshake; a client that registered fixRTM's network channel (it is this mod) reports fixRTM and RTM.
 */
val net.minecraft.server.level.ServerPlayer.modList: Map<String, String>
    get() = if (FixRtm.canSendFixRtm(this)) mapOf(FixRtm.MODID to FixRtm.VERSION, "rtm" to FixRtm.VERSION) else emptyMap()
val net.minecraft.server.level.ServerPlayer.hasFixRTM get() = server?.isSingleplayer == true || modList.containsKey(FixRtm.MODID)

/**
 * 1.12 World#rayTraceBlocks(eye, end, stopOnLiquid = false, ignoreBlockWithoutBoundingBox = false,
 * returnLastUncollidableBlock = true). port: Level#clip with the outline (selection) shapes and no fluids; a miss is
 * the 1.20 miss result at the end point.
 */
@Suppress("unused")
fun net.minecraft.world.entity.Entity.rayTraceBothSide(blockReachDistance: Double, partialTicks: Float): net.minecraft.world.phys.HitResult? {
    val eyePosition = getEyePosition(partialTicks)
    val lookDir = getViewVector(partialTicks)
    val endPosition = eyePosition
        .add(lookDir.x * blockReachDistance, lookDir.y * blockReachDistance, lookDir.z * blockReachDistance)
    return level().clip(net.minecraft.world.level.ClipContext(eyePosition, endPosition,
        net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, this))
}

fun arrayOfItemStack(size: Int) = Array(size) { net.minecraft.world.item.ItemStack.EMPTY }

fun net.minecraft.world.item.ItemStack.isItemOf(machine: jp.ngt.rtm.block.tileentity.TileEntityMachineBase): Boolean {
    if (this.item !== jp.ngt.rtm.RTMItem.installedObject) return false
    val type = jp.ngt.rtm.item.ItemInstalledObject.IstlObjType.getType(jp.ngt.ngtlib.item.ItemUtil.getMetadata(this))
    return type.type == machine.subType
}

fun net.minecraft.world.item.ItemStack.isItemOf(istlType: jp.ngt.rtm.item.ItemInstalledObject.IstlObjType): Boolean {
    if (this.item !== jp.ngt.rtm.RTMItem.installedObject) return false
    val type = jp.ngt.rtm.item.ItemInstalledObject.IstlObjType.getType(jp.ngt.ngtlib.item.ItemUtil.getMetadata(this))
    return type == istlType
}

fun net.minecraft.world.item.ItemStack.isItemOf(resourceType: jp.ngt.rtm.modelpack.ResourceType<*, *>): Boolean {
    if (this.item !== jp.ngt.rtm.RTMItem.installedObject) return false
    val type = jp.ngt.rtm.item.ItemInstalledObject.IstlObjType.getType(jp.ngt.ngtlib.item.ItemUtil.getMetadata(this)).type
    return type == resourceType
}
