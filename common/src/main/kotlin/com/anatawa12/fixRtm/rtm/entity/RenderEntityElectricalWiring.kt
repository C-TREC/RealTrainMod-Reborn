/// Copyright (c) 2022 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.entity

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyEntityRenderer
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient
import jp.ngt.rtm.electric.RenderElectricalWiring
import jp.ngt.rtm.entity.EntityElectricalWiring
import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import net.minecraft.client.renderer.entity.EntityRendererProvider
import org.lwjgl.opengl.GL12
import kotlin.math.floor

@Environment(EnvType.CLIENT)
class RenderEntityElectricalWiring(renderManager: EntityRendererProvider.Context) : LegacyEntityRenderer<EntityElectricalWiring>(renderManager) {
    override fun shouldRenderInPass(entity: EntityElectricalWiring, pass: Int): Boolean = entity.shouldRenderInPass(pass)

    override fun doRender(entity: EntityElectricalWiring, par2: Double, par4: Double, par6: Double, par8: Float, par9: Float) {
        val tile = entity.tileEW
        val pass = MinecraftForgeClient.getRenderPass()
        GL11.glPushMatrix()
        GL11.glEnable(32826)
        GL11.glTranslatef(par2.toFloat(), par4.toFloat(), par6.toFloat())

        if (tile.shouldRenderInPass(pass)) {
            GL11.glPushMatrix()
            GL11.glEnable(GL12.GL_RESCALE_NORMAL)
            GL11.glTranslated(floor(entity.x) - entity.x, floor(entity.y) - entity.y, floor(entity.z) - entity.z)
            RenderElectricalWiring.INSTANCE.renderAllWire(tile, 0.0, 0.0, 0.0, par9, pass)
            GL11.glPopMatrix()
        }

        GL11.glRotatef(entity.yRot, 0.0f, 1.0f, 0.0f)
        val modelsetmachine = entity.resourceState.resourceSet
        val machineconfig = modelsetmachine.config
        if (machineconfig.followRailAngle) {
            GL11.glRotatef(entity.xRot, 1.0f, 0.0f, 0.0f)
            GL11.glRotatef(entity.rotationRoll, 0.0f, 0.0f, 1.0f)
        }

        val i = MinecraftForgeClient.getRenderPass()
        modelsetmachine.modelObj.render(entity, machineconfig, i, par9)
        GL11.glPopMatrix()
    }
}
