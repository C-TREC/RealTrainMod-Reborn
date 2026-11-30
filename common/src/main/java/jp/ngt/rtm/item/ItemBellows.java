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

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.entity.fluid.EntityFluid;
import jp.ngt.rtm.entity.fluid.FluidType;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Bellows: used on a slot block, heats the coke behind it (also right click on a fluid: EntityFluid).
 * 1.12 bug kept: the y and z of the blown area are computed from x ({@code x - ia[1]}, {@code x - ia[2]}).
 */
public class ItemBellows extends ItemCustom {
    public ItemBellows() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        if (!holder.getWorld().isClientSide) {
            if (BlockUtil.getBlock(holder.getWorld(), holder.getBlockPos()) == RTMBlock.slot) {
                int[] ia = BlockUtil.facing[holder.getFacing().get3DDataValue()]; // 1.12 EnumFacing#getIndex
                int x = holder.getBlockPos().getX();
                int y = holder.getBlockPos().getY();
                int z = holder.getBlockPos().getZ();
                int sx = x - ia[0];
                // port (user decision 2026-11-14: fix): 1.12 used x for all three (sy = x - ia[1], sz = x - ia[2]), so the bellows
                // only heated anything for a slot at x = y = z; now the block behind the clicked face (+2 above), as intended
                int sy = y - ia[1];
                int sz = z - ia[2];
                this.blow(holder.getWorld(), sx, sy, sz, sx, sy, sz);
            }
        }
        return holder.success();
    }

    private void blow(Level world, int startX, int startY, int startZ, int endX, int endY, int endZ) {
        List<EntityFluid> list = world.getEntitiesOfClass(EntityFluid.class,
                new AABB(startX, startY, startZ, endX + 1, endY + 3, endZ + 1));
        for (EntityFluid fluid : list) {
            if (fluid.getFluidType() == FluidType.COKE && fluid.countAir() <= 2) {
                float temp = fluid.getTemperature();
                if (temp > 300.0F && temp < 2000.0F) {
                    fluid.setTemperture(temp + 50.0F);
                }
            }
        }
    }
}
