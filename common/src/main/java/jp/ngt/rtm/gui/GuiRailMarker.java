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
import jp.ngt.ngtlib.gui.GuiTextFieldCustom;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.network.PacketMarkerRPClient;
import jp.ngt.rtm.rail.TileEntityMarker;
import jp.ngt.rtm.rail.util.RailPosition;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import net.minecraft.client.resources.language.I18n;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Rail marker settings.
 * KaizPatchX behavior (user decision 2026-11-11): K {@code jp.ngt.rtm.gui.rail.GuiRailMarker}: the seven anchor / cant
 * fields in one column at width - 70, no "Line Script" button and no script args field (the marker's existing
 * scriptName / scriptArgs are left as they are), and cant center / random stay editable on non-core markers.
 */
@Environment(EnvType.CLIENT)
public class GuiRailMarker extends GuiScreenCustom {
    public final TileEntityMarker marker;
    private RailPosition currentRP;

    private GuiButton buttonViewMode;
    private GuiTextFieldCustom fieldAncYaw;
    private GuiTextFieldCustom fieldAncPitch;
    private GuiTextFieldCustom fieldAncH;
    private GuiTextFieldCustom fieldAncV;
    private GuiTextFieldCustom fieldCantCenter;
    private GuiTextFieldCustom fieldCantEdge;
    private GuiTextFieldCustom fieldCantRandom;

    public GuiRailMarker(TileEntityMarker par1) {
        this.marker = par1;
    }

    @Override
    public void initGui() {
        super.initGui();

        this.currentRP = this.marker.getMarkerRP();

        this.buttonList.clear();
        this.buttonList.add(new GuiButton(0, this.width / 2 - 105, this.height - 28, 100, 20, I18n.get("gui.done")));
        this.buttonList.add(new GuiButton(1, this.width / 2 + 5, this.height - 28, 100, 20, I18n.get("gui.cancel")));

        //this.buttonViewMode = new GuiButton(100, 30, 20, 40, 20, "Horizontal");
        //this.buttonList.add(this.buttonViewMode);

        this.fieldAncYaw = this.setFloatField(this.width - 70, 20, 60, 20, String.valueOf(this.currentRP.anchorYaw));
        this.fieldAncPitch = this.setFloatField(this.width - 70, 50, 60, 20, String.valueOf(this.currentRP.anchorPitch));
        this.fieldAncH = this.setFloatField(this.width - 70, 80, 60, 20, String.valueOf(this.currentRP.anchorLengthHorizontal));
        this.fieldAncV = this.setFloatField(this.width - 70, 110, 60, 20, String.valueOf(this.currentRP.anchorLengthVertical));
        this.fieldCantCenter = this.setFloatField(this.width - 70, 140, 60, 20, String.valueOf(this.currentRP.cantCenter));
        this.fieldCantEdge = this.setFloatField(this.width - 70, 170, 60, 20, String.valueOf(this.currentRP.cantEdge));
        this.fieldCantRandom = this.setFloatField(this.width - 70, 200, 60, 20, String.valueOf(this.currentRP.cantRandom));

        if (this.marker.getBlockType() == RTMBlock.markerSwitch) {
            this.fieldAncPitch.setEnabled(false);
            this.fieldAncV.setEnabled(false);
            this.fieldCantCenter.setEnabled(false);
            this.fieldCantEdge.setEnabled(false);
        }
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        this.drawDefaultBackground();
        super.drawScreen(par1, par2, par3);

        this.renderLineAndAnchor();
        this.drawCenteredString(this.fontRenderer, "Anchor Yaw", this.width - 70, 10, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, "Anchor Pitch", this.width - 70, 40, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, "Anchor Length H", this.width - 70, 70, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, "Anchor Length V", this.width - 70, 100, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, "Cant Center", this.width - 70, 130, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, "Cant Edge", this.width - 70, 160, 0xFFFFFF);
        this.drawCenteredString(this.fontRenderer, "Cant Random", this.width - 70, 190, 0xFFFFFF);
    }

    private void renderLineAndAnchor() {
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

    private void updateValues() {
        this.currentRP.anchorYaw = this.getFieldValue(this.fieldAncYaw, this.currentRP.anchorYaw);
        this.currentRP.anchorPitch = this.getFieldValue(this.fieldAncPitch, this.currentRP.anchorPitch);
        this.currentRP.anchorLengthHorizontal = this.getFieldValue(this.fieldAncH, this.currentRP.anchorLengthHorizontal);
        this.currentRP.anchorLengthVertical = this.getFieldValue(this.fieldAncV, this.currentRP.anchorLengthVertical);
        this.currentRP.cantCenter = this.getFieldValue(this.fieldCantCenter, this.currentRP.cantCenter);
        this.currentRP.cantEdge = this.getFieldValue(this.fieldCantEdge, this.currentRP.cantEdge);
        this.currentRP.cantRandom = this.getFieldValue(this.fieldCantRandom, this.currentRP.cantRandom);
    }

    private float getFieldValue(GuiTextFieldCustom field, float defaultVal) {
        try {
            return Float.valueOf(field.getText());
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }

    private void sendPacket() {
        this.updateValues();
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketMarkerRPClient(this.marker));
    }
}
