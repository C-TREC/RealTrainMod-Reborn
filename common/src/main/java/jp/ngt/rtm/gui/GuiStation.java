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

package jp.ngt.rtm.gui;

import jp.ngt.ngtlib.gui.GuiScreenCustom;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.block.tileentity.TileEntityStation;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiTextField;
import jp.ngt.rtm.network.PacketStationData;
import net.minecraft.client.resources.language.I18n;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Station settings.
 * KaizPatchX behavior (user decision 2026-11-11): K {@code GuiStation}: name plus width / height / depth fields (the
 * station frame), sent with {@link PacketStationData}.
 */
@Environment(EnvType.CLIENT)
public class GuiStation extends GuiScreenCustom {
    private final TileEntityStation tileEntity;
    private GuiTextField stationName;
    private GuiTextField[] stationSize;

    public GuiStation(TileEntityStation par1) {
        this.tileEntity = par1;
    }

    @Override
    public void initGui() {
        super.initGui();

        int hw = this.width / 2;

        this.buttonList.clear();
        this.buttonList.add(new GuiButton(0, hw - 155, this.height - 28, 150, 20, I18n.get("gui.done")));
        this.buttonList.add(new GuiButton(1, hw + 5, this.height - 28, 150, 20, I18n.get("gui.cancel")));

        this.stationName = this.setTextField(hw - 40, 60, 80, 20, this.tileEntity.getName());
        this.stationSize = new GuiTextField[3];
        this.stationSize[0] = this.setTextField(hw - 40, 84, 60, 20, String.valueOf(this.tileEntity.width));
        this.stationSize[1] = this.setTextField(hw - 40, 108, 60, 20, String.valueOf(this.tileEntity.height));
        this.stationSize[2] = this.setTextField(hw - 40, 132, 60, 20, String.valueOf(this.tileEntity.depth));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.setScreen(null);
            this.sendPacket();
        } else if (button.id == 1) {
            this.mc.setScreen(null);
        }

        super.actionPerformed(button);
    }

    private void sendPacket() {
        this.tileEntity.setName(this.stationName.getText());
        try {
            this.tileEntity.width = Integer.parseInt(this.stationSize[0].getText());
            this.tileEntity.height = Integer.parseInt(this.stationSize[1].getText());
            this.tileEntity.depth = Integer.parseInt(this.stationSize[2].getText());
        } catch (NumberFormatException ignored) {
        }
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketStationData(this.tileEntity));
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        this.drawDefaultBackground();
        super.drawScreen(par1, par2, par3);

        int w2 = (this.width / 2) - 80;
        this.drawString(this.fontRenderer, "Name", w2, 66, 0xFFFFFF);
        this.drawString(this.fontRenderer, "Width", w2, 90, 0xFFFFFF);
        this.drawString(this.fontRenderer, "Height", w2, 114, 0xFFFFFF);
        this.drawString(this.fontRenderer, "Depth", w2, 138, 0xFFFFFF);
    }
}
