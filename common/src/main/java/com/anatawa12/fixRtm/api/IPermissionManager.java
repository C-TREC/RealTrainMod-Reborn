/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.api;

import net.minecraft.commands.CommandSource;

/**
 * the endpoint for permissions.
 * This is not stable for implementation, just for use
 */
public abstract class IPermissionManager {
   @SuppressWarnings("deprecation")
   IPermissionManager INSTANCE = ApiBridge.INSTANCE.getPermissions();

   public abstract void registerPermission(String permission);

   // port: ICommandSender -> CommandSource
   public abstract void hasPermission(CommandSource player, String permission);
}
