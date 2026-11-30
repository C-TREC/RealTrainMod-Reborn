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

package jp.ngt.rtm.rail;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.gui.InternalButton;
import jp.ngt.rtm.gui.InternalGUI;
import jp.ngt.rtm.item.ItemRail;
import jp.ngt.rtm.rail.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.ArrayList;
import java.util.List;

public class TileEntityMarker extends TileEntityCustom implements ITickableTileEntity {
    private static final int SEARCH_COUNT = 40;

    private RailPosition rp;
    private BlockPos startPos;
    private RailMap[] railMaps;
    /**
     * start point only
     */
    private List<BlockPos> markerPosList = new ArrayList<>();
    /**
     * start point only, {{x,y,z}}
     */
    private List<int[]> grid;

    public float startPlayerPitch;
    public float startPlayerYaw;
    public byte startMarkerHeight;

    public int editMode;
    private int markerState;
    @Environment(EnvType.CLIENT)
    public InternalGUI gui;
    @Environment(EnvType.CLIENT)
    public InternalButton[] buttons;
    /**
     * [map][vtx][xyz]
     */
    @Environment(EnvType.CLIENT)
    public float[][][] linePos;

    public TileEntityMarker(BlockPos pos, BlockState state) {
        this(NGTRegHandler.getTileEntityType(TileEntityMarker.class), pos, state);
    }

    protected TileEntityMarker(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.markerState = MarkerState.DISTANCE.set(this.markerState, true);
        this.markerState = MarkerState.GRID.set(this.markerState, false);
        this.markerState = MarkerState.LINE1.set(this.markerState, false);
        this.markerState = MarkerState.LINE2.set(this.markerState, false);
        this.markerState = MarkerState.ANCHOR21.set(this.markerState, false);
        this.markerState = MarkerState.FIT_NEIGHBOR.set(this.markerState, true);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);

        if (nbt.contains("RP")) {
            this.rp = RailPosition.readFromNBT(nbt.getCompound("RP"), this.rp);
        }
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        if (this.rp != null) {
            nbt.put("RP", this.rp.writeToNBT());
        }
        return nbt;
    }

    // port: 1.12 searched World#loadedTileEntityList for markers; 1.20 has no global block entity list, so the
    // markers of a level are tracked here (added when the block entity joins a loaded chunk, removed when it is
    // removed or its chunk unloads), which is the same set.
    private static final java.util.Map<Level, java.util.Set<TileEntityMarker>> LOADED = new java.util.WeakHashMap<>();

    public static synchronized List<TileEntityMarker> loadedMarkers(Level world) {
        java.util.Set<TileEntityMarker> set = LOADED.get(world);
        return set == null ? new ArrayList<>() : new ArrayList<>(set);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (this.level != null) {
            synchronized (TileEntityMarker.class) {
                LOADED.computeIfAbsent(this.level, k -> new java.util.LinkedHashSet<>()).add(this);
            }
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (this.level != null) {
            synchronized (TileEntityMarker.class) {
                java.util.Set<TileEntityMarker> set = LOADED.get(this.level);
                if (set != null) set.remove(this);
            }
        }
    }

    private int count;

    @Override
    public void update() {
        if (this.rp == null) {
            byte dir = BlockMarker.getMarkerDir(this.getBlockType(), this.getBlockMetadata());
            byte type = (byte) (this.getBlockType() == RTMBlock.markerSwitch ? 1 : 0);
            this.rp = new RailPosition(this.getBlockPos().getX(), this.getBlockPos().getY(), this.getBlockPos().getZ(), dir, type);

            if (this.getWorld().isClientSide) {
                for (BlockEntity tileEntity : loadedMarkers(this.getWorld())) {
                    if (tileEntity instanceof TileEntityMarker) {
                        ((TileEntityMarker) tileEntity).searchOtherMarkers();
                    }
                }
            }
        }

        if (this.getWorld().isClientSide) {
            if (this.count >= SEARCH_COUNT) {
                this.updateStartPos();
                this.count = 0;
            }
            ++this.count;
        }
    }

    private void searchOtherMarkers() {
        ((BlockMarker) this.getBlockType()).makeRailMap(this, this.getX(), this.getY(), this.getZ());
    }

    private void updateStartPos() {
        if (this.startPos != null) {
            BlockEntity tileEntity = this.getWorld().getBlockEntity(this.startPos);
            if (!(tileEntity instanceof TileEntityMarker)) {
                this.startPos = null;
            }
        }
    }

    public RailPosition getMarkerRP() {
        return this.rp;
    }

    public void setMarkerRP(RailPosition par1) {
        this.rp = par1;
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K TileEntityMarker#setMarkerHeight (the height of a marker placed
     * from an ItemBlockMarker, 0..15). Creates the RailPosition as {@link #update} would when it does not exist yet.
     */
    public void setMarkerHeight(int height) {
        if (this.rp == null) {
            byte dir = BlockMarker.getMarkerDir(this.getBlockType(), this.getBlockMetadata());
            byte type = (byte) (this.getBlockType() == RTMBlock.markerSwitch ? 1 : 0);
            this.rp = new RailPosition(this.getBlockPos().getX(), this.getBlockPos().getY(), this.getBlockPos().getZ(), dir, type);
        }
        int clampedHeight = Math.max(0, Math.min(15, height));
        this.rp.setHeight((byte) clampedHeight);
    }

    private RailPosition getMarkerRP(BlockPos pos) {
        BlockEntity tile = BlockUtil.getTileEntity(this.getWorld(), pos);
        if (tile instanceof TileEntityMarker) {
            return ((TileEntityMarker) tile).rp;
        }
        return null;
    }

    public List<int[]> getGrid() {
        return this.grid;
    }

    public RailMap[] getRailMaps() {
        return this.railMaps;
    }

    public void onChangeRailShape() {
        if (!this.isCoreMarker()) {
            TileEntityMarker marker = this.getCoreMarker();
            if (marker != null) {
                marker.onChangeRailShape();
            }
        } else {
            RailMap[] maps = new RailMap[this.railMaps.length];
            for (int i = 0; i < maps.length; ++i) {
                RailPosition rp0 = this.railMaps[i].getStartRP();
                RailPosition rp1 = this.railMaps[i].getEndRP();
                rp1.cantCenter = -rp0.cantCenter;
                maps[i] = new RailMapBasic(rp0, rp1, RailMapBasic.fixRTMRailMapVersionCurrent);
            }
            this.railMaps = maps;
            this.linePos = null;
            this.createGrids();

            for (BlockPos pos : this.markerPosList) {
                BlockEntity tile = BlockUtil.getTileEntity(this.getWorld(), pos);
                if (tile instanceof TileEntityMarker) {
                    TileEntityMarker marker = (TileEntityMarker) tile;
                    marker.railMaps = maps;
                }
            }
        }
    }

    public void setMarkersPos(List<BlockPos> list) {
        BlockPos newStartPos = null;

        if (list.size() == 1) {
            RailPosition rp = this.getMarkerRP(list.get(0));
            if (rp != null && rp.hasScript()) {
                RailMap rm = new RailMapCustom(rp, rp.scriptName, rp.scriptArgs);
                this.railMaps = new RailMap[]{rm};
                newStartPos = new BlockPos(rp.blockX, rp.blockY, rp.blockZ);
            }
        } else if (list.size() == 2) {
            if (list.get(0) != null && list.get(1) != null) {
                RailPosition rp0 = this.getMarkerRP(list.get(0));
                RailPosition rp1 = this.getMarkerRP(list.get(1));
                if (rp0 != null && rp1 != null) {
                    RailMap rm = new RailMapBasic(rp0, rp1, RailMapBasic.fixRTMRailMapVersionCurrent);
                    this.railMaps = new RailMap[]{rm};
                    newStartPos = new BlockPos(rp0.blockX, rp0.blockY, rp0.blockZ);
                }
            }
        } else {
            List<RailPosition> list3 = new ArrayList<>();
            for (BlockPos pos : list) {
                RailPosition rp0 = this.getMarkerRP(pos);
                if (rp0 != null) {
                    list3.add(rp0);
                }
            }

            SwitchType type = (new RailMaker(this.getWorld(), list3, RailMapBasic.fixRTMRailMapVersionCurrent)).getSwitch();
            if (type != null) {
                this.railMaps = type.getAllRailMap();
                if (this.railMaps != null) {
                    RailPosition rp0 = this.railMaps[0].getStartRP();
                    newStartPos = new BlockPos(rp0.blockX, rp0.blockY, rp0.blockZ);
                }
            }
        }

        if (this.railMaps == null) {
            return;
        }

        this.markerPosList = list;

        this.createGrids();

        if (newStartPos != null) {
            for (int i = 0; i < list.size(); ++i) {
                BlockPos pos = list.get(i);
                BlockEntity tile = BlockUtil.getTileEntity(this.getWorld(), pos);
                if (tile instanceof TileEntityMarker) {
                    TileEntityMarker marker = (TileEntityMarker) tile;
                    marker.setStartPos(newStartPos, this.railMaps);
                }
            }
        }
    }

    private void createGrids() {
        this.grid = new ArrayList<>();
        for (RailMap rm : this.railMaps) {
            this.grid.addAll(rm.getRailBlockList(ItemRail.getDefaultProperty(), true));
        }
    }

    private void setStartPos(BlockPos pos, RailMap[] maps) {
        NGTLog.debug("[Marker] Start pos %s for %s", pos.toString(), this.getBlockPos());
        this.startPos = pos;
        this.railMaps = maps;

        if (!this.isCoreMarker()) {
            this.markerPosList.clear();
            this.grid = null;
        }
    }

    public boolean isCoreMarker() {
        if (this.startPos == null) {
            return false;
        }
        return this.startPos.getX() == this.getX() && this.startPos.getY() == this.getY() && this.startPos.getZ() == this.getZ();
    }

    public TileEntityMarker getCoreMarker() {
        if (this.startPos == null) {
            return null;
        }

        BlockEntity tile = BlockUtil.getTileEntity(this.getWorld(), this.startPos);
        if (tile instanceof TileEntityMarker) {
            return (TileEntityMarker) tile;
        }
        return null;
    }

    public RailPosition[] getAllRP() {
        if (this.markerPosList.isEmpty()) {
            return new RailPosition[]{this.rp};
        }

        List<RailPosition> list2 = new ArrayList<RailPosition>();
        for (BlockPos pos : this.markerPosList) {
            RailPosition rp0 = this.getMarkerRP(pos);
            if (rp0 != null) {
                list2.add(rp0);
            }
        }
        return list2.toArray(new RailPosition[list2.size()]);
    }

    public boolean getState(MarkerState state) {
        return state.get(this.markerState);
    }

    public void flipState(MarkerState state) {
        boolean data = state.get(this.markerState);
        this.setState(state, (data ^ true));
    }

    public void setState(MarkerState state, boolean data) {
        if (!this.isCoreMarker()) {
            TileEntityMarker marker = this.getCoreMarker();
            if (marker != null) {
                marker.setState(state, data);
            } else if (state == MarkerState.DISTANCE) {
                this.markerState = state.set(this.markerState, data);
            }
        } else {
            this.markerState = state.set(this.markerState, data);

            for (BlockPos pos : this.markerPosList) {
                BlockEntity tile = BlockUtil.getTileEntity(this.getWorld(), pos);
                if (tile instanceof TileEntityMarker) {
                    TileEntityMarker marker = (TileEntityMarker) tile;
                    marker.markerState = this.markerState;
                }
            }
        }
    }

    public String getStateString(MarkerState state) {
        boolean data = state.get(this.markerState);
        return String.format("%s : %s", state.toString(), (data ? "ON" : "OFF"));
    }
}