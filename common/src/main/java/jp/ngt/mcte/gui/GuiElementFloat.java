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

package jp.ngt.mcte.gui;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;

import jp.ngt.mcte.editor.filter.Config;
import jp.ngt.ngtlib.gui.GuiScreenCustom;
import jp.ngt.ngtlib.gui.GuiTextFieldCustom;
import jp.ngt.ngtlib.util.NGTUtilClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class GuiElementFloat extends GuiTextFieldCustom implements IGuiElement {
    private final Config cfg;
    private final String paramName;

    public GuiElementFloat(int id, int x, int y, int w, int h, Config cfg, String key) {
        super(id, FontRenderer.get(), x, y, w, h, null);
        this.cfg = cfg;
        this.paramName = key;
        this.setText(String.valueOf(cfg.getFloat(key)));
    }

    @Override
    public void setFocused(boolean par1) {
        super.setFocused(par1);
        if (!par1) {
            this.updateValue();
        }
    }

    private void updateValue() {
        try {
            float value = Float.valueOf(this.getText());
            this.cfg.setFloat(this.paramName, value);
            this.setText(String.valueOf(this.cfg.getFloat(this.paramName)));
        } catch (NumberFormatException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void init(GuiScreenCustom gui) {
        gui.getTextFields().add(this);
    }

    @Override
    public void setYPos(int y) {
        this.y = y;
    }
}