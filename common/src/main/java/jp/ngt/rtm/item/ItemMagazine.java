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

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.item.ItemGun.GunType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 1.12: max stack 1, max damage = magazine size (damage = used rounds). */
public class ItemMagazine extends Item {
    public final GunType magazineType;

    public ItemMagazine(GunType par1) {
        super(new Item.Properties().durability(par1.maxSize));
        this.magazineType = par1;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag flag) {
        int max = stack.getMaxDamage();
        tooltip.add(Component.literal(ChatFormatting.GRAY + "Bullet:" + (max - ItemUtil.getMetadata(stack)) + "/" + max));
    }
}
