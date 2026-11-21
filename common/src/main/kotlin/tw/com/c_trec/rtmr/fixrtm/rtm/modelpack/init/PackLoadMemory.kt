package tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init

import com.anatawa12.fixRtm.io.FIXFileLoader
import jp.ngt.rtm.RTMCore
import net.fabricmc.api.EnvType
import java.io.File

/**
 * port (user decision 2026-11-13): the start-up memory check. At the start of a model pack load the maximum heap is
 * compared with an estimate for the packs found; when it is lower a warning is logged and (client) shown in the chat
 * after joining a world. Not a hard block: the load goes on (throttled by [MemoryThrottle] when the heap fills up).
 */
object PackLoadMemory {
    /** set by [MemoryThrottle] when the construct tasks were throttled for low memory */
    @Volatile
    @JvmField
    var throttled = false

    /** max heap / recommended heap in MiB when the max is below the estimate, else null */
    @Volatile
    @JvmStatic
    var lowMemory: IntArray? = null
        private set

    @Volatile
    private var noticeShown = false

    /**
     * Estimate of the heap a load needs: the game itself (client 1 GiB, dedicated server 512 MiB) plus 6x (client) /
     * 2x (server) the size of the pack files. Measured on the 55-pack test set (626 MB of pack files): 3.3 GB stays on
     * the client heap after the load, -Xmx4G runs out of memory, so the estimate (4.7 GB) asks for 5 GB.
     */
    @JvmStatic
    fun recommendedBytes(side: EnvType, packBytes: Long): Long =
        if (side == EnvType.CLIENT) (1L shl 30) + 6 * packBytes else (512L shl 20) + 2 * packBytes

    private fun sizeOf(file: File): Long = when {
        file.isFile -> file.length()
        file.isDirectory -> file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        else -> 0L
    }

    /** called on the model pack load thread before the packs are registered */
    @JvmStatic
    fun check(side: EnvType) {
        try {
            val max = Runtime.getRuntime().maxMemory()
            if (max == Long.MAX_VALUE) return
            val packs = FIXFileLoader.allModelPacks
            val packBytes = packs.sumOf { sizeOf(it.file) }
            val recommended = recommendedBytes(side, packBytes)
            if (max < recommended) {
                val rec = ((recommended + (512L shl 20) - 1) / (512L shl 20) * 512L).toInt() // rounded up to 512 MiB
                lowMemory = intArrayOf((max shr 20).toInt(), rec)
                RTMCore.LOGGER.warn("[ModelPack] the maximum heap ({} MB, -Xmx) is low for the {} model pack(s) ({} MB of pack files): " +
                        "about {} MB or more is recommended. Loading goes on, but it may be slow (low-memory throttling) or run out of memory.",
                    max shr 20, packs.size, packBytes shr 20, rec)
            } else {
                lowMemory = null
                RTMCore.LOGGER.info("[ModelPack] memory check: max heap {} MB, {} model pack(s) ({} MB of pack files), estimate {} MB",
                    max shr 20, packs.size, packBytes shr 20, recommended shr 20)
            }
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            RTMCore.LOGGER.warn("[ModelPack] memory check failed", t)
        }
    }

    /**
     * The chat notice (client, once per game start): null when nothing is to be said.
     * [0] = translation key, then its arguments.
     */
    @JvmStatic
    fun takeNotice(): Array<Any>? {
        if (noticeShown) return null
        val low = lowMemory
        val result: Array<Any> = when {
            low != null -> arrayOf("rtm.packload.low_memory", low[0], low[1])
            throttled -> arrayOf("rtm.packload.throttled", (Runtime.getRuntime().maxMemory() shr 20).toInt())
            else -> return null
        }
        noticeShown = true
        return result
    }
}
