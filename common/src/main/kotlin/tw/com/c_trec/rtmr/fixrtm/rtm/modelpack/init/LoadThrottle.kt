package tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init

import com.sun.management.GarbageCollectionNotificationInfo
import jp.ngt.rtm.RTMCore
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import javax.management.Notification
import javax.management.NotificationEmitter
import javax.management.NotificationListener
import javax.management.openmbean.CompositeData
import kotlin.concurrent.withLock

/**
 * model pack loading must not take the whole PC. The pack-loading threads run below
 * normal priority, and the construct tasks are throttled while the heap is nearly full (GC thrash pegged every core).
 * None of this changes what is loaded: the same sets are constructed by the same code, only fewer at once.
 */
object LoadThreads {
    /**
     * Thread.NORM_PRIORITY - 2. HotSpot on Windows maps Java priority 3 / 4 to THREAD_PRIORITY_BELOW_NORMAL
     * (1 / 2 -> LOWEST, 5 / 6 -> NORMAL); on Linux / macOS Java priorities are ignored unless -XX:ThreadPriorityPolicy=1.
     */
    const val PRIORITY = Thread.NORM_PRIORITY - 2

    @JvmStatic
    fun <T : Thread> lower(thread: T): T {
        thread.priority = PRIORITY
        return thread
    }

    /** like fixRTM threadFactoryWithPrefix (non-daemon unless [daemon]), at [PRIORITY] */
    @JvmStatic
    @JvmOverloads
    fun factory(prefix: String, daemon: Boolean = false): ThreadFactory {
        val number = AtomicInteger(1)
        return ThreadFactory { r ->
            Thread(r, "$prefix-" + number.getAndIncrement()).also {
                it.isDaemon = daemon
                it.priority = PRIORITY
            }
        }
    }

    /**
     * the workers of the WorkStealing pool (Executors.newWorkStealingPool made them at normal priority). The default
     * ForkJoin workers have the system class loader as context class loader; Forge's EventSubclassTransformer looks up
     * the parents of every class loaded on the thread with it, could not find the mod's (the bundled Nashorn classes the
     * scripts compile with) and logged a stack trace for each, hundreds per server start. The workers get the mod's own
     * class loader, as the threads of the other pools (they inherit it from the thread that makes them).
     */
    fun forkJoinFactory(prefix: String): ForkJoinPool.ForkJoinWorkerThreadFactory {
        val number = AtomicInteger(1)
        val loader = LoadThreads::class.java.classLoader
        return ForkJoinPool.ForkJoinWorkerThreadFactory { pool ->
            ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool).also {
                it.name = "$prefix-" + number.getAndIncrement()
                it.contextClassLoader = loader
                it.priority = PRIORITY
            }
        }
    }
}

/**
 * At most [limit] holders at once; the limit can change at any time (a lower limit lets the running holders finish,
 * a higher one wakes waiters). The limit never goes below 1, so a waiter always gets in once a holder releases.
 */
class ConcurrencyGate(limit: Int) {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private var limit = limit.coerceAtLeast(1)
    private var running = 0
    private var peak = 0

    fun acquire() = lock.withLock {
        while (running >= limit) changed.awaitUninterruptibly()
        ++running
        if (running > peak) peak = running
    }

    fun release() = lock.withLock {
        check(running > 0) { "release without acquire" }
        --running
        changed.signalAll()
    }

    inline fun <R> withPermit(block: () -> R): R {
        acquire()
        try {
            return block()
        } finally {
            release()
        }
    }

    fun setLimit(value: Int) = lock.withLock {
        limit = value.coerceAtLeast(1)
        changed.signalAll()
    }

    val currentLimit: Int get() = lock.withLock { limit }
    val currentRunning: Int get() = lock.withLock { running }
    val peakRunning: Int get() = lock.withLock { peak }
}

/**
 * The throttle decision, one call per sample (no clock or JVM access, so it can be checked on its own).
 * Pressure, while GCs run, is the heap after GC
 * >= 93 % of the max, or GC pauses >= 40 % of the recent time with the heap after GC >= 80 %, or a full GC (not
 * System.gc) that left the heap >= 80 %: halve the limit (then wait [decreaseCooldown] samples for the running tasks to
 * finish before halving again), down to [MIN_LIMIT] (or the pool size when it is smaller).
 * Calm (heap after the last GC < 80 % and GC time < 15 %) for [recoverAfter] samples in a row: one more.
 * A normal load reaches ~80 % heap after a young GC (old garbage not yet collected) with little GC time, so it does
 * not throttle.
 */
class ThrottlePolicy(val max: Int, val decreaseCooldown: Int = 6, val recoverAfter: Int = 4) {
    var limit = max.coerceAtLeast(1)
        private set
    private val floor = minOf(MIN_LIMIT, limit)
    private var calm = 0
    private var sinceDecrease = Int.MAX_VALUE / 2

    @JvmOverloads
    fun update(heapAfterGcRatio: Double, gcTimeShare: Double, gcRecent: Boolean, fullGc: Boolean = false): Int {
        ++sinceDecrease
        val pressure = gcRecent && (heapAfterGcRatio >= 0.93 || (gcTimeShare >= 0.40 && heapAfterGcRatio >= 0.80) || (fullGc && heapAfterGcRatio >= 0.80))
        if (pressure) {
            calm = 0
            if (limit > floor && sinceDecrease >= decreaseCooldown) {
                limit = (limit / 2).coerceAtLeast(floor)
                sinceDecrease = 0
            }
        } else if (heapAfterGcRatio < 0.80 && gcTimeShare < 0.15) { // not "no recent GC": a long full GC sends nothing
            if (limit < max && ++calm >= recoverAfter) {
                ++limit
                calm = 0
            }
        } else {
            calm = 0
        }
        return limit
    }

    companion object {
        /** the throttle keeps at least 2 constructs running */
        const val MIN_LIMIT = 2
    }
}

/**
 * Samples the heap while the model sets are constructed and sets the gate's limit by [ThrottlePolicy].
 * From the GC notifications: the heap after each GC (heap pools only), the pause time and full GCs; System.gc() calls
 * (pack reload and other explicit calls) count for the heap value only. The GC time share is taken over the last [WINDOW] samples.
 */
class MemoryThrottle(private val gate: ConcurrencyGate, max: Int) : AutoCloseable {
    private val policy = ThrottlePolicy(max)
    private val maxHeap = Runtime.getRuntime().maxMemory()
    private val heapPools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }.map { it.name }.toSet()
    private val gcs = ManagementFactory.getGarbageCollectorMXBeans()

    @Volatile
    private var lastAfterGc = 0L

    @Volatile
    private var lastGcNanos = 0L
    private val pauseMillis = AtomicLong()
    private val fullGcs = AtomicInteger()

    @Volatile
    private var running = true
    private var throttles = 0
    private var minLimit = max
    private var throttledSince = 0L
    private var throttledNanos = 0L

    private val listener = NotificationListener { n: Notification, _ ->
        if (n.type != GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION) return@NotificationListener
        val info = GarbageCollectionNotificationInfo.from(n.userData as CompositeData)
        var used = 0L
        for ((pool, usage) in info.gcInfo.memoryUsageAfterGc) {
            if (pool in heapPools) used += usage.used
        }
        lastAfterGc = used
        if (info.gcCause == "System.gc()") return@NotificationListener
        lastGcNanos = System.nanoTime()
        pauseMillis.addAndGet(info.gcInfo.duration)
        if (info.gcAction == "end of major GC") fullGcs.incrementAndGet()
    }

    private val thread = Thread(::run, "fixrtm-ModelPackConstruct-throttle").also { it.isDaemon = true }

    fun start(): MemoryThrottle {
        if (maxHeap == Long.MAX_VALUE) return this // no -Xmx limit: nothing to measure against
        for (gc in gcs) (gc as? NotificationEmitter)?.addNotificationListener(listener, null, null)
        thread.start()
        return this
    }

    private fun run() {
        val pauses = LongArray(WINDOW)
        val walls = LongArray(WINDOW)
        var slot = 0
        var lastPause = pauseMillis.get()
        var lastFull = fullGcs.get()
        var lastSample = System.nanoTime()
        while (running) {
            try {
                Thread.sleep(SAMPLE_MS)
            } catch (e: InterruptedException) {
                break
            }
            val now = System.nanoTime()
            val pause = pauseMillis.get()
            val full = fullGcs.get()
            pauses[slot] = pause - lastPause
            walls[slot] = (now - lastSample) / 1_000_000L
            slot = (slot + 1) % WINDOW
            lastPause = pause
            lastSample = now
            val share = (pauses.sum().toDouble() / walls.sum().coerceAtLeast(1L)).coerceAtMost(1.0)
            val fullGc = full != lastFull
            lastFull = full
            val recent = lastGcNanos != 0L && now - lastGcNanos < RECENT_NANOS
            val ratio = lastAfterGc.toDouble() / maxHeap
            val before = gate.currentLimit
            val limit = policy.update(ratio, share, recent, fullGc)
            if (limit != before) {
                gate.setLimit(limit)
                if (limit < before) {
                    if (throttledSince == 0L) throttledSince = now
                    ++throttles
                    PackLoadMemory.throttled = true
                    RTMCore.LOGGER.warn("[ModelPack] low memory while loading (heap after GC {} MB = {}% of max {} MB, GC time {}%{}): " +
                            "constructing at most {} model set(s) at once (was {})",
                        lastAfterGc shr 20, (ratio * 100).toInt(), maxHeap shr 20, (share * 100).toInt(),
                        if (fullGc) ", full GC" else "", limit, before)
                } else {
                    RTMCore.LOGGER.info("[ModelPack] memory recovered (heap after GC {}%, GC time {}%): up to {} model set(s) at once",
                        (ratio * 100).toInt(), (share * 100).toInt(), limit)
                    if (limit == policy.max && throttledSince != 0L) {
                        throttledNanos += now - throttledSince
                        throttledSince = 0L
                    }
                }
                if (limit < minLimit) minLimit = limit
            }
        }
    }

    override fun close() {
        if (!running) return
        running = false
        thread.interrupt()
        for (gc in gcs) {
            try {
                (gc as? NotificationEmitter)?.removeNotificationListener(listener)
            } catch (ignored: Exception) {
            }
        }
        try {
            thread.join(2000L)
        } catch (ignored: InterruptedException) {
        }
        if (throttledSince != 0L) throttledNanos += System.nanoTime() - throttledSince
        if (throttles > 0) {
            RTMCore.LOGGER.warn("[ModelPack] model construction was slowed {} time(s) for low memory (down to {} at once, {} s in total); " +
                    "raise the maximum heap (-Xmx) for a faster load", throttles, minLimit, throttledNanos / 1_000_000_000L)
        }
    }

    companion object {
        const val SAMPLE_MS = 500L
        private const val WINDOW = 8 // samples (4 s) for the GC time share
        private const val RECENT_NANOS = 3_000_000_000L
    }
}
