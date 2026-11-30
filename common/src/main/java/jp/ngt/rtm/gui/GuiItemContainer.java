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

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.compat.gui.GuiContainer;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;

@Environment(EnvType.CLIENT)
public class GuiItemContainer extends GuiContainer {
    private static final ResourceLocation texture = new ResourceLocation("textures/gui/container/generic_54.png");
    private Container inventoryPlayer;
    private Container inventory;
    private int inventoryRows;
    private float currentScroll;

    public GuiItemContainer(Player player, Container par2Inv) {
        super(new ContainerItemContainer(player, par2Inv));
        this.inventoryPlayer = player.getInventory();
        this.inventory = par2Inv;
        this.allowUserInput = false;
        short short1 = 222;
        int i = short1 - 108;
        this.inventoryRows = par2Inv.getContainerSize() / 9;
        this.ySize = i + this.inventoryRows * 18;
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int p_146979_1_, int p_146979_2_) {
        // 1.12 IWorldNameable names: EntityContainer "Inventory_Container", InventoryPlayer "container.inventory"; no custom names
        this.fontRenderer.drawString(I18n.get(legacyName(this.inventory), new Object[0]), 8, 6, 4210752);
        this.fontRenderer.drawString(I18n.get(legacyName(this.inventoryPlayer), new Object[0]), 8, this.ySize - 96 + 2, 4210752);
    }

    private static String legacyName(Container inv) {
        if (inv instanceof net.minecraft.world.entity.player.Inventory) {
            return "container.inventory";
        }
        return "Inventory_Container";
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float p_146976_1_, int p_146976_2_, int p_146976_3_) {
        this.drawDefaultBackground();

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        LegacyGui.bindTexture(texture);
        int k = (this.width - this.xSize) / 2;
        int l = (this.height - this.ySize) / 2;
        this.drawTexturedModalRect(k, l, 0, 0, this.xSize, this.inventoryRows * 18 + 17);
        this.drawTexturedModalRect(k, l + this.inventoryRows * 18 + 17, 0, 126, this.xSize, 96);
    }
}
