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
package jp.ngt.rtm.item;

import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.rtm.RTMCore;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Screenshot camera: held in the main hand = view mode 4 (jp.ngt.rtm.gui.camera.Camera); right click = GuiCamera */
public class ItemCamera extends ItemCustom {
    public ItemCamera() {
        super(new Item.Properties());
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        Level world = holder.getWorld();
        Player player = holder.getPlayer();

        if (world.isClientSide) {
            tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdCamera, world, player.getId(), 0, 0);
        }

        return holder.success();
    }
}
