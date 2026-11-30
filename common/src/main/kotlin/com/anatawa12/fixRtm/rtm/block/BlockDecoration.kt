/// Copyright (c) 2022 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.block

import jp.ngt.rtm.RTMItem
import jp.ngt.rtm.block.tileentity.TileEntityDecoration
import jp.ngt.rtm.item.ItemDecoration
import net.minecraft.core.BlockPos
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level

fun getPickBlock(world: Level, pos: BlockPos): ItemStack {
    val tileEntity = world.getBlockEntity(pos)
    if (tileEntity is TileEntityDecoration) {
        val itemStack = ItemStack(RTMItem.decoration_block)
        ItemDecoration.setModel(itemStack, tileEntity.modelName)
        return itemStack
    }
    return ItemStack.EMPTY
}
