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

import jp.ngt.rtm.RTMItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

public class TabTrainControlPanel {
    private static int nextIndex;
    public static TabTrainControlPanel[] tabArray = new TabTrainControlPanel[3];

    private final int tabIndex;
    private final String tabLabel;
    private final Item iconItem;
    private final ResourceLocation tabTexture;
    private ItemStack itemstack;

    public static final TabTrainControlPanel TAB_Inventory = new TabTrainControlPanel("Player_Inventory", Blocks.CHEST.asItem(), new ResourceLocation("rtm", "textures/gui/tab_inventory.png"));
    public static final TabTrainControlPanel TAB_Setting = new TabTrainControlPanel("Setting", RTMItem.crowbar, new ResourceLocation("rtm", "textures/gui/tab_setting.png"));
    public static final TabTrainControlPanel TAB_Function = new TabTrainControlPanel("Function", RTMItem.wrench, new ResourceLocation("rtm", "textures/gui/tab_setting.png"));
    public static final TabTrainControlPanel TAB_Formation = new TabTrainControlPanel("Formation", RTMItem.itemtrain, new ResourceLocation("rtm", "textures/gui/tab_formation.png"));

    public TabTrainControlPanel(String par1, Item par2, ResourceLocation par3) {
        this.tabIndex = nextIndex++;
        this.tabLabel = par1;
        this.iconItem = par2;
        this.tabTexture = par3;

        if (this.tabIndex >= tabArray.length) {
            TabTrainControlPanel[] a0 = new TabTrainControlPanel[this.tabIndex + 1];
            for (int i = 0; i < tabArray.length; ++i) {
                a0[i] = tabArray[i];
            }
            tabArray = a0;
        }

        tabArray[this.tabIndex] = this;
    }

    @Environment(EnvType.CLIENT)
    public ItemStack getIconItemStack() {
        if (this.itemstack == null) {
            this.itemstack = new ItemStack(this.getTabIconItem(), 1);
        }
        return this.itemstack;
    }

    @Environment(EnvType.CLIENT)
    public ResourceLocation getTexture() {
        return this.tabTexture;
    }

    public int getTabIndex() {
        return this.tabIndex;
    }

    public String getTabLabel() {
        return this.tabLabel;
    }

    @Environment(EnvType.CLIENT)
    public Item getTabIconItem() {
        return this.iconItem;
    }

    @Environment(EnvType.CLIENT)
    public String getTranslatedTabLabel() {
        return this.getTabLabel();
    }

    public int getTabPage() {
        if (this.tabIndex > 11) {
            return ((this.tabIndex - 12) / 10) + 1;
        }
        return 0;
    }

    @Environment(EnvType.CLIENT)
    public int getTabColumn() {
        if (this.tabIndex > 11) {
            return ((this.tabIndex - 12) % 10) % 5;
        }
        return this.tabIndex % 6;
    }

    @Environment(EnvType.CLIENT)
    public boolean isTabInFirstRow() {
        if (this.tabIndex > 11) {
            return ((this.tabIndex - 12) % 10) < 5;
        }
        return this.tabIndex < 6;
    }
}