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

package jp.ngt.rtm.gui.vendor;

import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public abstract class VendorScreen {
    protected GuiTicketVendor vendor;

    public VendorScreen(GuiTicketVendor par1) {
        this.vendor = par1;
    }

    public abstract void init(int guiLeft, int guiTop);

    public abstract void onClickButton(GuiButton button);

    public void drawScreen() {
    }
}