/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

@file:JvmName("RailRenderSampling")

package jp.ngt.rtm.render

import jp.apple.appleextended.rail.util.RailMapSection
import jp.ngt.rtm.rail.util.RailMap
import kotlin.math.ceil
import kotlin.math.max

// KaizPatchX behavior (user decision 2026-11-11): K jp/ngt/rtm/render/RailRenderSampling.kt. Sectioned rails
// (AppleExtended RailMapSection = K jp.kaiz.kaizpatch.rtm.rail.util.RailMapSection, same fields) sample the whole
// logical rail with max(length*2, minimumSplit) and keep GLOBAL indices, so `pos % n` patterns line up across seams.

data class RailRenderSamplePlan(
    val source: RailMap,
    val split: Int,
    val startIndex: Int,
    val endIndexExclusive: Int,
    val isSectioned: Boolean,
) {
    val logicalSampleCount: Int
        get() = split + 1

    val sampleCount: Int
        get() = max(0, endIndexExclusive - startIndex)

    val indices: IntRange
        get() = startIndex until endIndexExclusive

    fun getRailPos(index: Int): DoubleArray = source.getRailPos(split, index)

    fun getRailHeight(index: Int): Double = source.getRailHeight(split, index)

    fun getRailYaw(index: Int): Float = source.getRailYaw(split, index)

    fun getRailPitch(index: Int): Float = source.getRailPitch(split, index)

    fun getRailRoll(index: Int): Float = source.getRailRoll(split, index)
}

fun createRailRenderSamplePlan(railMap: RailMap, minimumSplit: Int = 0): RailRenderSamplePlan {
    val section = railMap as? RailMapSection
    val source: RailMap = section?.source ?: railMap
    val split = max(railRenderSplit(source.length), minimumSplit)
    if (section == null) {
        return RailRenderSamplePlan(source, split, 0, split + 1, false)
    }

    val startIndex = firstIndexAtOrAfter(section.startRatio, split)
    val endIndexExclusive = if (section.endRatio >= 1.0) {
        split + 1
    } else {
        firstIndexAtOrAfter(section.endRatio, split)
    }
    return RailRenderSamplePlan(source, split, startIndex, endIndexExclusive, true)
}

fun railRenderSplit(length: Double): Int = max(0, (length.toFloat() * SAMPLES_PER_METER).toInt())

private fun firstIndexAtOrAfter(ratio: Double, split: Int): Int {
    val boundedRatio = ratio.coerceIn(0.0, 1.0)
    return ceil(boundedRatio * split).toInt().coerceIn(0, split)
}

private const val SAMPLES_PER_METER = 2.0F
