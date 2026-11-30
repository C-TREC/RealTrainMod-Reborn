/// Copyright (c) 2022 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.item

import jp.ngt.ngtlib.block.TileEntityPlaceable
import net.minecraft.world.item.ItemStack

object ItemWithModelEx {
    @JvmStatic
    fun hasOffset(itemStack: ItemStack): Boolean {
        return itemStack.hasTag() && itemStack.tag!!.contains("yaw")
    }

    private fun getOffset(itemStack: ItemStack): FloatArray = itemStack.tag?.let { nbt ->
        val offsetX = nbt.getFloat("offsetX")
        val offsetY = nbt.getFloat("offsetY")
        val offsetZ = nbt.getFloat("offsetZ")
        floatArrayOf(offsetX, offsetY, offsetZ)
    } ?: FloatArray(3)

    private fun getRotation(itemStack: ItemStack): Float {
        return itemStack.tag?.getFloat("yaw") ?: 0f
    }

    private fun setOffset(itemStack: ItemStack, offsetX: Float, offsetY: Float, offsetZ: Float) {
        val nbt = itemStack.orCreateTag
        nbt.putFloat("offsetX", offsetX)
        nbt.putFloat("offsetY", offsetY)
        nbt.putFloat("offsetZ", offsetZ)
    }

    private fun setRotation(itemStack: ItemStack, rotation: Float) {
        val nbt = itemStack.orCreateTag
        nbt.putFloat("yaw", rotation)
    }

    @JvmStatic
    fun copyOffsetToItemStack(tileEntity: TileEntityPlaceable, itemStack: ItemStack) {
        setOffset(itemStack, tileEntity.offsetX, tileEntity.offsetY, tileEntity.offsetZ)
        setRotation(itemStack, tileEntity.rotation)
    }

    @JvmStatic
    fun applyOffsetToTileEntity(itemStack: ItemStack, tile: TileEntityPlaceable) {
        if (hasOffset(itemStack)) {
            val offset: FloatArray = getOffset(itemStack)
            tile.setOffset(offset[0], offset[1], offset[2], true)
            tile.setRotation(getRotation(itemStack), true)
        }
    }
}
