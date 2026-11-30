/// Copyright (c) 2022 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.rail

import jp.ngt.ngtlib.block.BlockUtil
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState
import kotlin.math.floor

// Block metadata:
// 0b0100: is diagonal flag
// 0b0011: direction id
object BlockMarker {
    const val MERGED_DAMAGE = 8

    @Suppress("UNUSED_PARAMETER")
    @JvmStatic
    fun onBlockPlacedBy(
        block: jp.ngt.rtm.rail.BlockMarker,
        world: Level,
        pos: BlockPos,
        state: BlockState,
        placer: LivingEntity,
        stack: ItemStack,
    ) {
        BlockUtil.setBlock(world, pos, block, getFaceMeta(placer), 2)
    }

    // NGTMath.floor(NGTMath.normalizeAngle((double)placer.rotationYaw + 180.0D) / 90.0D) & 3
    private val FACE_MAPPING = intArrayOf(
        2, 6, 3, 7, 0, 4, 1, 5
    )

    @JvmStatic
    fun getFaceMeta(placer: LivingEntity): Int {
        val angle = floor(placer.yRot / 45.0 + 0.5).toInt() and 7
        return FACE_MAPPING[angle]
    }
}
