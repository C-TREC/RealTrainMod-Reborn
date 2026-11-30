/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.ngtlib.item.craft

import net.minecraft.core.registries.Registries
import net.minecraft.tags.TagKey
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import java.util.concurrent.ConcurrentHashMap

/**
 * fixRTM: OreDictionary.getOreIDs without the exception 1.12 threw for an empty stack.
 * port: 1.20 has no ore dictionary; its counterpart are item tags. Each item tag gets a stable int id (in the order
 * the ids are first asked for, as OreDictionary numbered ore names in registration order), and the ids of the
 * stack's tags are returned, so callers comparing ore ids (NGTLib ShapedRecipes55) keep working.
 */
object OreDictionaryUtil {
    private val ids = ConcurrentHashMap<TagKey<Item>, Int>()
    private val names = ConcurrentHashMap<Int, TagKey<Item>>()

    @JvmStatic
    fun getOreIDs(stack: ItemStack): IntArray {
        return if (stack.isEmpty) intArrayOf() else stack.tags.mapToInt { getOreID(it) }.sorted().toArray()
    }

    /** OreDictionary.getOreID(name): the id of an item tag ("c:ingots/steel", or "ingotSteel"-style names are not mapped) */
    @JvmStatic
    @Synchronized
    fun getOreID(tag: TagKey<Item>): Int = ids.getOrPut(tag) { ids.size.also { names[it] = tag } }

    @JvmStatic
    fun getOreID(name: String): Int = getOreID(TagKey.create(Registries.ITEM, net.minecraft.resources.ResourceLocation(name)))

    /** OreDictionary.getOreName(id) */
    @JvmStatic
    fun getOreName(id: Int): String = names[id]?.location?.toString() ?: "Unknown"
}
