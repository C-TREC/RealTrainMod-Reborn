package jp.ngt.rtm.compat.mtr;

import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMRail;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailNormalCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * port addition (MTR rail compat): stand-in RTM rail core for one MTR rail. It is never placed in the world (like
 * the wiring dummies, {@code TileEntityDummyEW}); one instance per (level, MTR rail id) is cached by
 * {@link MtrRailCompat} so that bogies keep the same {@code currentRailObj} while they run on the rail and the RTM
 * per-rail state (ATC signal, train occupancy for train detectors) lives on it.
 * Position = the node block of MTR end A; block state = the RTM rail core's.
 */
public final class MtrRailCore extends TileEntityLargeRailNormalCore {
    public final RailMapMtr mtrRailMap;
    private final RailMap[] allMaps;

    public MtrRailCore(Level level, RailMapMtr map) {
        super(NGTRegHandler.getTileEntityType(TileEntityLargeRailNormalCore.class),
                new BlockPos(map.rail.ax, map.rail.ay, map.rail.az), RTMRail.largeRailCore.defaultBlockState());
        this.mtrRailMap = map;
        this.allMaps = new RailMap[]{map};
        this.railPositions = new RailPosition[]{map.getStartRP(), map.getEndRP()};
        this.railmap = map;
        this.startPoint[0] = map.rail.ax;
        this.startPoint[1] = map.rail.ay;
        this.startPoint[2] = map.rail.az;
        this.setLevel(level);
    }

    public String railId() {
        return this.mtrRailMap.rail.id;
    }

    public MtrRail rail() {
        return this.mtrRailMap.rail;
    }

    /** server tick (MtrRailCompat): the RTM core's update() for a block that is not in the world */
    void tickOccupancy() {
        this.isCollidedTrain = this.colliding;
        this.colliding = false;
    }

    /** a replacement for the same MTR rail (new geometry or extension) keeps the RTM state */
    void copyStateFrom(MtrRailCore old) {
        this.setSignal(old.getSignal());
        this.isCollidedTrain = old.isCollidedTrain;
        this.colliding = old.colliding;
    }

    @Override
    public RailMap getRailMap(Entity entity) {
        return this.mtrRailMap;
    }

    @Override
    public RailMap[] getAllRailMaps() {
        return this.allMaps;
    }

    @Override
    public void createRailMap() {
    }

    @Override
    public boolean isLoaded() {
        return true;
    }

    @Override
    public boolean isReberbSound() {
        return false;
    }

    @Override
    public boolean isSameLogicalRail(TileEntityLargeRailCore other) {
        return other instanceof MtrRailCore && ((MtrRailCore) other).railId().equals(this.railId());
    }

    @Override
    public String getRailShapeName() {
        MtrRail r = this.rail();
        return "Type:MTR, Id:" + r.id + ", X:" + (r.bx - r.ax) + ", Y:" + (r.by - r.ay) + ", Z:" + (r.bz - r.az);
    }

    /* not a block in the world: no ticking, packets, saving, world changes */

    @Override
    public void update() {
    }

    @Override
    public void sendPacket() {
    }

    @Override
    public void markDirty() {
    }

    @Override
    public void setChanged() {
    }

    @Override
    public void setRemoved() {
    }

    @Override
    public void invalidate() {
    }

    @Override
    public void onChunkUnload() {
    }

    @Override
    public void breakLogicalRail() {
    }

    @Override
    public boolean relocateRail(RailPosition[] newPositions) {
        return false;
    }

    @Override
    public void setStartPoint(int x, int y, int z) {
    }

    @Override
    public void setRailPositions(RailPosition[] par1) {
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        return nbt;
    }

    @Override
    public void updateResourceState() {
    }

    @Override
    public String toString() {
        return "MtrRailCore[" + this.mtrRailMap + "]";
    }
}
