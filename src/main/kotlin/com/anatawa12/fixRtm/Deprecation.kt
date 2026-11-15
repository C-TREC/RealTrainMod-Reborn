/// Copyright (c) 2022 anatawa12 and other contributors
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm

import com.anatawa12.fixRtm.Loggers.getLogger
import net.fabricmc.loader.api.FabricLoader

object Deprecation {
    private val LOGGER = getLogger("Deprecation")
    // port: FMLLaunchHandler.isDeobfuscatedEnvironment()
    @JvmStatic
    private val isDebugEnv = FabricLoader.getInstance().isDevelopmentEnvironment

    @JvmStatic
    fun found(name: String) {
        if (isDebugEnv) {
            throw DeprecationException(name)
        } else {
            LOGGER.warn("Deprecated function called", DeprecationException(name))
        }
    }


    class DeprecationException(val name: String) : RuntimeException("Deprecated function called!: $name")
}
