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

import jp.ngt.mcte.editor.EntityEditor;
import jp.ngt.ngtlib.block.BlockSet;
import tw.com.c_trec.rtmr.ngtlib.block.ISubBlocks;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;
import tw.com.c_trec.rtmr.compat.gui.RenderItem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

@Environment(EnvType.CLIENT)
public class GuiButtonItem extends GuiButton {
    public ItemStack displayItem;

    public GuiButtonItem(int id, int xPos, int yPos, int width, String string, BlockSet set) {
        super(id, xPos, yPos, width, 20, string);
        // 1.12 new ItemStack(set.block, 1, set.metadata): port: the 1.20 item of the block (flattened, no metadata)
        this.displayItem = new ItemStack(set.block, 1);
        if (this.displayItem.isEmpty()) {
            // 1.12: getItem() == null for blocks without an item (air); port: the empty stack
            this.displayItem = null;
        }
    }

    @Override
    public void drawButton(Minecraft par1, int par2, int par3, float partialTicks) {
        if (this.visible) {
            FontRenderer fontrenderer = FontRenderer.get();
            LegacyGui.bindTexture(BUTTON_TEXTURES);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.hovered = par2 >= this.x && par3 >= this.y && par2 < this.x + this.width && par3 < this.y + this.height;
            int k = this.getHoverState(this.hovered);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(770, 771);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            this.drawTexturedModalRect(this.x, this.y, 0, 46 + k * 20, this.width / 2, this.height);
            this.drawTexturedModalRect(this.x + this.width / 2, this.y, 200 - this.width / 2, 46 + k * 20, this.width / 2, this.height);
            this.mouseDragged(par1, par2, par3);
            int l = 14737632;

            if (packedFGColour != 0) {
                l = packedFGColour;
            } else if (!this.enabled) {
                l = 10526880;
            } else if (this.hovered) {
                l = 16777120;
            }

            this.drawCenteredString(fontrenderer, this.displayString, this.x + this.width / 2, this.y + (this.height - 8) / 2, l);

            if (this.displayItem != null) {
                this.drawItem(par1, this.x, this.y);
            }
        }
    }

    private void drawItem(Minecraft par1, int par2, int par3) {
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.enableGUIStandardItemLighting();
        RenderItem.get().renderItemIntoGUI(this.displayItem, par2 + 2, par3 + 2);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
    }

    public void setItem(ItemStack par1) {
        this.displayItem = par1;
    }

    public BlockSet getBlockSet() {
        if (this.displayItem == null) {
            return new BlockSet(Blocks.AIR, 0);
        }

        Block block = Block.byItem(this.displayItem.getItem());
        // port: 1.12 getItemDamage() (legacy metadata of a 1.20 vanilla block item, see EntityEditor)
        int meta = EntityEditor.getLegacyItemMetadata(this.displayItem, block);
        return new BlockSet(block, meta);
    }

    /**
     * port: 1.12 GuiPainter / GuiGenerator block lists: every block of Block.REGISTRY with an item, expanded by
     * getSubBlocks(CreativeTabs.SEARCH). 1.20: registry order, NGT blocks through ISubBlocks, others one stack.
     */
    public static NonNullList<ItemStack> getBlockItems() {
        NonNullList<ItemStack> list = NonNullList.create();
        for (Block block : BuiltInRegistries.BLOCK) {
            Item item = block.asItem();
            if (item == null || item == Items.AIR) {
                continue;
            }
            if (block instanceof ISubBlocks) {
                ((ISubBlocks) block).getSubBlocks(null, list);
            } else {
                list.add(new ItemStack(block));
            }
        }
        return list;
    }
}
