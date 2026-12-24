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
    private val registered = mutableSetOf<String>()

    /**
     * the registered names with the ones the two options add: fixRTM's own "allow all" first, and the negative of
     * each. Built from the options each time, so the config screen can change them while the game runs.
     */
    val permissions: Set<String>
        get() {
            val names = LinkedHashSet<String>()
            if (MainConfig.addAllowAllPermissionEnabled) addWithNegative(names, "fixrtm.all_permit")
            registered.forEach { addWithNegative(names, it) }
            return Collections.unmodifiableSet(names)
        }

    private fun addWithNegative(names: MutableSet<String>, permission: String) {
        names.add(permission)
        if (MainConfig.addNegativePermissionEnabled) names.add("negative.$permission")
    }

    override fun registerPermission(permission: String) {
        registered.add(permission)
    }

    // ICommandSender -> CommandSource
    override fun hasPermission(player: CommandSource, permission: String) {
        require(permission in permissions) { "permission not registerd: $player" }
        NGTPermissionManager.INSTANCE.hasPermission(player, permission)
    }

    /** called from RTMCore#onInitialize (1.12 FixRtm#preInit) */
    @JvmStatic
    fun registerBuiltinPermissions() {
        registerRTMPermissions()
        // Loader.instance().activeModList (modId "mcte") -> FabricLoader (MCTE is part of this mod, "provides": ["mcte"])
        if (Platform.isModLoaded("mcte"))
            registerMCTEPermissions()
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
