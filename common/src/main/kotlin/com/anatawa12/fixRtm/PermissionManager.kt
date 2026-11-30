/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm

import com.anatawa12.fixRtm.api.IPermissionManager
import com.anatawa12.fixRtm.asm.config.MainConfig
import dev.architectury.platform.Platform
import net.minecraft.commands.CommandSource
import java.util.*
import jp.ngt.ngtlib.util.PermissionManager as NGTPermissionManager

object PermissionManager : IPermissionManager() {
    private val permissionsBacked = mutableSetOf<String>()

    val permissions get() = Collections.unmodifiableSet(permissionsBacked)

    override fun registerPermission(permission: String) {
        permissionsBacked.add(permission)
        if (com.anatawa12.fixRtm.asm.config.MainConfig.addNegativePermissionEnabled) {
            permissionsBacked.add("negative.$permission")
        }
    }

    // port: ICommandSender -> CommandSource
    override fun hasPermission(player: CommandSource, permission: String) {
        require(permission in permissions) { "permission not registerd: $player" }
        NGTPermissionManager.INSTANCE.hasPermission(player, permission)
    }

    /** port: called from RTMCore#onInitialize (1.12 FixRtm#preInit) */
    @JvmStatic
    fun registerBuiltinPermissions() {
        registerFixRtmPermissions()
        registerRTMPermissions()
        // port: Loader.instance().activeModList (modId "mcte") -> FabricLoader (MCTE is part of this mod, "provides": ["mcte"])
        if (Platform.isModLoaded("mcte"))
            registerMCTEPermissions()
    }

    private fun registerFixRtmPermissions() {
        if (MainConfig.addAllowAllPermissionEnabled)
            registerPermission("fixrtm.all_permit")
    }

    private fun registerRTMPermissions() {
        registerPermission("driveTrain")
        registerPermission("editVehicle")
        registerPermission("useCannon")
        registerPermission("useRazer")
        registerPermission("useGun")
        registerPermission("editRail")
        registerPermission("changeModel")
        registerPermission("editOrnament")
    }

    private fun registerMCTEPermissions() {
        registerPermission("useEditor")
    }
}
