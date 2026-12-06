/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.rtm.modelpack.modelset.dummies

import com.anatawa12.fixRtm.DummyModelPackManager
import jp.ngt.ngtlib.io.FileType
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11
import jp.ngt.ngtlib.renderer.model.GroupObject
import jp.ngt.ngtlib.renderer.model.IModelNGT
import jp.ngt.ngtlib.renderer.model.Material
import jp.ngt.ngtlib.util.NGTUtilClient
import tw.com.c_trec.rtmr.compat.gui.FontRenderer
import net.minecraft.core.Direction
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/** fixRTM's model of a missing model: a textured box with the model name written on the listed faces */
class DummyModelObject(
    val aabb: AABB,
    val name: String,
    val drawFaces: Set<Direction>,
    val rotate: Vec3 = Vec3.ZERO,
    val rotate1: Double = 0.0,
    val nameOnly: Boolean = false,
) : IModelNGT {
    override fun getMaterials() = Companion.materials

    val aabbGlListId by lazy { getGlListId(aabb) }

    override fun renderAll(smoothing: Boolean) {
        // port (lazy construct option, user decision 2026-12-06): the stand-in for a set being built in the background
        // draws nothing (not the "missing model" box) until the real set is there
        if (name == tw.com.c_trec.rtmr.modelpack.LazyConstruct.STAND_IN_NAME) return
        GL11.glPushMatrix()
        if (smoothing) {
            GL11.glShadeModel(GL11.GL_SMOOTH)
        }
        GL11.glRotated(rotate1, rotate.x, rotate.y, rotate.z)

        val renderer = FontRenderer.get()

        aabb.apply {
            NGTUtilClient.bindTexture(resourceLocation)

            if (!nameOnly) {
                GL11.glCallList(aabbGlListId)
            }

            val center = center
            if (Direction.DOWN in drawFaces) {
                GL11.glPushMatrix()
                GL11.glTranslated(center.x, minY - 0.01, center.z)
                GL11.glRotated(-90.0, 1.0, 0.0, 0.0)
                GL11.glScaled(0.01, 0.01, 0.01)
                renderer.drawCenterString(name, 0, 0, 0xFFFFFF)
                GL11.glPopMatrix()
            }
            if (Direction.UP in drawFaces) {
                GL11.glPushMatrix()
                GL11.glTranslated(center.x, maxY + 0.01, center.z)
                GL11.glRotated(90.0, 1.0, 0.0, 0.0)
                GL11.glScaled(0.01, 0.01, 0.01)
                renderer.drawCenterString(name, 0, 0, 0xFFFFFF)
                GL11.glPopMatrix()
            }
            if (Direction.SOUTH in drawFaces) {
                GL11.glPushMatrix()
                GL11.glTranslated(center.x, center.y, maxZ + 0.01)
                GL11.glRotated(180.0, 0.0, 1.0, 0.0)
                GL11.glRotated(180.0, 0.0, 0.0, 1.0)
                GL11.glScaled(0.01, 0.01, 0.01)
                renderer.drawCenterString(name, 0, 0, 0xFFFFFF)
                GL11.glPopMatrix()
            }
            if (Direction.NORTH in drawFaces) {
                GL11.glPushMatrix()
                GL11.glTranslated(center.x, center.y, minZ - 0.01)
                GL11.glRotated(0.0, 0.0, 1.0, 0.0)
                GL11.glRotated(180.0, 0.0, 0.0, 1.0)
                GL11.glScaled(0.01, 0.01, 0.01)
                renderer.drawCenterString(name, 0, 0, 0xFFFFFF)
                GL11.glPopMatrix()
            }
            if (Direction.EAST in drawFaces) {
                GL11.glPushMatrix()
                GL11.glTranslated(maxX + 0.01, center.y, center.z)
                GL11.glRotated(270.0, 0.0, 1.0, 0.0)
                GL11.glRotated(180.0, 0.0, 0.0, 1.0)
                GL11.glScaled(0.01, 0.01, 0.01)
                renderer.drawCenterString(name, 0, 0, 0xFFFFFF)
                GL11.glPopMatrix()
            }
            if (Direction.WEST in drawFaces) {
                GL11.glPushMatrix()
                GL11.glTranslated(minX - 0.01, center.y, center.z)
                GL11.glRotated(90.0, 0.0, 1.0, 0.0)
                GL11.glRotated(180.0, 0.0, 0.0, 1.0)
                GL11.glScaled(0.01, 0.01, 0.01)
                renderer.drawCenterString(name, 0, 0, 0xFFFFFF)
                GL11.glPopMatrix()
            }
        }

        GL11.glPopMatrix()
        return
    }

    override fun renderPart(smoothing: Boolean, partName: String) {
        renderAll(smoothing)
    }

    override fun renderOnly(smoothing: Boolean, vararg groupNames: String) {
        renderAll(smoothing)
    }

    override fun getGroupObjects(): List<GroupObject> = listOf()

    private val type = FileType("dummy_model_type", "dummy model made by anatawa12")

    override fun getType(): FileType = type

    override fun getDrawMode(): Int = 4

    override fun getSize(): FloatArray = floatArrayOf(
        aabb.minX.toFloat(),
        aabb.minY.toFloat(),
        aabb.minZ.toFloat(),
        aabb.maxX.toFloat(),
        aabb.maxY.toFloat(),
        aabb.maxZ.toFloat()
    )

    companion object {
        val resourceLocation = ResourceLocation("fix-rtm", "textures/ajwm5.png")

        val material = Material(0, resourceLocation)
        val materials = mapOf(DummyModelPackManager.getDummyName("") to Material(0, null))

        /** render thread only (GL lists) */
        val glListIds = mutableMapOf<AABB, Int>()
        fun getGlListId(aabb: AABB): Int {
            if (glListIds[aabb] != null) return glListIds[aabb]!!

            val id = GL11.glGenLists(1)
            GL11.glNewList(id, GL11.GL_COMPILE)

            GL11.glBegin(GL11.GL_QUADS)

            GL11.glTexCoord2d(1.0, 0.0); GL11.glVertex3d(aabb.maxX, aabb.minY, aabb.minZ)
            GL11.glTexCoord2d(1.0, 1.0); GL11.glVertex3d(aabb.maxX, aabb.minY, aabb.maxZ)
            GL11.glTexCoord2d(0.0, 1.0); GL11.glVertex3d(aabb.minX, aabb.minY, aabb.maxZ)
            GL11.glTexCoord2d(0.0, 0.0); GL11.glVertex3d(aabb.minX, aabb.minY, aabb.minZ)

            GL11.glTexCoord2d(1.0, 1.0); GL11.glVertex3d(aabb.minX, aabb.maxY, aabb.maxZ)
            GL11.glTexCoord2d(1.0, 0.0); GL11.glVertex3d(aabb.minX, aabb.maxY, aabb.minZ)
            GL11.glTexCoord2d(0.0, 0.0); GL11.glVertex3d(aabb.minX, aabb.minY, aabb.minZ)
            GL11.glTexCoord2d(0.0, 1.0); GL11.glVertex3d(aabb.minX, aabb.minY, aabb.maxZ)

            GL11.glTexCoord2d(1.0, 1.0); GL11.glVertex3d(aabb.maxX, aabb.maxY, aabb.minZ)
            GL11.glTexCoord2d(1.0, 0.0); GL11.glVertex3d(aabb.maxX, aabb.minY, aabb.minZ)
            GL11.glTexCoord2d(0.0, 0.0); GL11.glVertex3d(aabb.minX, aabb.minY, aabb.minZ)
            GL11.glTexCoord2d(0.0, 1.0); GL11.glVertex3d(aabb.minX, aabb.maxY, aabb.minZ)

            GL11.glTexCoord2d(0.0, 0.0); GL11.glVertex3d(aabb.minX, aabb.maxY, aabb.minZ)
            GL11.glTexCoord2d(0.0, 1.0); GL11.glVertex3d(aabb.minX, aabb.maxY, aabb.maxZ)
            GL11.glTexCoord2d(1.0, 1.0); GL11.glVertex3d(aabb.maxX, aabb.maxY, aabb.maxZ)
            GL11.glTexCoord2d(1.0, 0.0); GL11.glVertex3d(aabb.maxX, aabb.maxY, aabb.minZ)

            GL11.glTexCoord2d(1.0, 0.0); GL11.glVertex3d(aabb.maxX, aabb.maxY, aabb.minZ)
            GL11.glTexCoord2d(1.0, 1.0); GL11.glVertex3d(aabb.maxX, aabb.maxY, aabb.maxZ)
            GL11.glTexCoord2d(0.0, 1.0); GL11.glVertex3d(aabb.maxX, aabb.minY, aabb.maxZ)
            GL11.glTexCoord2d(0.0, 0.0); GL11.glVertex3d(aabb.maxX, aabb.minY, aabb.minZ)

            GL11.glTexCoord2d(1.0, 0.0); GL11.glVertex3d(aabb.maxX, aabb.minY, aabb.maxZ)
            GL11.glTexCoord2d(1.0, 1.0); GL11.glVertex3d(aabb.maxX, aabb.maxY, aabb.maxZ)
            GL11.glTexCoord2d(0.0, 1.0); GL11.glVertex3d(aabb.minX, aabb.maxY, aabb.maxZ)
            GL11.glTexCoord2d(0.0, 0.0); GL11.glVertex3d(aabb.minX, aabb.minY, aabb.maxZ)

            GL11.glEnd()

            GL11.glEndList()

            glListIds[aabb] = id
            return id
        }
    }
}

/** fixRTM TestBlock.kt */
fun FontRenderer.drawCenterString(value: String, x: Int, y: Int, color: Int = 0, dropShadow: Boolean = false) {
    val with = getStringWidth(value)
    drawString(value, x - with / 2.0f, y - 4f, color, dropShadow)
}
