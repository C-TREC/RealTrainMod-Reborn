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

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.gui.GuiButtonColored;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import jp.ngt.rtm.network.PacketNotice;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * AppleExtended 1.12 behavior (user decision 2026-11-14): "Ticket" / "Ticket book" send a {@code vendor:ticket} /
 * {@code vendor:ticketbook} notice to the server, whose PacketNoticeHandlerServer drops a free single ticket
 * (ticket meta 1) / ticket book (ticketBook meta 11) at the player. KaizPatchX instead opened the price selection
 * screen (VendorScreenSelectPrice), whose price buttons do nothing. The notice is sent while this container screen
 * (ContainerTicketVendor) is open.
 */
@Environment(EnvType.CLIENT)
public class VendorScreenSelectTicket extends VendorScreen {
    public VendorScreenSelectTicket(GuiTicketVendor par1) {
        super(par1);
    }

    @Override
    public void init(int guiLeft, int guiTop) {
        this.vendor.addButtonToGUI(new GuiButtonColored(10, guiLeft + 24, guiTop + 20, 100, 50, "Ticket", 0x00FFFF, 0x000000));
        this.vendor.addButtonToGUI(new GuiButtonColored(11, guiLeft + 132, guiTop + 20, 100, 50, "Ticket book", 0x50FF30, 0x000000));
    }

    @Override
    public void onClickButton(GuiButton button) {
        if (button.id == 10) {
            this.sendTicket("vendor:ticket");
        } else if (button.id == 11) {
            this.sendTicket("vendor:ticketbook");
        }
    }

    private void sendTicket(String par1) {
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, par1, this.vendor.mc.player));
    }
}
