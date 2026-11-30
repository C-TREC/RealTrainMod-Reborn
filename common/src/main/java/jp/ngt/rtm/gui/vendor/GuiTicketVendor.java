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
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;

import jp.ngt.rtm.electric.TileEntityTicketVendor;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

@Environment(EnvType.CLIENT)
public class GuiTicketVendor extends GuiContainer {
    private static final ResourceLocation TEX_MAIN = new ResourceLocation("rtm", "textures/gui/ticket_vendor.png");

    private final TileEntityTicketVendor vendor;
    private VendorScreen vendorScreen;

    public GuiTicketVendor(Inventory inventory, TileEntityTicketVendor par2) {
        super(new ContainerTicketVendor(inventory, par2));
        this.vendor = par2;
        this.vendorScreen = new VendorScreenSelectTicket(this);

        this.xSize = 256;
        this.ySize = 228;
    }

    @Override
    public void initGui() {
        super.initGui();

        this.buttonList.clear();
        this.vendorScreen.init(this.guiLeft, this.guiTop);
    }

    public void addButtonToGUI(GuiButton button) {
        this.buttonList.add(button);
    }

    public void setVendorScreen(VendorScreen par1) {
        this.vendorScreen = par1;
        this.buttonList.clear();
        this.vendorScreen.init(this.guiLeft, this.guiTop);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        this.vendorScreen.onClickButton(button);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float par1, int par2, int par3) {
        this.drawDefaultBackground();

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        LegacyGui.bindTexture(TEX_MAIN);
        int x = (this.width - this.xSize) / 2;
        int y = (this.height - this.ySize) / 2;
        this.drawTexturedModalRect(x, y, 0, 0, this.xSize, this.ySize);
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        super.drawScreen(par1, par2, par3);
    }
}