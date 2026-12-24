/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.modelpack.init

import tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads
import tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.ConcurrencyGate
import tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.MemoryThrottle

import com.anatawa12.fixRtm.FixRtm
import com.anatawa12.fixRtm.asm.config.MainConfig
import com.anatawa12.fixRtm.asm.config.MainConfig.ModelPackLoadSpeed.*
import com.anatawa12.fixRtm.asm.config.MainConfig.modelPackLoadSpeed
import com.anatawa12.fixRtm.rtm.modelpack.ModelState
import jp.ngt.ngtlib.io.NGTLog
import tw.com.c_trec.rtmr.client.LoadThreadClientAccess
import jp.ngt.rtm.modelpack.ModelPackManager
import jp.ngt.rtm.modelpack.init.ModelPackConstructThread
import jp.ngt.rtm.modelpack.init.ModelPackLoadThread
import jp.ngt.rtm.modelpack.init.ProgressStateHolder.ProgressState
import jp.ngt.rtm.modelpack.modelset.ResourceSet
import net.minecraft.CrashReport
import net.fabricmc.api.EnvType
import java.util.concurrent.Executors
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger

class ExModelPackConstructThread(val threadSide: EnvType, val parent: ModelPackLoadThread) :
    ModelPackConstructThread(threadSide, parent) {
    @Volatile
    private var loading = true
    private var index = AtomicInteger(0)

    // one value for the whole load: the config screen can change the option while the packs are loading
    private val loadSpeed = modelPackLoadSpeed

    // sets whose construct threw. 1.12.2 counted only successes, so setFinish never became true after a failure;
    // that was harmless there (the server crashed on its next tick through FixRtm.reportCrash), but the port waits for
    // modelConstructed before loading the worlds, where it hung forever without a message.
    private val failed = AtomicInteger(0)

    @Volatile
    var constructFailed = false // every set was tried and at least one failed
        private set

    @Volatile
    private var lastLoadedModelName: String = ""

    private val unConstructSets get() = ModelPackManager.INSTANCE.unconstructSets

    private inline fun runWithCrashReport(block: () -> Unit) {
        try {
            block()
        } catch (throwable: Throwable) {
            if (parent.isReload && throwable !is VirtualMachineError) {
                // a failed reload keeps the current model sets instead of a crash report
                tw.com.c_trec.rtmr.compat.pack.PackLoadReport.error("Constructing RTM ModelPack (reload)", throwable)
                parent.markReloadFailed()
                constructFailed = true
                loading = false
                return
            }
            val crashReport: CrashReport = CrashReport.forThrowable(throwable, "Constructing RTM ModelPack")
            crashReport.addCategory("Initialization")
            tw.com.c_trec.rtmr.compat.pack.PackLoadReport.error("Constructing RTM ModelPack", throwable) // kept for /rtm packs
            if (threadSide == EnvType.CLIENT) {
                // NGTUtilClient.getMinecraft().addGraphicsAndWorldToCrashReport + displayCrashReport
                LoadThreadClientAccess.displayCrashReport(crashReport)
            } else {
                FixRtm.reportCrash(crashReport)
            }
        }
    }

    override fun run() {
        if (loadSpeed != UseOriginal) {
            runWithCrashReport {
                runThread()
            }
        } else {
            super.run()
        }
    }

    @Throws(InterruptedException::class)
    private fun runThread() {

        val guiUpdateThread = Thread {
            var barStateChanged = false
            while (this.loading) {
                if (this.parent.loadFinished) {
                    if (!barStateChanged) {
                        this.parent.setBarValue(0, ProgressState.CONSTRUCTING_MODEL)
                        val size = unConstructSets.size
                        this.parent.setBarMaxValue(1, size, "")
                        barStateChanged = true
                    }
                    this.parent.setBarValue(1, this.index.get(), lastLoadedModelName)
                }
                Thread.sleep(50L)
            }
        }
        guiUpdateThread.start()

        // the pool threads run below normal priority (LoadThreads.PRIORITY; the WorkStealing pool was
        // Executors.newWorkStealingPool = all logical processors at normal priority), and a gate lets fewer construct
        // tasks run at once while the heap is nearly full (MemoryThrottle). Same tasks, same code.
        val poolSize = when (loadSpeed) {
            UseOriginal -> error("must be erased")
            SingleThreaded -> 1
            MultiThreaded -> (Runtime.getRuntime().availableProcessors() / 3).coerceAtLeast(1)
            WorkStealing -> Runtime.getRuntime().availableProcessors()
        }
        val exec = when (loadSpeed) {
            UseOriginal -> error("must be erased")
            SingleThreaded -> Executors.newSingleThreadExecutor(
                LoadThreads.factory("fixrtm-ModelPackConstruct-pool"))
            MultiThreaded -> Executors.newFixedThreadPool(poolSize,
                LoadThreads.factory("fixrtm-ModelPackConstruct-pool"))
            // same as Executors.newWorkStealingPool() (parallelism = processors, async mode) with low-priority workers
            WorkStealing -> ForkJoinPool(poolSize,
                LoadThreads.forkJoinFactory("fixrtm-ModelPackConstruct-ws"), null, true)
        }
        val gate = ConcurrencyGate(poolSize)
        val throttle = MemoryThrottle(gate, poolSize).start()

        try {
            val futures = mutableListOf<Future<*>>()

            while (this.loading) {
                while (this.loading) { // 1.12: while (true); a stopped construct takes no more sets
                    val resourceSet = unConstructSets.poll() ?: break
                    futures += exec.submit {
                        gate.withPermit {
                            runWithCrashReport {
                                construct(resourceSet)
                            }
                        }
                    }
                }
                Thread.sleep(500L)
            }

            for (future in futures) {
                future.get()
            }
        } finally {
            throttle.close()
            exec.shutdown()
        }
    }

    private fun construct(set: ResourceSet<*>) {
        try {
            if (threadSide == EnvType.SERVER) {
                set.constructOnServer()
                set.state = ModelState.CONSTRUCTED
            } else if (!tw.com.c_trec.rtmr.modelpack.LazyConstruct.defer(set, threadSide)) {
                // with the lazy construct option a set is constructed on its first use instead
                set.constructOnClient()
                set.finishConstruct()
                set.state = ModelState.CONSTRUCTED
            }
            val index = index.incrementAndGet()
            lastLoadedModelName = set.config.name
            if (!MainConfig.reduceConstructModelLog) {
                NGTLog.debug("Construct Model : %s (%d / %d)", set.config.name, index, unConstructSets.size)
            } else {
                NGTLog.trace("Construct Model : %s (%d / %d)", set.config.name, index, unConstructSets.size)
            }
        } catch (throwable: Throwable) {
            // 1.12 rethrew this as ModelConstructingException into a crash report and model loading never finished, so
            // one broken model stopped every pack. Here only this model is logged and dropped; the loading finishes
            // with the rest.
            failed.incrementAndGet()
            ModelPackManager.INSTANCE.discardFailedSet(set, throwable)
            index.incrementAndGet()
        }
    }


    // see ModelPackConstructThread#stopConstruct
    override fun stopConstruct() {
        super.stopConstruct()
        loading = false
    }

    override fun setFinish(): Boolean {
        if (loadSpeed == UseOriginal) return super.setFinish()
        // failed sets are counted in index (skipped, see construct), so the loading finishes with the rest
        // (1.12.2 never finished: the crash report stopped the game, modelConstructed stayed false)
        return if (ModelPackManager.INSTANCE.unconstructSets.size == this.index.get()) {
            val failed = this.failed.get()
            if (failed != 0) {
                jp.ngt.rtm.RTMCore.LOGGER.error(
                    "[ModelPack] {} of {} model sets failed to construct and were skipped (errors above, /rtm packs)",
                    failed, ModelPackManager.INSTANCE.unconstructSets.size)
            }
            ModelPackManager.INSTANCE.unconstructSets.clear()
            ModelPackManager.INSTANCE.clearCache()
            this.loading = false
            true
        } else {
            false
        }
    }
}
