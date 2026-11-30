/// Copyright (c) 2022 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.block

import com.anatawa12.fixRtm.gui.GuiId
import com.anatawa12.fixRtm.openGui
import com.anatawa12.fixRtm.rtm.item.ItemWithModelEx
import jp.ngt.ngtlib.block.BlockArgHolder
import jp.ngt.ngtlib.block.TileEntityPlaceable
import jp.ngt.ngtlib.item.ItemUtil
import jp.ngt.rtm.RTMCore
import jp.ngt.rtm.RTMItem
import jp.ngt.rtm.item.ItemInstalledObject
import jp.ngt.rtm.modelpack.IResourceSelector
import net.minecraft.core.BlockPos
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level

object BlockOrnamentMain {
    @JvmStatic
    fun onBlockActivated(holder: BlockArgHolder): Boolean {
        if (holder.player.mainHandItem.item == RTMItem.crowbar) {
            if (holder.world.isClientSide) holder.player.openGui(GuiId.ChangeOffset, holder.player.level(), holder.blockPos)
            return true
        }
        if (holder.player.isShiftKeyDown) {
            if (holder.world.isClientSide)
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.player, RTMCore.MODID, RTMCore.guiIdSelectTileEntityModel.toInt(),
                    holder.player.level(), holder.blockPos.x, holder.blockPos.y, holder.blockPos.z)
            return true
        }
        return false
    }

    @JvmStatic
    fun getPickBlock(world: Level, pos: BlockPos, type: ItemInstalledObject.IstlObjType): ItemStack {
        val tileEntity = world.getBlockEntity(pos)
        if (tileEntity is IResourceSelector<*>) {
            val itemStack = ItemUtil.create(RTMItem.installedObject, 1, type.id.toInt())
            @Suppress("UNCHECKED_CAST")
            (RTMItem.installedObject as ItemInstalledObject).setModelState(itemStack, tileEntity.resourceState as jp.ngt.rtm.modelpack.state.ResourceState<Nothing>)

            if (Client.isCtrlKeyDown() && tileEntity is TileEntityPlaceable) {
                ItemWithModelEx.copyOffsetToItemStack(tileEntity, itemStack)
            }
            return itemStack
        }
        return ItemStack.EMPTY
    }

    /** 1.12 GuiScreen.isCtrlKeyDown(); pick block is a client action */
    private object Client {
        fun isCtrlKeyDown(): Boolean =
            dev.architectury.platform.Platform.getEnv() == net.fabricmc.api.EnvType.CLIENT &&
                    ClientKeys.ctrl()
    }
}

@net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
private object ClientKeys {
    fun ctrl(): Boolean = net.minecraft.client.gui.screens.Screen.hasControlDown()
}
