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

import com.anatawa12.fixRtm.ngtlib.gui.GUINumberFieldCustom;
import tw.com.c_trec.rtmr.compat.gui.GuiTextField;
import tw.com.c_trec.rtmr.compat.gui.GuiContainer;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public abstract class GuiContainerCustom extends GuiContainer {
    private static int NEXT_FIELD_ID;

    protected boolean drawTextBox = true;

    public GuiContainerCustom(net.minecraft.world.inventory.AbstractContainerMenu par1) {
        super(par1);
    }

    protected List<GuiTextField> textFields = new ArrayList<GuiTextField>();
    protected GuiTextField currentTextField;

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        NEXT_FIELD_ID = 0;
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        Keyboard.enableRepeatEvents(false);
    }

    protected GuiTextFieldCustom setTextField(int xPos, int yPos, int w, int h, String text) {
        GuiTextFieldCustom guitextfieldcustom = new GuiTextFieldCustom(NEXT_FIELD_ID++, this.fontRenderer, xPos, yPos, w, h, this);
        return configureTextField(guitextfieldcustom, text);
    }

    protected GUINumberFieldCustom setIntegerField(int xPos, int yPos, int w, int h, String text) {
        return configureTextField(new GUINumberFieldCustom(NEXT_FIELD_ID++, this.fontRenderer, xPos, yPos, w, h, this, false), text);
    }

    protected GUINumberFieldCustom setFloatField(int xPos, int yPos, int w, int h, String text) {
        return configureTextField(new GUINumberFieldCustom(NEXT_FIELD_ID++, this.fontRenderer, xPos, yPos, w, h, this, true), text);
    }

    protected <T extends GuiTextFieldCustom> T configureTextField(T guitextfieldcustom, String text) {
        guitextfieldcustom.setMaxStringLength(32767);
        guitextfieldcustom.setFocused(false);
        guitextfieldcustom.setText(text);
        this.textFields.add(guitextfieldcustom);
        return guitextfieldcustom;
    }

    @Override
    protected void mouseClicked(int par1, int par2, int par3) throws IOException {
        super.mouseClicked(par1, par2, par3);

        for (GuiTextField field : this.textFields) {
            field.mouseClicked(par1, par2, par3);
            if (field.isFocused()) {
                this.currentTextField = field;
                this.onTextFieldClicked(field);
                break;
            }
        }
    }

    protected void onTextFieldClicked(GuiTextField field) {
    }

    @Override
    protected void keyTyped(char par1, int par2) throws IOException {
        super.keyTyped(par1, par2);

        if (par2 == Keyboard.KEY_TAB) {
            if (this.currentTextField != null) {
                this.currentTextField.setFocused(false);
            }
            int index = (this.textFields.indexOf(this.currentTextField) + 1) % this.textFields.size();
            this.currentTextField = this.textFields.get(index);
            this.currentTextField.setFocused(true);
            this.currentTextField.setCursorPositionEnd();
            this.currentTextField.setSelectionPos(0);
        } else if (this.currentTextField != null) {
            this.currentTextField.textboxKeyTyped(par1, par2);
        }
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        if (this.drawTextBox) {
            for (GuiTextField field : this.textFields) {
                field.drawTextBox();
            }
        }

        super.drawScreen(par1, par2, par3);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();

        if (this.currentTextField != null) {
            this.currentTextField.updateCursorCounter();
        }
    }

    @Override
    public void drawHoveringText(List<String> textLines, int x, int y) {
        super.drawHoveringText(textLines, x, y);
    }
}
