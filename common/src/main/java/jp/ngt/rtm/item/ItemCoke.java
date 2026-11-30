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
import jp.ngt.rtm.entity.fluid.FluidType;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Coke: used on a block, places a coke EntityFluid.
 * Furnace fuel: user decision 2026-11-14 (neither AppleExtended 1.12 nor KaizPatchX 1.7.10 registered a burn time, only
 * the ore names fuel_coke / fuelCoke): coal + 75 % = {@link #BURN_TIME} ticks, registered in {@link jp.ngt.rtm.RTMItem#init}.
 */
public class ItemCoke extends ItemCustom {
    /** coal (1600 ticks) + 75 % */
    public static final int BURN_TIME = 2800;

    public ItemCoke() {
        super(new Item.Properties());
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        if (!holder.getWorld().isClientSide) {
            ItemBucketLiquid.setFluid(holder.getWorld(),
                    holder.getBlockPos().getX() + hitX, holder.getBlockPos().getY() + hitY, holder.getBlockPos().getZ() + hitZ,
                    FluidType.COKE, 1, 0.0F);
            holder.getItemStack().shrink(1);
        }
        return holder.success();
    }
}
