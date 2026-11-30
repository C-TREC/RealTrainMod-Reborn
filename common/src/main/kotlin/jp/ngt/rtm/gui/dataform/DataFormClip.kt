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

package jp.ngt.rtm.gui.dataform

import jp.kaiz.kaizpatch.gui.GuiButtonWithScrollingListBox
import tw.com.c_trec.rtmr.compat.gui.GuiButton
import tw.com.c_trec.rtmr.compat.gui.LegacyGui
import tw.com.c_trec.rtmr.compat.gui.ScaledResolution
import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import net.minecraft.client.Minecraft
import org.lwjgl.opengl.GL11
import java.util.function.IntConsumer
import java.util.function.IntSupplier

// KaizPatchX behavior (user decision 2026-11-11): K DataFormClip.kt (DataForm GUI), on the port's 1.12 GUI compat layer.

internal data class DataFormClip(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    fun contains(x: Int, y: Int): Boolean = x >= left && x < right && y >= top && y < bottom

    fun intersects(x: Int, y: Int, width: Int, height: Int): Boolean =
        x < right && x + width > left && y < bottom && y + height > top

    /**
     * K: glPushAttrib(GL_SCISSOR_BIT), enable + glScissor, draw, glPopAttrib. The port's GL11 shim does not keep the
     * scissor state in its attrib stack (and the compat GUI draws immediately), so the previous scissor enable / box is
     * saved and restored on the real GL state here.
     */
    inline fun withScissor(mc: Minecraft, draw: () -> Unit) {
        val scale = ScaledResolution(mc).scaleFactor
        val displayHeight = LegacyGui.displayHeight()
        val wasEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)
        val previousBox = IntArray(4)
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, previousBox)
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST)
            GL11.glScissor(
                left * scale,
                displayHeight - bottom * scale,
                (right - left).coerceAtLeast(0) * scale,
                (bottom - top).coerceAtLeast(0) * scale
            )
            draw()
        } finally {
            GL11.glScissor(previousBox[0], previousBox[1], previousBox[2], previousBox[3])
            if (!wasEnabled) {
                GL11.glDisable(GL11.GL_SCISSOR_TEST)
            }
        }
    }
}

@Environment(EnvType.CLIENT)
internal class ClippedButton(
    id: Int,
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    text: String,
    private val clip: DataFormClip
) : GuiButton(id, x, y, width, height, text) {
    override fun drawButton(mc: Minecraft, mouseX: Int, mouseY: Int, partialTicks: Float) {
        clip.withScissor(mc) {
            if (clip.contains(mouseX, mouseY)) {
                super.drawButton(mc, mouseX, mouseY, partialTicks)
            } else {
                super.drawButton(mc, -1, -1, partialTicks)
            }
        }
    }

    override fun mousePressed(mc: Minecraft, x: Int, y: Int): Boolean =
        clip.contains(x, y) && super.mousePressed(mc, x, y)
}

@Environment(EnvType.CLIENT)
internal class ClippedScrollingListButton(
    id: Int,
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    index: () -> Int,
    displayStringList: List<String>,
    onSelect: Int.() -> Unit,
    private val clip: DataFormClip
) : GuiButtonWithScrollingListBox(
    id,
    x,
    y,
    width,
    height,
    IntSupplier { index() },
    displayStringList,
    "%s",
    IntConsumer { it.onSelect() }
) {
    override fun drawButton(mc: Minecraft, mouseX: Int, mouseY: Int, partialTicks: Float) {
        clip.withScissor(mc) {
            if (clip.contains(mouseX, mouseY)) {
                super.drawButton(mc, mouseX, mouseY, partialTicks)
            } else {
                super.drawButton(mc, -1, -1, partialTicks)
            }
        }
    }

    override fun mousePressed(mc: Minecraft, x: Int, y: Int): Boolean =
        clip.contains(x, y) && super.mousePressed(mc, x, y)
}
