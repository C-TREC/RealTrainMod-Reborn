/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.gui

import com.anatawa12.fixRtm.gui.GuiId.ChangeOffset
import com.anatawa12.fixRtm.gui.GuiId.values
import jp.ngt.ngtlib.block.TileEntityPlaceable
import tw.com.c_trec.rtmr.compat.gui.IGuiHandler
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level

class GuiHandler : IGuiHandler {
    override fun getServerGuiElement(ID: Int, player: Player?, world: Level?, x: Int, y: Int, z: Int): Any? {
        return when (values()[ID]) {
            ChangeOffset -> null
        }
    }

    override fun getClientGuiElement(ID: Int, player: Player?, world: Level?, x: Int, y: Int, z: Int): Any? {
        return when (values()[ID]) {
            ChangeOffset -> GuiHandlerClient.changeOffset(world!!.getBlockEntity(BlockPos(x, y, z)) as TileEntityPlaceable)
        }
    }
}

/** port: client GUI classes are only referenced from here (dedicated servers never load it) */
@net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
internal object GuiHandlerClient {
    fun changeOffset(tile: TileEntityPlaceable): Any = GuiChangeOffset(tile)
}
