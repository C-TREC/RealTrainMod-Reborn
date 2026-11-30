/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.gui;

import net.minecraft.client.Minecraft;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class GuiButtonCustom extends GuiButton {
    private final net.minecraft.client.gui.screens.Screen screen;
    private final List<String> tips = new ArrayList<>();

    public GuiButtonCustom(int buttonId, int x, int y, int widthIn, int heightIn, String buttonText, net.minecraft.client.gui.screens.Screen pScr) {
        super(buttonId, x, y, widthIn, heightIn, buttonText);
        this.screen = pScr;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY, float ptick) {
        super.drawButton(mc, mouseX, mouseY, ptick);

        if (this.hovered && !this.tips.isEmpty()) {
            GuiScreenCustom.drawHoveringTextS(this.tips, mouseX, mouseY, this.screen);
        }
    }

    public GuiButtonCustom addTips(String par1) {
        if (par1 != null) {
            this.tips.add(par1);
        }
        return this;
    }
}