/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.modelpack.init

import jp.ngt.rtm.modelpack.modelset.ResourceSet
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

class UnconstructSetsQueue {
    private val count = AtomicInteger()
    private val backed = ConcurrentLinkedQueue<ResourceSet<*>>()

    @get:JvmName("size")
    val size get() = count.get()

    fun add(resourceSet: ResourceSet<*>) {
        count.getAndIncrement()
        backed.add(resourceSet)
    }

    fun poll(): ResourceSet<*>? = backed.poll()

    fun clear() {
    }

    // port: AppleExtended PackReloader reached count / backed by reflection (resetModelPackSystem, isSystemBusy)
    /** AppleExtended PackReloader#resetModelPackSystem: count.set(0); backed.clear() */
    fun resetForReload() {
        count.set(0)
        backed.clear()
    }

    /** AppleExtended PackReloader: sets still waiting for a construct thread (backed.size) */
    fun pendingCount(): Int = backed.size
}
