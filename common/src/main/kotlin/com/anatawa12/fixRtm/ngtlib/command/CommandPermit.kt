/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.ngtlib.command

import com.anatawa12.fixRtm.PermissionManager
import tw.com.c_trec.rtmr.ngtlib.command.LegacyCommand.getListOfStringsMatchingLastWord
import net.minecraft.server.MinecraftServer

// port: CommandBase#getListOfStringsMatchingLastWord -> tw.com.c_trec.rtmr.ngtlib.command.LegacyCommand (same rules),
//  MinecraftServer#getOnlinePlayerNames -> getPlayerNames
fun getTabCompletions(
    server: MinecraftServer,
    args: Array<String>,
): List<String> = when (args.size) {
    1 -> getListOfStringsMatchingLastWord(args, "list", "myname", "add", "remove")
    2 -> when (args[0]) {
        "add", "remove" -> getListOfStringsMatchingLastWord(args,
            server.playerNames.toMutableList().apply { add("-all") })
        else -> emptyList()
    }
    3 -> when (args[0]) {
        "add", "remove" -> getListOfStringsMatchingLastWord(args, PermissionManager.permissions)
        else -> emptyList()
    }
    else -> emptyList()
}
