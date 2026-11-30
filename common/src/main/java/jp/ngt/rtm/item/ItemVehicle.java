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
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.block.tileentity.MechanismType;
import jp.ngt.rtm.block.tileentity.TileEntityMechanism;
import jp.ngt.rtm.entity.vehicle.EntityCar;
import jp.ngt.rtm.entity.vehicle.EntityLift;
import jp.ngt.rtm.entity.vehicle.EntityPlane;
import jp.ngt.rtm.entity.vehicle.EntityShip;
import jp.ngt.rtm.entity.vehicle.EntityTrolley;
import jp.ngt.rtm.entity.vehicle.EntityVehicle;
import jp.ngt.rtm.entity.vehicle.LiftMotion;
import jp.ngt.rtm.entity.vehicle.VehicleType;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Metas (VehicleType): 0 car, 1 ship, 2 plane, 3 trolley, 4 lift.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class ItemVehicle extends ItemWithModel {
    public ItemVehicle() {
        super(new Item.Properties());
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        Player player = holder.getPlayer();

        if (ItemUtil.getMetadata(itemStack) == VehicleType.SHIP.id) {
            BlockHitResult mop = BlockUtil.getMOPFromPlayer(player, 5.0D, true);
            if (mop != null && mop.getType() == HitResult.Type.BLOCK) {
                BlockPos pos = mop.getBlockPos();
                // 1.12 Material#isLiquid (water / lava)
                if (world.getBlockState(pos).liquid()) {
                    if (!world.isClientSide) {
                        int x = pos.getX();
                        int y = pos.getY();
                        int z = pos.getZ();
                        this.setVehicle(itemStack, world, player, new EntityShip(world), x, y, z);
                    }
                    return holder.success();
                }
            }
        }

        return super.onItemRightClick(holder);
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        Player player = holder.getPlayer();

        if (!world.isClientSide) {
            int damage = ItemUtil.getMetadata(itemStack);
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();

            if (damage == VehicleType.CAR.id) {
                if (holder.getFacing() == Direction.UP) {
                    this.setVehicle(itemStack, world, player, new EntityCar(world), x, y, z);
                }
            } else if (damage == VehicleType.PLANE.id) {
                if (holder.getFacing() == Direction.UP) {
                    this.setVehicle(itemStack, world, player, new EntityPlane(world), x, y, z);
                }
            } else if (damage == VehicleType.TROLLEY.id) {
                if (holder.getFacing() == Direction.UP) {
                    // 1.12 BlockRailBase: the vanilla rails
                    if (world.getBlockState(pos).getBlock() instanceof BaseRailBlock) {
                        EntityTrolley entity = new EntityTrolley(world);
                        this.setTrolley(itemStack, world, player, entity, x, y, z);
                    }
                }
            } else if (damage == VehicleType.LIFT.id) {
                if (world.getBlockState(pos).getBlock() == RTMBlock.mechanism) {
                    BlockEntity tileEntity = world.getBlockEntity(pos);
                    if (tileEntity instanceof TileEntityMechanism) {
                        TileEntityMechanism mecha = (TileEntityMechanism) tileEntity;
                        if (mecha.getMechanismType() == MechanismType.PULLEY) {
                            this.setLift(itemStack, world, player, new EntityLift(world), mecha);
                        }
                    }
                }
            }
        }

        return holder.success();
    }


    protected void setVehicle(ItemStack itemStack, Level world, Player player, EntityVehicle vehicle, int x, int y, int z) {
        if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.EDIT_VEHICLE)) {
            vehicle.setPos((double) x + 0.5D, (double) y + 1.0D, (double) z + 0.5D);
            vehicle.setYRot(NGTMath.wrapAngle(-player.getYRot()));
            world.addFreshEntity(vehicle);
            vehicle.getResourceState().readFromNBT(this.getModelState(itemStack).writeToNBT());
            vehicle.updateResourceState();
        }

        if (!player.getAbilities().instabuild) {
            itemStack.shrink(1);
        }
    }

    protected void setTrolley(ItemStack itemStack, Level world, Player player, EntityTrolley vehicle, int x, int y, int z) {
        if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.EDIT_VEHICLE)) {
            vehicle.setPos((double) x + 0.5D, (double) y + 0.0625D, (double) z + 0.5D);
            world.addFreshEntity(vehicle);
            vehicle.getResourceState().readFromNBT(this.getModelState(itemStack).writeToNBT());
            vehicle.updateResourceState();
        }

        if (!player.getAbilities().instabuild) {
            itemStack.shrink(1);
        }
    }

    protected void setLift(ItemStack itemStack, Level world, Player player, EntityLift vehicle, TileEntityMechanism mecha) {
        if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.EDIT_VEHICLE)) {
            LiftMotion motion = mecha.getMotion(vehicle, 0.0D, 0);
            vehicle.setPos((double) motion.pos.getX(), (double) motion.pos.getY(), (double) motion.pos.getZ());
            vehicle.setYRot(motion.yaw);
            vehicle.setXRot(motion.pitch);
            vehicle.setMecha(motion.mecha);
            world.addFreshEntity(vehicle);
            vehicle.getResourceState().readFromNBT(this.getModelState(itemStack).writeToNBT());
            vehicle.updateResourceState();
        }

        if (!player.getAbilities().instabuild) {
            itemStack.shrink(1);
        }
    }

    @Override
    public String getUnlocalizedName(ItemStack itemStack) {
        return super.getUnlocalizedName() + "." + ItemUtil.getMetadata(itemStack);
    }

    @Override
    public void getSubItems(CreativeModeTab tab, NonNullList<ItemStack> list) {
        if (!this.isInCreativeTab(tab)) {
            return;
        }
        for (VehicleType type : VehicleType.values()) {
            list.add(ItemUtil.create(this, 1, type.id));
        }
    }

    @Override
    protected ResourceType getModelType(ItemStack itemStack) {
        int damage = ItemUtil.getMetadata(itemStack);
        for (VehicleType type : VehicleType.values()) {
            if (type.id == damage) {
                return type.type;
            }
        }
        return RTMResource.VEHICLE_CAR;
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    @Override
    public tw.com.c_trec.rtmr.compat.gui.GuiScreen newGuiScreen(ItemArgHolder holder) {
        return newGuiSelectModel(holder);
    }

    public int getGuiId(ItemStack stack) {
        return 0;
    }

    @Override
    protected ResourceState getNewState(ItemStack itemStack, ResourceType type) {
        return new ResourceState(type, (Object) null);
    }
}
