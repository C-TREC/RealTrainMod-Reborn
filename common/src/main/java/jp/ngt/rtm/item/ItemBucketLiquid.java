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
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.entity.fluid.EntityFluid;
import jp.ngt.rtm.entity.fluid.FluidType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 1.12: max stack 1, max damage MAX_COUNT - 1 (damage = MAX_COUNT - 1 - amount), fluid type / temperature in the stack
 * tag ("type", "temperture").
 */
public class ItemBucketLiquid extends ItemCustom {
    private static final FluidType[] FLUID_LIST = {FluidType.PIG_IRON, FluidType.STEEL};
    public static final int MAX_COUNT = 16;

    public ItemBucketLiquid() {
        super(new Item.Properties().durability(MAX_COUNT - 1));
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        Player player = holder.getPlayer();

        BlockHitResult mop = getPlayerPOVHitResult(world, player, ClipContext.Fluid.NONE); // 1.12 rayTrace(world, player, false)
        if (mop.getType() == HitResult.Type.MISS) {
            return holder.success();
        } else {
            FluidType type = getFluidType(holder.getItemStack());
            if (type != null) {
                int amount = (MAX_COUNT - ItemUtil.getMetadata(itemStack));
                holder.setItemStack(useBucket(world, player, mop, type, amount,
                        holder.getItemStack(), player.getAbilities().instabuild));
            }
            return holder.success();
        }
    }

    /**
     * FillBucketEvent, もしくは右クリックしたとき呼ばれる
     *
     * @param world
     * @param type   液体タイプ, nullならBlockAir
     * @param amount 液量, 空なら0
     * @param item   液体入りバケツ or null
     */
    public static ItemStack useBucket(Level world, Player player, HitResult target, FluidType type, int amount, ItemStack item, boolean isCreative) {
        if (target.getType() == HitResult.Type.BLOCK) {
            BlockHitResult hit = (BlockHitResult) target;
            int x = hit.getBlockPos().getX();
            int y = hit.getBlockPos().getY();
            int z = hit.getBlockPos().getZ();

            if (type != null) {
                x += hit.getDirection().getNormal().getX();
                y += hit.getDirection().getNormal().getY();
                z += hit.getDirection().getNormal().getZ();
            }

            if (type != null) {
                if (player.mayUseItemAt(new BlockPos(x, y, z), hit.getDirection(), item)) { // 1.12 canPlayerEdit
                    float temp = getTemperture(item);
                    if (setFluid(world, x, y, z, type, amount, temp)) {
                        return isCreative ? item : new ItemStack(Items.BUCKET);
                    }
                }
            }
        }
        return item;
    }

    public static boolean setFluid(Level world, int x, int y, int z, FluidType type, int amount, float tempreture) {
        return setFluid(world, x + 0.5D, y + 0.5D, z + 0.5D, type, amount, tempreture);
    }

    public static boolean setFluid(Level world, double x, double y, double z, FluidType type, int amount, float temperture) {
        if (!world.isClientSide) {
            double fluc = 2.0F * (0.5D - EntityFluid.R);//ブロックにめり込まない範囲で
            for (int i = 0; i < amount; ++i) {
                double d0 = (double) (i + 1) / (double) amount;
                EntityFluid fluid = new EntityFluid(world);
                fluid.setPos(
                        x + (world.random.nextDouble() - 0.5D) * fluc * d0,
                        y,
                        z + (world.random.nextDouble() - 0.5D) * fluc * d0);
                fluid.setTemperture(temperture);
                fluid.setFluidType(type);
                world.addFreshEntity(fluid);
            }
        }
        return true;
    }

    public static boolean pickupFluid(Player player, EntityFluid fluid) {
        int count = 0;
        if (NGTUtil.isEquippedItem(player, RTMItem.bucketLiquid)) {
            count = (MAX_COUNT - ItemUtil.getMetadata(player.getMainHandItem()));
            if (count >= MAX_COUNT) {
                return false;//バケツが満杯
            }

            if (getFluidType(player.getMainHandItem()) != fluid.getFluidType()) {
                return false;//バケツと液体タイプが異なる
            }
        }
        int oldCount = count;

        if (!player.level().isClientSide) {
            List<EntityFluid> list = player.level().getEntitiesOfClass(EntityFluid.class,
                    fluid.getBoundingBox().inflate(EntityFluid.METABALL_RANGE, EntityFluid.METABALL_RANGE, EntityFluid.METABALL_RANGE));
            for (EntityFluid fluid2 : list) {
                if ((fluid2.getFluidType() == fluid.getFluidType()) && (count < MAX_COUNT)) {
                    fluid2.setDead();
                    ++count;
                }
            }

            if (!player.isCreative() && count > oldCount) {
                ItemStack itemstack = getItem(fluid.getFluidType(), count - 1, fluid.getTemperature());
                player.setItemInHand(InteractionHand.MAIN_HAND, itemstack);
            }
        }

        return true;
    }

    @Override
    public void getSubItems(CreativeModeTab tab, NonNullList<ItemStack> list) {
        if (!this.isInCreativeTab(tab)) {
            return;
        }

        for (FluidType type : FLUID_LIST) {
            list.add(getItem(type, MAX_COUNT - 1, type.meltingPoint));
        }
    }

    @Override
    protected void addInformation(ItemArgHolder holder, List<String> list, TooltipFlag flag) {
        FluidType type = getFluidType(holder.getItemStack());
        if (type != null) {
            list.add(ChatFormatting.GRAY + type.toString());
            int amount = MAX_COUNT - ItemUtil.getMetadata(holder.getItemStack());
            list.add(ChatFormatting.GRAY + String.format("%d/16", amount));
        }
    }

    /** 1.12 new ItemStack(bucketLiquid, 1, damage) + setTagCompound (port: the damage stays in the 1.20 tag) */
    private static ItemStack getItem(FluidType type, int amount, float temperture) {
        ItemStack itemstack = new ItemStack(RTMItem.bucketLiquid, 1);
        CompoundTag nbt = new CompoundTag();
        nbt.putString("type", type.toString());
        nbt.putFloat("temperture", temperture);
        itemstack.setTag(nbt);
        ItemUtil.setMetadata(itemstack, MAX_COUNT - amount - 1);
        return itemstack;
    }

    @Nullable
    public static FluidType getFluidType(ItemStack stack) {
        if (stack.hasTag()) {
            String type = stack.getTag().getString("type");
            if (type != null && !type.isEmpty()) {
                return FluidType.valueOf(type);
            }
        }
        return null;
    }

    public static float getTemperture(ItemStack stack) {
        if (stack.hasTag()) {
            return stack.getTag().getFloat("temperture");
        }
        return 0.0F;
    }
}
