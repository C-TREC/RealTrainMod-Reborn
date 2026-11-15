/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.item;

import com.anatawa12.fixRtm.rtm.item.ItemWithModelEx;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.item.SerializableItemType;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.block.tileentity.*;
import jp.ngt.rtm.electric.Connection.ConnectionType;
import jp.ngt.rtm.electric.IBlockConnective;
import jp.ngt.rtm.entity.EntityATC;
import jp.ngt.rtm.entity.EntityBumpingPost;
import jp.ngt.rtm.entity.EntityInstalledObject;
import jp.ngt.rtm.entity.EntityTrainDetector;
import jp.ngt.rtm.modelpack.modelset.ModelSetMachine;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.world.level.block.Blocks;
import jp.ngt.rtm.electric.TileEntityConnector;
import jp.ngt.rtm.electric.TileEntityInsulator;
import jp.ngt.rtm.electric.TileEntitySignal;
import jp.ngt.rtm.electric.TileEntitySpeaker;
import jp.ngt.rtm.electric.TileEntityTicketVendor;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.state.ResourceStateSignboard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Places the model-pack installed objects (damage = IstlObjType id). Model selection NBT: see ItemWithModel.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class ItemInstalledObject extends ItemWithModel {
    public ItemInstalledObject() {
        super();
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemstack = holder.getItemStack();
        Level world = holder.getWorld();
        Player entityplayer = holder.getPlayer();
        BlockPos blockpos = holder.getBlockPos();
        Direction enumfacing = holder.getFacing();

        if (!world.isClientSide) {
            BlockPos blockpos1 = blockpos;
            if (!world.getBlockState(blockpos).canBeReplaced()) {
                blockpos1 = blockpos.relative(enumfacing);
                if (!world.isEmptyBlock(blockpos1)) {
                    return holder.success();
                }
            }

            int i = blockpos1.getX();
            int j = blockpos1.getY();
            int k = blockpos1.getZ();
            int i1 = ItemUtil.getMetadata(itemstack);
            int sideIndex = enumfacing.get3DDataValue();
            Block block = null;

            IstlObjType type = IstlObjType.getType(i1);

            if (type == IstlObjType.FLUORESCENT) {
                int l = NGTMath.floor((double) (entityplayer.getYRot() * 4.0F / 360.0F) + 0.5D) & 3;
                if (entityplayer.mayUseItemAt(blockpos1, enumfacing, itemstack)) {
                    block = RTMBlock.fluorescent;
                    BlockUtil.setBlock(world, i, j, k, block, i1, 3);
                    byte b0 = 0;
                    switch (sideIndex) {
                        case 0:
                            if (l == 0 || l == 2) {
                                b0 = 0;
                            } else if (l == 1 || l == 3) {
                                b0 = 4;
                            }
                            break;
                        case 1:
                            if (l == 0 || l == 2) {
                                b0 = 2;
                            } else if (l == 1 || l == 3) {
                                b0 = 6;
                            }
                            break;
                        case 2:
                            b0 = 1;
                            break;
                        case 3:
                            b0 = 3;
                            break;
                        case 4:
                            b0 = 5;
                            break;
                        case 5:
                            b0 = 7;
                            break;
                    }
                    TileEntityFluorescent tile = (TileEntityFluorescent) BlockUtil.getTileEntity(world, i, j, k);
                    tile.setDir(b0);
                    tile.setRotation(entityplayer, entityplayer.isShiftKeyDown() ? 1.0F : 15.0F, true);
                    ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                    this.updateResource(tile, itemstack);
                }
            } else if (type == IstlObjType.CROSSING) {
                if (enumfacing == Direction.UP) {
                    block = RTMBlock.crossingGate;
                    BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                    TileEntityCrossingGate tile = (TileEntityCrossingGate) BlockUtil.getTileEntity(world, i, j, k);
                    tile.setRotation(entityplayer, 15.0F, true);
                    ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                    this.updateResource(tile, itemstack);
                }
            } else if (type == IstlObjType.RAILLOAD_SIGN) {
                if (enumfacing == Direction.UP || enumfacing == Direction.DOWN) {
                    block = RTMBlock.railroadSign;
                    BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                    TileEntityRailroadSign tile = (TileEntityRailroadSign) BlockUtil.getTileEntity(world, i, j, k);
                    tile.setRotation(entityplayer, 15.0F, true);
                    ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                    this.updateResource(tile, itemstack);
                }
            } else if (type == IstlObjType.SIGNAL) {
                if (enumfacing != Direction.UP && enumfacing != Direction.DOWN) {
                    i = blockpos.getX();
                    j = blockpos.getY();
                    k = blockpos.getZ();
                    BlockState state = world.getBlockState(blockpos);
                    Block target = state.getBlock();
                    if (target != RTMBlock.signal) {
                        BlockEntity origTile = null;
                        if (state.hasBlockEntity()) {
                            origTile = world.getBlockEntity(blockpos);
                        }
                        int meta2 = BlockUtil.getMetadata(world, blockpos);
                        BlockUtil.setBlock(world, i, j, k, RTMBlock.signal, meta2, 3);
                        BlockEntity tile = BlockUtil.getTileEntity(world, i, j, k);
                        if (tile instanceof TileEntitySignal) {
                            TileEntitySignal teSignal = ((TileEntitySignal) tile);
                            int dir = sideIndex == 2 ? 2 : (sideIndex == 4 ? 3 : (sideIndex == 3 ? 0 : 1));
                            teSignal.setOrigBlockState(state); // port: exact state (skull rotation, banner colour)
                            teSignal.setSignalProperty(this.getModelState(itemstack).getResourceName(), target, dir, entityplayer, origTile);
                            block = RTMBlock.signal;
                        }
                    }
                }
            } else if (type == IstlObjType.TURNSTILE) {
                block = RTMBlock.turnstile;
                int l1 = (NGTMath.floor((NGTMath.normalizeAngle(entityplayer.getYRot() + 180.0D) / 90.0D) + 0.5D) & 3);
                BlockUtil.setBlock(world, i, j, k, block, l1, 3);
                TileEntityTurnstile tile = (TileEntityTurnstile) BlockUtil.getTileEntity(world, i, j, k);
                tile.setRotation(entityplayer, 90.0F, true);
                ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.BUMPING_POST) {
                if (enumfacing == Direction.UP && this.setEntityOnRail(world, new EntityBumpingPost(world), i, j - 1, k, entityplayer, itemstack)) {
                    block = Blocks.STONE;
                }
            } else if (type == IstlObjType.ATC) {
                if (enumfacing == Direction.UP && this.setEntityOnRail(world, new EntityATC(world), i, j - 1, k, entityplayer, itemstack)) {
                    block = Blocks.STONE;
                }
            } else if (type == IstlObjType.TRAIN_DETECTOR) {
                if (enumfacing == Direction.UP && this.setEntityOnRail(world, new EntityTrainDetector(world), i, j - 1, k, entityplayer, itemstack)) {
                    block = Blocks.STONE;
                }
            } else if (type == IstlObjType.LINEPOLE) {
                block = RTMBlock.linePole;
                BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                TileEntityPole tile = (TileEntityPole) BlockUtil.getTileEntity(world, i, j, k);
                ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.STAIR) {
                block = RTMBlock.scaffoldStairs;
                BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                block.setPlacedBy(world, blockpos1, null, entityplayer, null);
                TileEntityScaffoldStairs tile = (TileEntityScaffoldStairs) BlockUtil.getTileEntity(world, i, j, k);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.SCAFFOLD) {
                block = RTMBlock.scaffold;
                BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                block.setPlacedBy(world, blockpos1, null, entityplayer, null);
                TileEntityScaffold tile = (TileEntityScaffold) BlockUtil.getTileEntity(world, i, j, k);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.POINT) {
                if (enumfacing == Direction.UP) {
                    block = RTMBlock.point;
                    BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                    TileEntityPoint tile = (TileEntityPoint) BlockUtil.getTileEntity(world, i, j, k);
                    tile.setRotation(entityplayer, 15.0F, false);
                    ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                    this.updateResource(tile, itemstack);
                }
            } else if (type == IstlObjType.SIGNBOARD) {
                block = RTMBlock.signboard;
                BlockUtil.setBlock(world, i, j, k, block, sideIndex, 3);
                TileEntitySignBoard tile = (TileEntitySignBoard) BlockUtil.getTileEntity(world, i, j, k);
                int j2 = NGTMath.floor(NGTMath.normalizeAngle((double) entityplayer.getYRot() + 180.0D) / 90.0D + 0.5D) & 3;
                tile.setDirection((byte) j2);
                ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.TICKET_VENDOR) {
                block = RTMBlock.ticketVendor;
                BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                TileEntityTicketVendor tile = (TileEntityTicketVendor) BlockUtil.getTileEntity(world, i, j, k);
                tile.setRotation(entityplayer, 15.0F, true);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.LIGHT) {
                block = RTMBlock.light;
                BlockUtil.setBlock(world, i, j, k, block, sideIndex, 3);
                TileEntityLight tile = (TileEntityLight) BlockUtil.getTileEntity(world, i, j, k);
                tile.setRotation(entityplayer, 15.0F, true);
                ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.FLAG) {
                block = RTMBlock.flag;
                BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                TileEntityFlag tile = (TileEntityFlag) BlockUtil.getTileEntity(world, i, j, k);
                tile.setRotation(entityplayer, 15.0F, true);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.INSULATOR) {
                block = RTMBlock.insulator;
                BlockUtil.setBlock(world, i, j, k, block, sideIndex, 3);
                TileEntityInsulator tile = (TileEntityInsulator) BlockUtil.getTileEntity(world, i, j, k);
                ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.CONNECTOR_IN || type == IstlObjType.CONNECTOR_OUT) {
                Block target = BlockUtil.getBlock(world, blockpos);
                if (target instanceof IBlockConnective && ((IBlockConnective) target).canConnect(world, i, j, k)) {
                    if (type == IstlObjType.CONNECTOR_OUT) {
                        sideIndex += 6;
                    }
                    block = RTMBlock.connector;
                    BlockUtil.setBlock(world, i, j, k, block, sideIndex, 3);
                    TileEntityConnector tile = (TileEntityConnector) BlockUtil.getTileEntity(world, i, j, k);
                    ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                    this.updateResource(tile, itemstack);
                    tile.setConnectionTo(blockpos.getX(), blockpos.getY(), blockpos.getZ(), ConnectionType.DIRECT, null);
                }
            } else if (type == IstlObjType.PIPE) {
                block = RTMBlock.pipe;
                BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                TileEntityPipe tile = (TileEntityPipe) BlockUtil.getTileEntity(world, i, j, k);
                tile.setAttachedSide((byte) enumfacing.get3DDataValue());
                tile.refresh();
                world.updateNeighborsAt(new BlockPos(i, j, k), block);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.PLANT) {
                block = RTMBlock.plant_ornament;
                BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                TileEntityPlantOrnament tile = (TileEntityPlantOrnament) BlockUtil.getTileEntity(world, i, j, k);
                tile.setRotation(entityplayer, entityplayer.isShiftKeyDown() ? 1.0F : 15.0F, true);
                ItemWithModelEx.applyOffsetToTileEntity(itemstack, tile);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.SPEAKER) {
                block = RTMBlock.speaker;
                BlockUtil.setBlock(world, i, j, k, block, sideIndex, 3);
                TileEntitySpeaker tile = (TileEntitySpeaker) BlockUtil.getTileEntity(world, i, j, k);
                tile.setRotation(entityplayer, 15.0F, true);
                this.updateResource(tile, itemstack);
            } else if (type == IstlObjType.MECHANISM) {
                block = RTMBlock.mechanism;
                BlockUtil.setBlock(world, i, j, k, block, 0, 3);
                TileEntityMechanism tile = (TileEntityMechanism) BlockUtil.getTileEntity(world, i, j, k);
                tile.setSide(sideIndex);
                this.updateResource(tile, itemstack);
            }

            if (block != null) {
                net.minecraft.world.level.block.SoundType soundtype = block.getSoundType(world.getBlockState(blockpos));
                RTMCore.proxy.playSound(entityplayer, "block.stone.place", (soundtype.getVolume() + 1.0F) / 2.0F, soundtype.getPitch() * 0.8F);
                itemstack.shrink(1);
            }
        }

        return holder.success();
    }

    private boolean setEntityOnRail(Level world, EntityInstalledObject entity, int x, int y, int z, Player player, ItemStack stack) {
        RailMap rm0 = TileEntityLargeRailBase.getRailMapFromCoordinates(world, null, x, y, z);
        if (rm0 == null) {
            // port addition (external rails, jp.ngt.rtm.rail.ext): an external rail at the clicked block (null without a provider)
            jp.ngt.rtm.rail.ext.ExternalRailProvider ext = jp.ngt.rtm.rail.ext.ExternalRails.provider();
            if (ext != null) {
                rm0 = ext.getRailMapForPlacement(world, player, x, y, z);
            }
        }
        if (rm0 == null) {
            return false;
        }

        int split = 128;
        int i0 = rm0.getNearlestPoint(split, (double) x + 0.5D, (double) z + 0.5D);
        double posX = rm0.getRailPos(split, i0)[1];
        double posY = rm0.getRailHeight(split, i0) + 0.0625D;
        double posZ = rm0.getRailPos(split, i0)[0];
        float yaw = rm0.getRailRotation(split, i0);
        float yaw2 = -player.getYRot() + 180.0F;
        float dif = NGTMath.wrapAngle(yaw - yaw2);
        boolean invert = false;
        if (Math.abs(dif) > 90.0F) {
            yaw += 180.0F;
            invert = true;
        }

        ResourceState<ModelSetMachine> itemState = this.getModelState(stack);
        entity.setPos(posX, posY, posZ);
        entity.setYRot(yaw);
        entity.setXRot(-rm0.getRailPitch(split, i0) * (invert ? -1.0F : 1.0F));
        entity.rotationRoll = rm0.getCant(split, i0) * (invert ? -1.0F : 1.0F);
        world.addFreshEntity(entity);
        entity.getResourceState().readFromNBT(itemState.writeToNBT());
        entity.updateResourceState();
        return true;
    }

    private void updateResource(final IResourceSelector selector, ItemStack stack) {
        selector.getResourceState().readFromNBT(this.getModelState(stack).writeToNBT());
        selector.updateResourceState();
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

        for (IstlObjType type : IstlObjType.values()) {
            if (type == IstlObjType.NONE) {
                continue;
            }
            list.add(ItemUtil.create(this, 1, type.id));
        }
    }

    @Override
    protected ResourceType getModelType(ItemStack itemStack) {
        return IstlObjType.getType(ItemUtil.getMetadata(itemStack)).type;
    }

    public enum IstlObjType implements SerializableItemType {
        FLUORESCENT(0, RTMResource.ORNAMENT_LAMP),
        PLANT(1, RTMResource.ORNAMENT_PLANT),
        INSULATOR(3, RTMResource.CONNECTOR_RELAY),
        PIPE(4, RTMResource.ORNAMENT_PIPE),
        CROSSING(5, RTMResource.MACHINE_GATE),
        RAILLOAD_SIGN(6, RTMResource.RRS),
        SIGNAL(7, RTMResource.SIGNAL),
        CONNECTOR_IN(8, RTMResource.CONNECTOR_INPUT),
        CONNECTOR_OUT(9, RTMResource.CONNECTOR_OUTPUT),
        ATC(10, RTMResource.MACHINE_ANTENNA_SEND),
        TRAIN_DETECTOR(11, RTMResource.MACHINE_ANTENNA_RECEIVE),
        TURNSTILE(12, RTMResource.MACHINE_TURNSTILE),
        BUMPING_POST(13, RTMResource.MACHINE_BUMPINGPOST),
        LINEPOLE(14, RTMResource.ORNAMENT_POLE),
        POINT(16, RTMResource.MACHINE_POINT),
        SIGNBOARD(17, RTMResource.SIGNBOARD),
        TICKET_VENDOR(18, RTMResource.MACHINE_VENDOR),
        LIGHT(19, RTMResource.MACHINE_LIGHT),
        FLAG(20, RTMResource.FLAG),
        STAIR(21, RTMResource.ORNAMENT_STAIR),
        SCAFFOLD(22, RTMResource.ORNAMENT_SCAFFOLD),
        SPEAKER(23, RTMResource.MACHINE_SPEAKER),
        MECHANISM(24, RTMResource.MECHANISM),
        NONE(-1, null);

        public final byte id;
        public final ResourceType type;

        private IstlObjType(int par1, ResourceType par2) {
            this.id = (byte) par1;
            this.type = par2;
        }

        public static IstlObjType getType(int id) {
            for (IstlObjType type : IstlObjType.values()) {
                if (type.id == id) {
                    return type;
                }
            }
            return NONE;
        }

        @Override
        public int getId() {
            return this.id;
        }
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    @Override
    public jp.ngt.rtm.compat.gui.GuiScreen newGuiScreen(ItemArgHolder holder) {
        int i = ItemUtil.getMetadata(holder.getItemStack());
        IstlObjType iteminstalledobject$istlobjtype = IstlObjType.getType(i);
        if (iteminstalledobject$istlobjtype != IstlObjType.RAILLOAD_SIGN && iteminstalledobject$istlobjtype != IstlObjType.FLAG) {
            return iteminstalledobject$istlobjtype == IstlObjType.SIGNBOARD ? newGuiSignboard(holder) : newGuiSelectModel(holder);
        } else {
            return new jp.ngt.rtm.gui.GuiSelectTexture(new ResourceSelector(holder), null);
        }
    }

    @net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)
    private jp.ngt.rtm.compat.gui.GuiScreen newGuiSignboard(ItemArgHolder holder) {
        return new jp.ngt.rtm.gui.GuiSignboard(new ResourceSelector(holder));
    }

    public int getGuiId(ItemStack stack) {
        int meta = ItemUtil.getMetadata(stack);
        IstlObjType type = IstlObjType.getType(meta);
        if (type == IstlObjType.RAILLOAD_SIGN || type == IstlObjType.FLAG) {
            return RTMCore.guiIdSelectItemTexture;
        } else if (type == IstlObjType.SIGNBOARD) {
            return RTMCore.guiIdSignboard;
        }
        return RTMCore.guiIdSelectItemModel;
    }

    @Override
    protected ResourceState getNewState(ItemStack itemStack, ResourceType type) {
        IstlObjType t = IstlObjType.getType(ItemUtil.getMetadata(itemStack));
        return (ResourceState) (t == IstlObjType.SIGNBOARD ? new ResourceStateSignboard(type, (Object) null) : new ResourceState(type, (Object) null));
    }
}
