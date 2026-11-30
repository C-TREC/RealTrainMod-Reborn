/// Copyright (c) 2019 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm

import com.anatawa12.fixRtm.rtm.modelpack.modelset.dummies.DummyModelObject
import jp.ngt.ngtlib.block.BlockContainerCustom
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer
import jp.ngt.ngtlib.util.NGTRegHandler
import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.material.MapColor
import net.minecraft.world.level.material.PushReaction
import net.minecraft.world.phys.AABB

/**
 * fixRTM's debug block "fix-rtm:test" (no creative tab; /give only): its tile entity renders a [DummyModelObject].
 * port: 1.12 Material.WOOD; 1.12 registered TestTileEntity only on the client (ClientRegistry.registerTileEntity,
 * id "minecraft:test"); 1.20 needs the block entity type on both sides, registered as "fix-rtm:test".
 */
object TestBlock : BlockContainerCustom(LegacyBlockProps.of(WOOD)) {
    override fun createNewTileEntity(pos: BlockPos, state: BlockState): BlockEntity = TestTileEntity(pos, state)

    private var registered = false

    /** 1.12 FixRtm.registerBlock / registerItem (RegistryEvent.Register) */
    fun register() {
        if (registered) return
        registered = true
        // 1.12: setRegistryName("test") without setUnlocalizedName -> "tile.null"; ItemBlock(TestBlock) = TestItem
        NGTRegHandler.register(this, "test", "null", null, FixRtm.MODID)
        NGTRegHandler.registerTileEntity(TestTileEntity::class.java, ::TestTileEntity, "test", FixRtm.MODID, this)
    }

    /** 1.12 FixRtm.registerModel: ClientRegistry.registerTileEntity(TestTileEntity::class.java, "test", TestSPRenderer) */
    @Environment(EnvType.CLIENT)
    fun registerRenderer() {
        dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(NGTRegHandler.getTileEntityType(TestTileEntity::class.java)) { TestSPRenderer }
    }
}

/** 1.12 Material.WOOD: MapColor.WOOD, opaque, blocks movement, no tool needed (port: burning is not modelled) */
private val WOOD = LegacyMaterial("wood", MapColor.WOOD, false, PushReaction.NORMAL, false, false, true, true)

class TestTileEntity(pos: BlockPos, state: BlockState) :
    BlockEntity(NGTRegHandler.getTileEntityType(TestTileEntity::class.java), pos, state)

@Environment(EnvType.CLIENT)
object TestSPRenderer : TileEntitySpecialRenderer<TestTileEntity>() {
    val dummyModelObject = DummyModelObject(AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0),
        "test block",
        Direction.values().toSet())

    override fun render(
        te: TestTileEntity,
        x: Double,
        y: Double,
        z: Double,
        partialTicks: Float,
        destroyStage: Int,
        alpha: Float,
    ) {
        GL11.glPushMatrix()
        GL11.glTranslated(x, y, z)

        dummyModelObject.renderAll(false)

        GL11.glPopMatrix()
    }
}
