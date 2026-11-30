/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm

import net.fabricmc.api.EnvType
import java.util.concurrent.ConcurrentLinkedQueue

object ThreadUtil {
    @JvmStatic
    fun runOnClientThread(block: Action) {
        client.add(block)
    }

    @JvmStatic
    fun runOnServerThread(block: Action) {
        server.add(block)
    }

    @JvmStatic
    fun runOnMainThread(side: EnvType, block: Action) {
        if (side == EnvType.CLIENT) runOnClientThread(block)
        else runOnServerThread(block)
    }

    fun interface Action {
        operator fun invoke()
    }

    // port: Forge TickEvent subscribers without a phase check, i.e. run at both START and END of the tick.
    //  Called from Fabric START/END tick events (RTMCore / RTMClient).
    fun onClientTick() {
        while (true) (client.poll() ?: return)()
    }

    fun onServerTick() {
        while (true) {
            val task = server.poll() ?: return
            // port (security, user decision 2026-11-14): 1.12 ran packet handlers through addScheduledTask, whose
            // FutureTask caught and logged an exception. Uncaught here it left the Fabric tick event and crashed the
            // server, so one malformed packet (e.g. "notch:x", or "StartCrafting" without the work bench open) stopped it.
            try {
                task()
            } catch (e: Exception) {
                Loggers.getLogger("ThreadUtil").error("Error executing a scheduled server task", e)
            }
        }
    }

    private val client = ConcurrentLinkedQueue<Action>()
    private val server = ConcurrentLinkedQueue<Action>()
}
