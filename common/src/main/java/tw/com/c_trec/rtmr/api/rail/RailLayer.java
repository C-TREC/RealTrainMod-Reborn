package tw.com.c_trec.rtmr.api.rail;

import jp.ngt.rtm.item.ItemRail;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import jp.ngt.rtm.rail.BlockMarker;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMapBasic;
import jp.ngt.rtm.rail.util.RailPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Add-on extension point: straight RTM rails laid by code. RTM itself never calls it.
 * <ul>
 * <li>{@link #layStraight}: a straight rail from one block to another (same height, same X or same Z), the same rail
 * as two facing markers on those blocks built with the rail item (RTM's own rail building, incl. the chunk sections of
 * a long rail), with a given model / ballast. Returns what was laid ({@link LaidRail}, savable to NBT).</li>
 * <li>{@link #remove}: removes exactly that rail again (nothing drops), only while it is still the rail that was laid
 * there.</li>
 * </ul>
 * Server side only.
 */
public final class RailLayer {
    private RailLayer() {
    }

    /**
     * How the rail looks.
     *
     * @param model         the rail model name (ModelRail), null = RTM's default rail (the rail item's default, 1067mm_Wood)
     * @param ballast       the ballast block, null = RTM's default (gravel), {@link Blocks#AIR} = no ballast (nothing is
     *                      drawn under the rail, as with an empty ballast slot in the rail settings GUI)
     * @param ballastHeight the ballast height (rail settings "Height"; 0 or less = RTM's default 0.0625)
     * @param autoSplit     split a rail that crosses chunk borders into sections, as the rail item does by default
     */
    public record Options(@Nullable String model, @Nullable Block ballast, float ballastHeight, boolean autoSplit) {
        /** RTM's default rail: the rail item's default model, gravel ballast */
        public static Options defaults() {
            return new Options(null, null, 0.0F, true);
        }

        /** RTM's default rail model without ballast */
        public static Options noBallast() {
            return new Options(null, Blocks.AIR, 0.0F, true);
        }

        /** the rail state these options give */
        public ResourceStateRail toState() {
            ResourceStateRail state = ItemRail.getDefaultProperty();
            if (this.model != null && !this.model.isEmpty()) {
                state.setResourceName(this.model);
            }
            if (this.ballast != null) {
                state.setBlock(this.ballast, 0);
            }
            if (this.ballastHeight > 0.0F) {
                state.setHeight(this.ballastHeight);
            }
            state.setAutoSplit(this.autoSplit);
            return state;
        }
    }

    /**
     * A rail laid by {@link #layStraight}.
     *
     * @param start  the first block of the rail (the lower X or Z end)
     * @param end    the last block
     * @param cores  the rail core block(s): one, or one per section of a split rail
     * @param blocks every rail block of it (cores included) right after it was laid
     */
    public record LaidRail(BlockPos start, BlockPos end, List<BlockPos> cores, List<BlockPos> blocks) {
        public CompoundTag save() {
            CompoundTag nbt = new CompoundTag();
            nbt.put("Start", NbtUtils.writeBlockPos(this.start));
            nbt.put("End", NbtUtils.writeBlockPos(this.end));
            nbt.put("Cores", writeList(this.cores));
            nbt.put("Blocks", writeList(this.blocks));
            return nbt;
        }

        /** null when the tag is not a saved LaidRail */
        @Nullable
        public static LaidRail load(@Nullable CompoundTag nbt) {
            if (nbt == null || !nbt.contains("Start", Tag.TAG_COMPOUND) || !nbt.contains("End", Tag.TAG_COMPOUND)) {
                return null;
            }
            return new LaidRail(NbtUtils.readBlockPos(nbt.getCompound("Start")), NbtUtils.readBlockPos(nbt.getCompound("End")),
                    readList(nbt.getList("Cores", Tag.TAG_COMPOUND)), readList(nbt.getList("Blocks", Tag.TAG_COMPOUND)));
        }

        private static ListTag writeList(List<BlockPos> l) {
            ListTag t = new ListTag();
            for (BlockPos p : l) {
                t.add(NbtUtils.writeBlockPos(p));
            }
            return t;
        }

        private static List<BlockPos> readList(ListTag t) {
            List<BlockPos> l = new ArrayList<>();
            for (int i = 0; i < t.size(); ++i) {
                l.add(NbtUtils.readBlockPos(t.getCompound(i)));
            }
            return l;
        }
    }

    /**
     * Lays a straight rail from {@code start} to {@code end} (both blocks are part of the rail; same Y, same X or same
     * Z, at least 2 blocks). Every block the rail needs must be air or a rail marker (markers are replaced, as the rail
     * item does); otherwise nothing is placed. No item is used, no chat message is sent.
     *
     * @return what was laid, or null (client side, not straight, an obstacle, RTM did not build it)
     */
    @Nullable
    public static LaidRail layStraight(Level level, BlockPos start, BlockPos end, Options options) {
        if (level == null || level.isClientSide || start.getY() != end.getY() || start.equals(end)
                || (start.getX() != end.getX() && start.getZ() != end.getZ())) {
            return null;
        }
        boolean alongX = start.getZ() == end.getZ();
        BlockPos a = (alongX ? start.getX() <= end.getX() : start.getZ() <= end.getZ()) ? start : end;
        BlockPos b = a == start ? end : start;
        // the two markers facing each other (BlockMarker#getMarkerDir): 0 / 4 along Z, 2 / 6 along X
        RailPosition rpA = new RailPosition(a.getX(), a.getY(), a.getZ(), alongX ? 2 : 0, 0);
        RailPosition rpB = new RailPosition(b.getX(), b.getY(), b.getZ(), alongX ? 6 : 4, 0);
        ResourceStateRail state = (options == null ? Options.defaults() : options).toState();

        List<int[]> need = new RailMapBasic(copy(rpA), copy(rpB), RailMapBasic.fixRTMRailMapVersionCurrent).getRailBlockList(state, true);
        for (int[] p : need) {
            BlockState s = level.getBlockState(new BlockPos(p[0], p[1], p[2]));
            if (!s.isAir() && !(s.getBlock() instanceof BlockMarker)) {
                return null;
            }
        }
        // BlockMarker#createRail takes the second of two markers at the same height as the start (the core): b, a -> a
        List<RailPosition> rps = new ArrayList<>(Arrays.asList(rpB, rpA));
        BlockMarker.createRail(level, a.getX(), a.getY(), a.getZ(), rps, state, true, true);

        TileEntityLargeRailCore core = null;
        for (BlockPos p : new BlockPos[]{a, b}) {
            if (level.getBlockEntity(p) instanceof TileEntityLargeRailCore c && matches(c, a, b)) {
                core = c;
                break;
            }
        }
        if (core == null) {
            return null;
        }
        List<BlockPos> cores = new ArrayList<>();
        cores.add(core.getBlockPos().immutable());
        for (int[] p : core.getRailGroupCorePositions()) {
            BlockPos c = new BlockPos(p[0], p[1], p[2]);
            if (!cores.contains(c)) {
                cores.add(c);
            }
        }
        List<BlockPos> blocks = new ArrayList<>();
        for (int[] p : need) {
            BlockPos pos = new BlockPos(p[0], p[1], p[2]);
            if (level.getBlockEntity(pos) instanceof TileEntityLargeRailBase base) {
                TileEntityLargeRailCore owner = base.getRailCore();
                if (owner != null && matches(owner, a, b) && !blocks.contains(pos)) {
                    blocks.add(pos);
                }
            }
        }
        for (BlockPos c : cores) {
            if (!blocks.contains(c)) {
                blocks.add(c);
            }
        }
        return new LaidRail(a.immutable(), b.immutable(), List.copyOf(cores), List.copyOf(blocks));
    }

    /** the rail is still there as it was laid (a core of it is still a rail core from start to end) */
    public static boolean isPresent(Level level, LaidRail rail) {
        return findCore(level, rail) != null;
    }

    /**
     * Removes the rail laid by {@link #layStraight}: breaks it as RTM breaks a rail (all its blocks; other rails
     * overlapping it stay), nothing drops. Does nothing when the rail there is no longer that rail (already broken,
     * or another rail now).
     *
     * @return true when the rail was removed
     */
    public static boolean remove(Level level, LaidRail rail) {
        if (level == null || level.isClientSide || rail == null) {
            return false;
        }
        TileEntityLargeRailCore core = findCore(level, rail);
        if (core == null) {
            return false;
        }
        // setting a core block to air breaks the whole (logical) rail: BlockLargeRailBase#onRemove -> breakLogicalRail
        level.setBlock(core.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        // a block of it that RTM left behind (should not happen): only blocks without a core
        for (BlockPos p : rail.blocks()) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof BlockLargeRailBase && level.getBlockEntity(p) instanceof TileEntityLargeRailBase base
                    && base.getRailCore() == null) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        return true;
    }

    @Nullable
    private static TileEntityLargeRailCore findCore(Level level, LaidRail rail) {
        for (BlockPos p : rail.cores()) {
            if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) {
                continue; // not isLoaded: true while the chunk is still loading, and the read would wait for it
            }
            BlockEntity be = level.getBlockEntity(p);
            if (be instanceof TileEntityLargeRailCore core && matches(core, rail.start(), rail.end())) {
                return core;
            }
        }
        return null;
    }

    /** the core's (logical) rail runs from block a to block b */
    private static boolean matches(TileEntityLargeRailCore core, BlockPos a, BlockPos b) {
        RailPosition[] rps = core.getLogicalRailPositions();
        if (rps == null || rps.length != 2 || rps[0] == null || rps[1] == null) {
            return false;
        }
        return (at(rps[0], a) && at(rps[1], b)) || (at(rps[0], b) && at(rps[1], a));
    }

    private static boolean at(RailPosition rp, BlockPos p) {
        return rp.blockX == p.getX() && rp.blockY == p.getY() && rp.blockZ == p.getZ();
    }

    private static RailPosition copy(RailPosition rp) {
        return RailPosition.readFromNBT(rp.writeToNBT());
    }
}
