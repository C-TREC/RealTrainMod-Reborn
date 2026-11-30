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

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.*;
import tw.com.c_trec.rtmr.entity.train.*;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import jp.ngt.rtm.entity.train.util.FormationEntry;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12 ItemTrain (item damage = train type, NBT "State" = the selected model, "formations" = a picked formation).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class ItemTrain extends ItemWithModel {
    private static final int SPLIT = 128;

    public ItemTrain() {
        super(new Item.Properties());
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        if (holder.getWorld().isClientSide) {
            List<TrainSet> trainSets = getFormationFromItem(holder.getItemStack());
            if (!trainSets.isEmpty()) {
                return holder.success();
            }
            return super.onItemRightClick(holder);
        }
        return holder.success();
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemstack = holder.getItemStack();
        Level world = holder.getWorld();
        BlockPos blockpos = holder.getBlockPos();
        Player entityplayer = holder.getPlayer();

        if (world.isClientSide || !PermissionManager.INSTANCE.hasPermission(entityplayer, RTMCore.EDIT_VEHICLE)) {
            return holder.success();
        }

        // port addition: add-on placement handlers (TrainEvents#onPlace; none registered: unchanged)
        net.minecraft.world.InteractionResult hooked = tw.com.c_trec.rtmr.api.train.TrainEvents.firePlace(entityplayer, itemstack, world, blockpos);
        if (hooked != net.minecraft.world.InteractionResult.PASS) {
            return hooked.consumesAction() ? holder.success() : holder.fail();
        }

        int i = blockpos.getX();
        int j = blockpos.getY();
        int k = blockpos.getZ();
        ResourceState resourcestate = this.getModelState(itemstack);

        RailMap railmap = TileEntityLargeRailBase.getRailMapFromCoordinates(world, entityplayer, i, j, k);
        if (railmap == null) {
            return holder.success();
        } else if (!checkObstacle((TrainConfig) resourcestate.getResourceSet().getConfig(), entityplayer, world, i, j, k, railmap)) {
            return holder.success();
        } else {
            PosRotation pr = computePosRotation(railmap, i, k, -entityplayer.getYRot());
            this.doSpawn(pr, world, itemstack, resourcestate);

            itemstack.shrink(1);
            return holder.success();
        }
    }

    public static class PosRotation {
        public final float yaw, pitch;
        public final double posX, posY, posZ;

        public PosRotation(float yaw, float pitch, double posX, double posY, double posZ) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.posX = posX;
            this.posY = posY;
            this.posZ = posZ;
        }
    }

    public static PosRotation computePosRotation(RailMap railmap, int i, int k, float yaw) {
        int l = railmap.getNearlestPoint(128, (double) i + 0.5D, (double) k + 0.5D);
        float f = NGTMath.wrapAngle(railmap.getRailYaw(128, l));
        float f1 = EntityBogie.fixBogieYaw(yaw, f);
        float f2 = EntityBogie.fixBogiePitch(railmap.getRailPitch(128, l), f, f1);
        double d0 = railmap.getRailPos(128, l)[1];
        double d1 = railmap.getRailHeight(128, l);
        double d2 = railmap.getRailPos(128, l)[0];
        return new PosRotation(f1, f2, d0, d1, d2);
    }

    private void doSpawn(PosRotation pr, Level world, ItemStack itemstack, ResourceState resourcestate) {
        float f1 = pr.yaw, f2 = pr.pitch;
        double d0 = pr.posX, d1 = pr.posY, d2 = pr.posZ;
        List<TrainSet> list = getFormationFromItem(itemstack);
        if (list.isEmpty()) {
            EntityTrainBase entitytrainbase = this.getTrain(itemstack, world);
            // 1.12 Entity#setPositionAndRotation (trains override it: position and rotation only)
            entitytrainbase.setPositionAndRotation(d0, d1, d2, f1, f2);
            entitytrainbase.getResourceState().readFromNBT(resourcestate.writeToNBT());
            entitytrainbase.spawnTrain(world);
            entitytrainbase.updateResourceState();
        } else {
            for (TrainSet trainset : list) {
                Vec3 vec3 = PooledVec3.create((double) trainset.posX, (double) trainset.posY, (double) trainset.posZ);
                vec3 = vec3.rotateAroundY(f1);
                EntityTrainBase entitytrainbase1 = this.getTrain(itemstack, world);
                entitytrainbase1.setPositionAndRotation(d0 + vec3.getX(), d1 + vec3.getY(), d2 + vec3.getZ(), f1 + trainset.yaw, f2 + trainset.pitch);
                entitytrainbase1.getResourceState().setResourceName(trainset.modelName);
                entitytrainbase1.spawnTrain(world);
                entitytrainbase1.updateResourceState();
                entitytrainbase1.getBogie(0).isActivated = true;
                entitytrainbase1.getBogie(1).isActivated = true;
                entitytrainbase1.setNotch(1);
            }
        }
    }

    public static boolean checkObstacle(TrainConfig cfg, Player player, Level world, int x, int y, int z, RailMap rm0) {
        float f = cfg.trainDistance + 4.0F;

        for (Entity entity : world.getEntities(player, new AABB((double) ((float) x - f), (double) (y - 4), (double) ((float) z - f), (double) ((float) x + f + 1.0F), (double) (y + 8), (double) ((float) z + f + 1.0F)))) {
            if (entity instanceof EntityTrainBase || entity instanceof EntityBogie || entity instanceof EntityVehiclePart) {
                double d0 = entity.distanceToSqr((double) x, (double) y, (double) z);
                RailMap railmap = TileEntityLargeRailBase.getRailMapFromCoordinates(world, player, entity.getX(), entity.getY(), entity.getZ());
                if (d0 < (double) (f * f) && rm0.equals(railmap)) {
                    NGTLog.sendChatMessage(player, "message.train.obstacle", new Object[]{entity.toString()});
                    return false;
                }
            }
        }

        return true;
    }

    private EntityTrainBase getTrain(ItemStack itemStack, Level world) {
        switch (ItemUtil.getMetadata(itemStack)) {
            case 1:
                return new EntityTrainElectricCar(world, "");
            case 2:
                return new EntityFreightCar(world, "");
            case 3:
                return new EntityTanker(world, "");
            case 127:
                return new EntityTrainTest(world, "");
            default:
                return new EntityTrainDieselCar(world, "");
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

        list.add(ItemUtil.create(this, 1, 0));
        list.add(ItemUtil.create(this, 1, 1));
        list.add(ItemUtil.create(this, 1, 2));
        list.add(ItemUtil.create(this, 1, 3));
        list.add(ItemUtil.create(this, 1, 127));
    }

    @Override
    protected ResourceType getModelType(ItemStack itemStack) {
        switch (ItemUtil.getMetadata(itemStack)) {
            case 0:
                return RTMResource.TRAIN_DC;
            case 1:
                return RTMResource.TRAIN_EC;
            case 2:
                return RTMResource.TRAIN_CC;
            case 3:
                return RTMResource.TRAIN_TC;
            case 127:
                return RTMResource.TRAIN_TEST;
            default:
                return RTMResource.TRAIN_DC;
        }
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

    @Override
    protected void addInformation(ItemArgHolder holder, List list, TooltipFlag flag) {
        List<TrainSet> list1 = getFormationFromItem(holder.getItemStack());
        if (list1.isEmpty()) {
            super.addInformation(holder, list, flag);
        } else {
            StringBuilder stringbuilder = new StringBuilder("{");

            for (TrainSet itemtrain$trainset : list1) {
                stringbuilder.append(itemtrain$trainset.modelName);
                stringbuilder.append(",");
            }

            stringbuilder.append("}");
            list.add(ChatFormatting.GRAY + stringbuilder.toString());
        }
    }

    private static ItemStack getItem(ResourceType type) {
        if (type == RTMResource.TRAIN_DC) {
            return ItemUtil.create(RTMItem.itemtrain, 1, 0);
        } else if (type == RTMResource.TRAIN_EC) {
            return ItemUtil.create(RTMItem.itemtrain, 1, 1);
        } else if (type == RTMResource.TRAIN_CC) {
            return ItemUtil.create(RTMItem.itemtrain, 1, 2);
        } else if (type == RTMResource.TRAIN_TC) {
            return ItemUtil.create(RTMItem.itemtrain, 1, 3);
        } else if (type == RTMResource.TRAIN_TEST) {
            return ItemUtil.create(RTMItem.itemtrain, 1, 127);
        }
        return ItemUtil.create(RTMItem.itemtrain, 1, 0);
    }

    public static ItemStack convertFormationAsItem(EntityTrainBase train) {
        ItemStack stack = getItem(train.getResourceState().type);
        ListTag tagList = new ListTag();
        for (FormationEntry entry : train.getFormation().entries) {
            if (entry != null) {
                EntityTrainBase train2 = entry.train;
                Vec3 vec = PooledVec3.create(train2.getX() - train.getX(), train2.getY() - train.getY(), train2.getZ() - train.getZ());
                vec = vec.rotateAroundY(NGTMath.wrapAngle(-train.getYRot()));
                TrainSet set = new TrainSet(train2.getResourceState().getResourceName(), entry.entryId,
                        (float) vec.getX(), (float) vec.getY(), (float) vec.getZ(), (float) (train2.getYRot() - train.getYRot()), (float) (train2.getXRot() - train.getXRot()));
                tagList.add(set.writeToNBT());
            }
        }
        // 1.12 stack.setTagCompound(nbt): replaces the whole tag (the 1.12 damage lives in the tag, see ItemUtil)
        CompoundTag nbt = new CompoundTag();
        nbt.put("formations", tagList);
        int meta = ItemUtil.getMetadata(stack);
        stack.setTag(nbt);
        ItemUtil.setMetadata(stack, meta);
        return stack;
    }

    public static List<TrainSet> getFormationFromItem(ItemStack stack) {
        List<TrainSet> list = new ArrayList<>();
        if (stack.hasTag()) {
            ListTag tagList = stack.getTag().getList("formations", 10);
            for (int i = 0; i < tagList.size(); ++i) {
                list.add(TrainSet.readFromNBT(tagList.getCompound(i)));
            }
        }
        return list;
    }

    public static class TrainSet {
        public final String modelName;
        public final int index;
        public final float posX, posY, posZ;
        public final float yaw, pitch;

        public TrainSet(String p1, int p2, float p3, float p4, float p5, float p6, float p7) {
            this.modelName = p1;
            this.index = p2;
            this.posX = p3;
            this.posY = p4;
            this.posZ = p5;
            this.yaw = p6;
            this.pitch = p7;
        }

        public CompoundTag writeToNBT() {
            CompoundTag nbt = new CompoundTag();
            nbt.putString("model", this.modelName);
            nbt.putInt("index", this.index);
            nbt.putFloat("pos_x", this.posX);
            nbt.putFloat("pos_y", this.posY);
            nbt.putFloat("pos_z", this.posZ);
            nbt.putFloat("yaw", this.yaw);
            nbt.putFloat("pitch", this.pitch);
            return nbt;
        }

        public static TrainSet readFromNBT(CompoundTag nbt) {
            String s = nbt.getString("model");
            int i = nbt.getInt("index");
            float f0 = nbt.getFloat("pos_x");
            float f1 = nbt.getFloat("pos_y");
            float f2 = nbt.getFloat("pos_z");
            float f3 = nbt.getFloat("yaw");
            float f4 = nbt.getFloat("pitch");
            return new TrainSet(s, i, f0, f1, f2, f3, f4);
        }
    }
}
