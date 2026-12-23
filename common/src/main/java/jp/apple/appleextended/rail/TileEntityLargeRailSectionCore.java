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

package jp.apple.appleextended.rail;

import jp.apple.appleextended.rail.util.RailMapSection;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.network.PacketLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailNormalCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailMapBasic;
import jp.ngt.rtm.rail.util.RailPosition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;


public class TileEntityLargeRailSectionCore extends TileEntityLargeRailNormalCore {
    public static final String SECTION_TAG = "RailSection";
    private static final double RATIO_EPSILON = 1.0E-7;

    private UUID railGroupId;
    private RailPosition[] logicalRailPositions;
    private double sectionStartRatio = 0.0D;
    private double sectionEndRatio = 1.0D;
    private int[][] railGroupCorePositions = new int[0][];

    public TileEntityLargeRailSectionCore(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        this(jp.ngt.ngtlib.util.NGTRegHandler.getTileEntityType(TileEntityLargeRailSectionCore.class), pos, state);
    }

    protected TileEntityLargeRailSectionCore(net.minecraft.world.level.block.entity.BlockEntityType<?> type, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        super(type, pos, state);
    }

    private static RailPosition[] copyRailPositions(RailPosition[] positions) {
        RailPosition[] result = new RailPosition[positions.length];
        for (int i = 0; i < positions.length; ++i) {
            result[i] = RailPosition.readFromNBT(positions[i].writeToNBT());
        }
        return result;
    }

    private static int[][] copyPositions(List<int[]> positions) {
        int[][] result = new int[positions.size()][];
        for (int i = 0; i < positions.size(); ++i) {
            result[i] = positions.get(i).clone();
        }
        return result;
    }

    public void configureRailSection(UUID groupId, RailPosition[] logicalPositions, RailPosition[] sectionPositions,
                                     double startRatio, double endRatio, List<int[]> corePositions) {
        this.railGroupId = groupId;
        this.logicalRailPositions = copyRailPositions(logicalPositions);
        this.railPositions = copyRailPositions(sectionPositions);
        this.sectionStartRatio = startRatio;
        this.sectionEndRatio = endRatio;
        this.railGroupCorePositions = copyPositions(corePositions);
        this.invalidateRailMapCache();
    }

    public boolean isRailSection() {
        return this.railGroupId != null && this.logicalRailPositions != null && this.logicalRailPositions.length == 2;
    }

    public UUID getRailGroupId() {
        return this.railGroupId;
    }

    @Override
    public boolean isSameLogicalRail(TileEntityLargeRailCore other) {
        if (this == other) {
            return true;
        }
        if (!this.isRailSection() || !(other instanceof TileEntityLargeRailSectionCore)) {
            return false;
        }
        TileEntityLargeRailSectionCore that = (TileEntityLargeRailSectionCore) other;
        if (!that.isRailSection() || !this.railGroupId.equals(that.railGroupId)) {
            return false;
        }
        return this.containsCorePosition(that.getBlockPos().getX(), that.getBlockPos().getY(), that.getBlockPos().getZ())
                && that.containsCorePosition(this.getBlockPos().getX(), this.getBlockPos().getY(), this.getBlockPos().getZ());
    }

    @Override
    public RailPosition[] getLogicalRailPositions() {
        if (this.isRailSection()) {
            return copyRailPositions(this.logicalRailPositions);
        }
        return super.getLogicalRailPositions();
    }

    @Override
    public List<int[]> getRailGroupCorePositions() {
        List<int[]> result = new ArrayList<>(this.railGroupCorePositions.length);
        for (int[] pos : this.railGroupCorePositions) {
            result.add(pos.clone());
        }
        return result;
    }

    @Override
    protected void readRailData(CompoundTag nbt) {
        super.readRailData(nbt);
        this.readSectionData(nbt);
    }

    @Override
    protected void writeRailData(CompoundTag nbt) {
        super.writeRailData(nbt);
        this.writeSectionData(nbt);
    }

    public void readSectionData(CompoundTag parent) {
        this.railGroupId = null;
        this.logicalRailPositions = null;
        this.sectionStartRatio = 0.0D;
        this.sectionEndRatio = 1.0D;
        this.railGroupCorePositions = new int[0][];
        this.invalidateRailMapCache();

        if (!parent.contains(SECTION_TAG)) {
            return;
        }
        CompoundTag section = parent.getCompound(SECTION_TAG);
        if (!section.contains("GroupMost") || !section.contains("GroupLeast")
                || !section.contains("StartRatio") || !section.contains("EndRatio")
                || !section.contains("LogicalStartRP") || !section.contains("LogicalEndRP")
                || !section.contains("CorePositions")) {
            return;
        }

        this.railGroupId = new UUID(section.getLong("GroupMost"), section.getLong("GroupLeast"));
        this.logicalRailPositions = new RailPosition[]{
                RailPosition.readFromNBT(section.getCompound("LogicalStartRP")),
                RailPosition.readFromNBT(section.getCompound("LogicalEndRP"))
        };
        this.sectionStartRatio = section.getDouble("StartRatio");
        this.sectionEndRatio = section.getDouble("EndRatio");

        ListTag positions = section.getList("CorePositions", 10);
        this.railGroupCorePositions = new int[positions.size()][];
        for (int i = 0; i < positions.size(); ++i) {
            CompoundTag pos = positions.getCompound(i);
            this.railGroupCorePositions[i] = new int[]{pos.getInt("X"), pos.getInt("Y"), pos.getInt("Z")};
        }
        this.invalidateRailMapCache();
    }

    public void writeSectionData(CompoundTag parent) {
        if (!this.isRailSection()) {
            return;
        }
        CompoundTag section = new CompoundTag();
        section.putLong("GroupMost", this.railGroupId.getMostSignificantBits());
        section.putLong("GroupLeast", this.railGroupId.getLeastSignificantBits());
        section.putDouble("StartRatio", this.sectionStartRatio);
        section.putDouble("EndRatio", this.sectionEndRatio);
        section.put("LogicalStartRP", this.logicalRailPositions[0].writeToNBT());
        section.put("LogicalEndRP", this.logicalRailPositions[1].writeToNBT());

        ListTag positions = new ListTag();
        for (int[] corePos : this.railGroupCorePositions) {
            CompoundTag pos = new CompoundTag();
            pos.putInt("X", corePos[0]);
            pos.putInt("Y", corePos[1]);
            pos.putInt("Z", corePos[2]);
            positions.add(pos);
        }
        section.put("CorePositions", positions);
        parent.put(SECTION_TAG, section);
    }

    @Override
    public void createRailMap() {
        if (!this.isLoaded()) {
            return;
        }
        if (!this.isRailSection()) {
            super.createRailMap();
            return;
        }
        RailPosition[] logical = copyRailPositions(this.logicalRailPositions);
        RailMapBasic sourceMap = new RailMapBasic(logical[0], logical[1], this.fixRTMRailMapVersion);
        this.railmap = new RailMapSection(sourceMap, this.railPositions[0], this.railPositions[1],
                this.sectionStartRatio, this.sectionEndRatio);
    }

    @Override
    protected void invalidateRailMapCache() {
        this.railmap = null;
    }

    @Override
    public void replaceRail(ResourceStateRail state) {
        if (!this.isRailSection() || this.level == null) {
            super.replaceRail(state);
            return;
        }
        for (TileEntityLargeRailSectionCore core : this.groupCores()) {
            core.replaceRailLocal(state);
        }
    }

    private void replaceRailLocal(ResourceStateRail state) {
        super.replaceRail(state);
    }

    @Override
    public void addSubRail(ResourceStateRail state) {
        if (!this.isRailSection() || this.level == null) {
            super.addSubRail(state);
            return;
        }
        for (TileEntityLargeRailSectionCore core : this.groupCores()) {
            core.addSubRailLocal(state);
        }
    }

    private void addSubRailLocal(ResourceStateRail state) {
        super.addSubRail(state);
    }

    @Override
    public void setSignal(int signal) {
        if (!this.isRailSection() || this.level == null) {
            super.setSignal(signal);
            return;
        }
        // cores of the group in chunks not loaded are set once those have loaded (update) instead of the server
        // thread waiting for them; 1.12 loaded them here
        this.pendingGroupSignal = this.forLoadedGroupCores(core -> core.setSignalLocal(signal)) ? NO_SIGNAL : signal;
    }

    /** a signal not yet set on every core of the group (some were in chunks not loaded), or NO_SIGNAL */
    private int pendingGroupSignal = NO_SIGNAL;
    private static final int NO_SIGNAL = Integer.MIN_VALUE;

    @Override
    public void update() {
        super.update();
        if (this.pendingGroupSignal != NO_SIGNAL && this.level != null && !this.level.isClientSide) {
            int signal = this.pendingGroupSignal;
            if (this.forLoadedGroupCores(core -> core.setSignalLocal(signal))) {
                this.pendingGroupSignal = NO_SIGNAL;
            }
        }
    }

    /**
     * {@code action} for each core of the group whose chunk is loaded (this one included); true when none was
     * left out. A core in a chunk still loading is not read: the read would make the server thread wait for it.
     */
    private boolean forLoadedGroupCores(java.util.function.Consumer<TileEntityLargeRailSectionCore> action) {
        boolean all = true;
        boolean self = false;
        for (int[] pos : this.railGroupCorePositions) {
            if (!tw.com.c_trec.rtmr.chunk.LoadedChunks.request(this.level, pos[0], pos[2])) {
                all = false;
                continue;
            }
            BlockEntity tile = BlockUtil.getTileEntity(this.level, pos[0], pos[1], pos[2]);
            if (tile instanceof TileEntityLargeRailSectionCore core && this.isSameLogicalRail(core)) {
                self |= core == this;
                action.accept(core);
            }
        }
        if (!self) {
            action.accept(this);
        }
        return all;
    }

    private void setSignalLocal(int signal) {
        super.setSignal(signal);
    }

    @Override
    public boolean isLogicalRailOccupied() {
        if (!this.isRailSection() || this.level == null) {
            return super.isLogicalRailOccupied();
        }
        // cores in chunks not loaded are left out instead of the server thread waiting for them: no train runs
        // there, and a core just loaded is not occupied (1.12 loaded it here and read false)
        boolean[] occupied = new boolean[1];
        this.forLoadedGroupCores(core -> occupied[0] |= core.isLocallyOccupied());
        return occupied[0];
    }

    private boolean isLocallyOccupied() {
        return this.isCollidedTrain;
    }

    @Override
    public int getRailRenderMinimumSplit() {
        return this.isRailSection() ? 1 : 0;
    }

    @Override
    public int getRailRenderEndOffset() {
        return (this.isRailSection() && this.sectionEndRatio < 1.0D - RATIO_EPSILON) ? 1 : 0;
    }

    @Override
    public boolean shouldRenderRailStartCap() {
        return !this.isRailSection() || this.sectionStartRatio <= RATIO_EPSILON;
    }

    @Override
    public boolean shouldRenderRailEndCap() {
        return !this.isRailSection() || this.sectionEndRatio >= 1.0D - RATIO_EPSILON;
    }

    @Override
    public void breakLogicalRail() {
        if (!this.isRailSection() || this.level == null) {
            super.breakLogicalRail();
            return;
        }

        List<TileEntityLargeRailSectionCore> cores = this.groupCores();
        for (TileEntityLargeRailSectionCore core : cores) {
            core.breaking = true;
        }

        RailPosition[] logical = copyRailPositions(this.logicalRailPositions);
        RailMapBasic fullMap = new RailMapBasic(logical[0], logical[1], this.fixRTMRailMapVersion);

        LinkedHashSet<BlockPos> candidates = new LinkedHashSet<>();
        for (int[] pos : fullMap.getRailBlockList(this.getResourceState(), true)) {
            candidates.add(new BlockPos(pos[0], pos[1], pos[2]));
        }
        for (TileEntityLargeRailSectionCore core : cores) {
            RailMap rm = core.getRailMap(null);
            if (rm != null) {
                for (int[] pos : rm.getRailBlockList(core.getResourceState(), true)) {
                    candidates.add(new BlockPos(pos[0], pos[1], pos[2]));
                }
            }
        }
        for (int[] pos : this.railGroupCorePositions) {
            candidates.add(new BlockPos(pos[0], pos[1], pos[2]));
        }

        LinkedHashSet<BlockPos> targets = new LinkedHashSet<>();
        for (BlockPos pos : candidates) {
            BlockEntity tile = this.level.getBlockEntity(pos);
            if (tile instanceof TileEntityLargeRailBase) {
                TileEntityLargeRailBase base = (TileEntityLargeRailBase) tile;
                TileEntityLargeRailCore owner = base.getRailCore();
                // a base whose section core is the one being broken finds no core (its block is already gone):
                // it is this rail's when its start point is one of this rail's core positions (it was left behind)
                int[] sp = base.getStartPoint();
                boolean ours = owner != null ? this.isSameLogicalRail(owner)
                        : this.containsCorePosition(sp[0], sp[1], sp[2])
                        || (sp[0] == this.getBlockPos().getX() && sp[1] == this.getBlockPos().getY() && sp[2] == this.getBlockPos().getZ());
                if (ours) {
                    targets.add(pos);
                }
            }
        }
        for (BlockPos pos : targets) {
            this.level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3); // 1.12 setBlockToAir
        }
    }

    @Override
    public void setPos(int x, int y, int z, int prevX, int prevY, int prevZ) {
        int difX = x - prevX;
        int difY = y - prevY;
        int difZ = z - prevZ;
        if (this.isRailSection()) {
            for (RailPosition rp : this.logicalRailPositions) {
                rp.movePos(difX, difY, difZ);
            }
            for (int[] pos : this.railGroupCorePositions) {
                pos[0] += difX;
                pos[1] += difY;
                pos[2] += difZ;
            }
        }
        super.setPos(x, y, z, prevX, prevY, prevZ);
        this.invalidateRailMapCache();
    }

    @Override
    public String getRailShapeName() {
        if (!this.isRailSection()) {
            return super.getRailShapeName();
        }
        RailPosition[] positions = this.logicalRailPositions;
        String sb = "Type:Normal(Section), " +
                "X:" + (positions[1].blockX - positions[0].blockX) + ", " +
                "Y:" + (positions[1].blockY - positions[0].blockY) + ", " +
                "Z:" + (positions[1].blockZ - positions[0].blockZ);
        return sb;
    }

    private List<TileEntityLargeRailSectionCore> groupCores() {
        if (!this.isRailSection() || this.level == null) {
            return Collections.singletonList(this);
        }
        List<TileEntityLargeRailSectionCore> result = new ArrayList<>();
        for (int[] pos : this.railGroupCorePositions) {
            BlockEntity tile = BlockUtil.getTileEntity(this.level, pos[0], pos[1], pos[2]);
            if (tile instanceof TileEntityLargeRailSectionCore) {
                TileEntityLargeRailSectionCore core = (TileEntityLargeRailSectionCore) tile;
                if (this.isSameLogicalRail(core)) {
                    result.add(core);
                }
            }
        }
        if (!result.contains(this)) {
            result.add(this);
        }
        return result;
    }

    private boolean containsCorePosition(int x, int y, int z) {
        for (int[] pos : this.railGroupCorePositions) {
            if (pos[0] == x && pos[1] == y && pos[2] == z) {
                return true;
            }
        }
        return false;
    }

    @Override
    public byte getPacketType() {
        return this.isRailSection() ? PacketLargeRailCore.TYPE_SECTION : super.getPacketType();
    }
}