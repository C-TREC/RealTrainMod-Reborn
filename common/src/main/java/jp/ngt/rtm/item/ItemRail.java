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
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.RailConfig;
import jp.ngt.rtm.modelpack.cfg.RailConfig.BallastSet;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import jp.ngt.rtm.rail.BlockMarker;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailPosition;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@SuppressWarnings({"rawtypes", "unchecked"})
public class ItemRail extends ItemWithModel {
    public ItemRail() {
        super(new Item.Properties().stacksTo(1));
        // AppleExtended ClientIconSetup.apply(this): done for every registered ItemWithModel at client init (ClientIconSetup.applyAll)
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K ItemRail#onItemRightClick: sneak + right click in creative opens
     * the rail item settings screen (server container, ballast / height); otherwise the model selection.
     */
    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        Player player = holder.getPlayer();
        if (player.isShiftKeyDown() && player.getAbilities().instabuild) {
            if (!holder.getWorld().isClientSide) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, tw.com.c_trec.rtmr.KaizGuiIds.guiIdRailItemSettings, holder.getWorld(), 0, 0, 0);
            }
            return holder.success();
        }
        return super.onItemRightClick(holder);
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        BlockState blockState = world.getBlockState(holder.getBlockPos());
        if (blockState.getBlock() instanceof BlockMarker) {
            return holder.pass();
        }

        if (world.isClientSide) {
        } else {
            TileEntityLargeRailCore core = BlockLargeRailBase.getCore(world, holder.getBlockPos());
            if (core != null) {
                ResourceStateRail state = this.getModelState(holder.getItemStack());
                if (holder.getPlayer().isShiftKeyDown()) {
                    core.replaceRail(state);
                } else {
                    core.addSubRail(state);
                }
            } else {
                BlockPos newPos = holder.getBlockPos().above();
                this.placeRail(world, newPos, holder.getItemStack(), holder.getPlayer());
            }
        }
        return holder.success();
    }

    @Override
    public ResourceStateRail getModelState(ItemStack itemStack) {
        ResourceType type = this.getModelType(itemStack);
        if (type != null) {
            ResourceStateRail state = new ResourceStateRail(type, null);
            if (itemStack.hasTag()) {
                state.readFromNBT(itemStack.getTag().getCompound("State"));
            } else {
                state.setResourceName(type.defaultName);
                CompoundTag nbt = new CompoundTag();
                nbt.put("State", state.writeToNBT());
                itemStack.setTag(nbt);
            }
            return state;
        }
        return null;
    }

    @Override
    public void getSubItems(CreativeModeTab tab, NonNullList<ItemStack> list) {
        if (!this.isInCreativeTab(tab)) {
            return;
        }

        List<ResourceSet> rails = ModelPackManager.INSTANCE.getModelListUnconstructed(RTMResource.RAIL); // port (memory): configs only
        for (ResourceSet modelSet : rails) {
            RailConfig cfg = (RailConfig) modelSet.getConfig();
            if (cfg.defaultBallast == null) {
                continue;
            }

            for (BallastSet set : cfg.defaultBallast) {
                int meta = set.blockMetadata;
                float h = set.height <= 0.0F ? 0.0625F : set.height;

                ItemStack itemStack = ItemUtil.create(RTMItem.itemLargeRail, 1, 0);
                ResourceStateRail state = this.getModelState(itemStack);
                state.setResourceName(cfg.getName());
                // 1.12: Block.getBlockFromName(set.blockName) (null -> air) + setBlock(block, meta)
                state.setLegacyBlock(set.blockName, meta);
                state.setHeight(h);
                this.setModelState(itemStack, state);
                list.add(itemStack);
            }
        }
    }

    /** 1.12 getItemStackDisplayName */
    @Override
    public Component getName(ItemStack itemStack) {
        Component s = super.getName(itemStack);
        ResourceStateRail state = this.getModelState(itemStack);
        if (state == null) {
            return s;
        }

        String localizedName = "";
        // 1.12 I18n.canTranslate. port: unlocalizedName keeps the 1.12 ".name" suffix (scripts read it), but 1.20 lang
        // keys have none ("block.minecraft.gravel"), so the ballast name was never shown; try both forms
        String key = state.unlocalizedName;
        // a rail item without a ballast name (fresh item) has key null: 1.12 I18n.canTranslate(null) was false
        if (key != null && !Language.getInstance().has(key) && key.endsWith(".name")) {
            key = key.substring(0, key.length() - 5);
        }
        if (key != null && Language.getInstance().has(key)) {
            localizedName = ", " + NGTUtil.translate(key);
        }
        return s.copy().append("(" + state.getResourceSet().getConfig().getName() + localizedName + ")");
    }

    @Override
    protected void addInformation(ItemArgHolder holder, List list, TooltipFlag flag) {
        super.addInformation(holder, list, flag);
        ResourceStateRail state = this.getModelState(holder.getItemStack());
        if (state == null) {
            return;
        }
        list.add(ChatFormatting.GRAY + "Height:" + state.blockHeight);

        if (holder.getItemStack().hasTag() && holder.getItemStack().getTag().contains("ShapeName")) {
            String shape = holder.getItemStack().getTag().getString("ShapeName");
            list.add(ChatFormatting.GRAY + shape);
        }
    }

    public static ItemStack getRailItem(ResourceStateRail prop) {
        ItemStack itemStack = ItemUtil.create(RTMItem.itemLargeRail, 1, 0);
        ((ItemRail) RTMItem.itemLargeRail).setModelState(itemStack, prop);
        return itemStack;
    }

    public static ResourceStateRail getDefaultProperty() {
        ResourceStateRail state = new ResourceStateRail(RTMResource.RAIL, null);
        state.setResourceToDefault();
        return state;
    }

    @Override
    protected ResourceType getModelType(ItemStack itemStack) {
        return RTMResource.RAIL;
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    @Override
    public tw.com.c_trec.rtmr.compat.gui.GuiScreen newGuiScreen(ItemArgHolder holder) {
        // KaizPatchX behavior (user decision 2026-11-11): K GuiSelectRailModel (model selection + "Disable Auto Split")
        return new jp.ngt.rtm.gui.GuiSelectRailModel(holder.getWorld(), new ResourceSelector(holder));
    }

    public int getGuiId(ItemStack stack) {
        return 0;
    }

    @Override
    protected ResourceState getNewState(ItemStack itemStack, ResourceType type) {
        return new ResourceStateRail(type, (Object) null);
    }

    private static List<RailPosition> getRPFromItem(ItemStack stack) {
        List<RailPosition> list = new ArrayList<>();
        CompoundTag nbt = stack.getTag();
        if (nbt != null) {
            byte size = nbt.getByte("Size");
            for (int i = 0; i < size; ++i) {
                list.add(RailPosition.readFromNBT(nbt.getCompound("RP" + i)));
            }
        }
        return list;
    }

    private static void setRPToItem(ItemStack stack, RailPosition[] rps) {
        CompoundTag nbt = stack.getOrCreateTag();

        nbt.putByte("Size", (byte) rps.length);
        for (int i = 0; i < rps.length; ++i) {
            nbt.put("RP" + i, rps[i].writeToNBT());
        }
    }

    public static ItemStack copyItemFromRail(TileEntityLargeRailCore core) {
        ItemStack itemstack = getRailItem(core.getResourceState());
        RailPosition[] arailposition = core.getLogicalRailPositions();
        if (arailposition == null) return ItemStack.EMPTY;
        setRPToItem(itemstack, arailposition);
        String s = core.getRailShapeName();
        itemstack.getTag().putString("ShapeName", s);
        return itemstack;
    }

    private boolean placeRail(Level world, BlockPos pos, ItemStack stack, Player player) {
        List<RailPosition> list = getRPFromItem(stack);
        if (list.isEmpty()) {
            return false;
        } else {
            int i = BlockMarker.getMarkerDir(RTMBlock.marker, com.anatawa12.fixRtm.rtm.rail.BlockMarker.getFaceMeta(player));
            RailPosition railposition = list.get(0);
            int j = i - railposition.direction;
            int k = railposition.blockX;
            int l = railposition.blockY;
            int i1 = railposition.blockZ;
            for (RailPosition rp : list) {
                double dif2X = (rp.blockX + 0.5D) - (k + 0.5D);
                double dif2Y = (rp.blockY + 0.5D) - (l + 0.5D);
                double dif2Z = (rp.blockZ + 0.5D) - (i1 + 0.5D);
                Vec3 vec = PooledVec3.create(dif2X, dif2Y, dif2Z);
                vec = vec.rotateAroundY(j * 45.0F);
                rp.blockX = NGTMath.floor(pos.getX() + 0.5D + vec.getX());
                rp.blockY = NGTMath.floor(pos.getY() + 0.5D + vec.getY());
                rp.blockZ = NGTMath.floor(pos.getZ() + 0.5D + vec.getZ());
                rp.direction = (byte) ((rp.direction + j + 8) & 7);
                rp.anchorYaw = NGTMath.wrapAngle(rp.anchorYaw + j * 45.0F);
                rp.init();
            }
            ResourceStateRail state = this.getModelState(stack);
            boolean isCreative = player.getAbilities().instabuild;
            if (list.size() == 2 && list.get(0).blockY == list.get(1).blockY) {
                Collections.reverse(list);
            }
            return BlockMarker.createRail(world, pos.getX(), pos.getY(), pos.getZ(), list, state, true, isCreative);
        }
    }
}
