/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.entity.train

import com.anatawa12.fixRtm.addEntityCrashInfoAboutModelSet
import jp.ngt.rtm.entity.train.EntityBogie
import net.minecraft.CrashReportCategory

/**
 * port (bug fix 2026-11-15, the same race is in 1.12 fixRTM): no NotifyUntracked any more, see
 * [com.anatawa12.fixRtm.network.NotifyUntracked].
 */
@Suppress("EXTENSION_SHADOWED_BY_MEMBER", "unused", "UnusedReceiverParameter")
fun EntityBogie.onRemovedFromWorld() {
}

@Suppress("EXTENSION_SHADOWED_BY_MEMBER", "unused")
fun EntityBogie.addEntityCrashInfo(category: CrashReportCategory) =
    addEntityCrashInfoAboutModelSet(category) { train?.resourceState?.resourceSet?.config }
