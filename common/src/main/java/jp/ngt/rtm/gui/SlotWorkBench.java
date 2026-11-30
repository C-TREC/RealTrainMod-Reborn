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

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class SlotWorkBench extends Slot {
    private final Container craftMatrix;
    private Player thePlayer;
    private int amountCrafted;

    public SlotWorkBench(Player player, Container inventory1, Container inventory2, int p_i1823_4_, int p_i1823_5_, int p_i1823_6_) {
        super(inventory2, p_i1823_4_, p_i1823_5_, p_i1823_6_);
        this.thePlayer = player;
        this.craftMatrix = inventory1;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public ItemStack remove(int p_75209_1_) {
        if (this.hasItem()) {
            this.amountCrafted += Math.min(p_75209_1_, this.getItem().getCount());
        }

        return super.remove(p_75209_1_);
    }

    @Override
    protected void onQuickCraft(ItemStack p_75210_1_, int p_75210_2_) {
        this.amountCrafted += p_75210_2_;
        this.checkTakeAchievements(p_75210_1_);
    }

    /**
     * the itemStack passed in is the output - ie, iron ingots, and pickaxes, not ore and wood.
     * (1.12 onCrafting(ItemStack))
     */
    @Override
    protected void checkTakeAchievements(ItemStack itemStack) {
        itemStack.onCraftedBy(this.thePlayer.level(), this.thePlayer, this.amountCrafted);
        this.amountCrafted = 0;

        //本来なら実績解除処理入れる（更新面倒なので削除）
    }

    /**
     * 完成品取り出し
     */
    @Override
    public void onTake(Player player, ItemStack itemStack) {
        // 1.12 FMLCommonHandler.firePlayerCraftingEvent(player, itemStack, craftMatrix): Forge event, no Fabric counterpart
        this.checkTakeAchievements(itemStack);

        //本来はここでアイテム消費
    }
}
