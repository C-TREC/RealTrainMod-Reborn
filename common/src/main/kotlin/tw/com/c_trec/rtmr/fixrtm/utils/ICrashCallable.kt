/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package tw.com.c_trec.rtmr.fixrtm.utils

import java.util.concurrent.Callable

/**
 * port: stand-in for Forge 1.12 `net.minecraftforge.fml.common.ICrashCallable`. Forge added every registered callable
 * to the "System Details" of each crash report as `label: call()`; here [com.anatawa12.fixRtm.FixRtm.crashCallable]
 * is added the same way by `tw.com.c_trec.rtmr.mixin.fixrtm.CrashReportMixin`.
 */
interface ICrashCallable : Callable<String> {
    fun getLabel(): String
}
