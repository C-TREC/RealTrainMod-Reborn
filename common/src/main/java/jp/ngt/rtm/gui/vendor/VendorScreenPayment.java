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

/**
 * 支払画面
 */
@Environment(EnvType.CLIENT)
public class VendorScreenPayment extends VendorScreen {
    public VendorScreenPayment(GuiTicketVendor par1) {
        super(par1);
    }

    @Override
    public void init(int guiLeft, int guiTop) {
        ;
    }

    @Override
    public void onClickButton(GuiButton button) {
        ;
    }
}