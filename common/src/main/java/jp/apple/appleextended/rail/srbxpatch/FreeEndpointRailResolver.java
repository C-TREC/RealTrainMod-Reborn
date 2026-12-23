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

/*
 * SRBX-Patchからの移植
 */
package jp.apple.appleextended.rail.srbxpatch;

import jp.apple.appleextended.rail.TileEntityLargeRailSectionCore;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailSwitchCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * the 1.12 version reached Minecraft / RTM members by reflection (SRG / MCP names) to stay out of the
 * coremod; the port calls them directly (no string reflection on MC members). The logic, the failure handling (any
 * runtime error disables the resolver and delegates to the native lookup) and the trace output are unchanged.
 * The bogie fields it read (currentRailObj, currentRailMap, split, prevPosIndex) are read through accessors.
 */
public final class FreeEndpointRailResolver {
    private static final AtomicBoolean warned = new AtomicBoolean();
    private static final boolean debugLookup = Boolean.getBoolean("appleextended.debugRailLookup");
    private static final AtomicLong nextTrace = new AtomicLong();
    private static volatile boolean healthy = true;

    public static boolean isHealthy() {
        return healthy;
    }

    public static Object resolve(EntityBogie bogie, double x, double y, double z) {
        if (!healthy) return null;
        if (!EndpointGeometry.finite(x) || !EndpointGeometry.finite(y) || !EndpointGeometry.finite(z)) return null;
        try {
            Level world = bogie.level();
            if (world == null || world.isClientSide) return null;
            TileEntityLargeRailCore core = bogie.getCurrentRailObj();
            RailMap map = bogie.getCurrentRailMap();
            int split = bogie.getSplit();
            int previous = bogie.getPrevPosIndex();
            if (core == null || map == null || split <= 0 || previous < 0 || previous > split) return null;
            double bx = bogie.getX();
            double bz = bogie.getZ();
            double movement = Math.hypot(x - bx, z - bz);
            if (!EndpointGeometry.finite(movement) || movement > 10.0) return null;
            int margin = (int) Math.ceil((movement + 1.0) * 360.0);
            if (!live(world, core)) return null;
            RailMap[] maps = core.getAllRailMaps();
            boolean live = false;
            if (maps != null) for (int i = 0; i < maps.length; i++) live |= maps[i] == map;
            if (!live) return null;
            RailPosition start = map.getStartRP(), end = map.getEndRP();
            double sx = start.posX, sz = start.posZ;
            double ex = end.posX, ez = end.posZ;
            double sy = map.getRailYaw(split, Math.min(1, split));
            double ey = map.getRailYaw(split, Math.max(0, split - 1));
            if (!EndpointGeometry.finite(sy) || !EndpointGeometry.finite(ey)) return null;
            boolean freeStart = previous <= margin && EndpointGeometry.freeInteriorEndpoint(sx, sz, sy);
            boolean freeEnd = split - previous <= margin && EndpointGeometry.freeInteriorEndpoint(ex, ez, ey);
            double[] previousPoint = map.getRailPos(split, previous);
            if (Math.hypot(bx - previousPoint[1], bz - previousPoint[0]) > 0.25
                    || !validHeight(map, bogie, split, previous, y)) return null;
            // Ownership of overlapping ballast is not a reason to change a live map.
            // Still release it at either nearby endpoint plane: boundary endpoints
            // use native lookup, free interior endpoints use precise connection lookup.
            if (previous <= margin && projection(x - sx, z - sz, sy) < -1E-7)
                return crossed(world, bogie, core, start, sy + 180, x, y, z, bx, bz, movement, freeStart);
            if (split - previous <= margin && projection(x - ex, z - ez, ey) > 1E-7)
                return crossed(world, bogie, core, end, ey, x, y, z, bx, bz, movement, freeEnd);
            int search = (int) Math.ceil((movement + 0.25) * 360.0);
            int low = Math.max(0, previous - search), high = Math.min(split, previous + search);
            double best = Double.MAX_VALUE;
            int nearest = previous;
            // Try the projected sample first. Dense lookup remains the conservative fallback.
            double localYaw = map.getRailYaw(split, previous);
            if (!EndpointGeometry.finite(localYaw)) return null;
            double tangent = Math.toRadians(localYaw);
            int projected = Math.max(low, Math.min(high, previous + (int) Math.round(
                    ((x - bx) * Math.sin(tangent) + (z - bz) * Math.cos(tangent)) * 360.0)));
            double[] predicted = map.getRailPos(split, projected);
            double pdx = x - predicted[1], pdz = z - predicted[0];
            double projectedDistance = pdx * pdx + pdz * pdz;
            // Within one sampling step: no tile search and no redundant dense scan.
            if (projectedDistance <= 1.0 / (360.0 * 360.0) && validHeight(map, bogie, split, projected, y))
                return retained(core, previous, split, x, y, z);
            for (int i = low; i <= high; i++) {
                double[] point = map.getRailPos(split, i);
                double dx = x - point[1], dz = z - point[0];
                double distance = dx * dx + dz * dz;
                if (distance < best) {
                    best = distance;
                    nearest = i;
                }
            }
            if (best > 0.015625) return null; // 0.125m maximum horizontal deviation
            if (!validHeight(map, bogie, split, nearest, y)) return null;
            return retained(core, previous, split, x, y, z);
        } catch (RuntimeException error) {
            healthy = false;
            if (warned.compareAndSet(false, true))
                System.err.println("[AppleExtended] free endpoint hook unavailable; delegating to native lookup: " + error);
            return null;
        }
    }

    private static Object retained(TileEntityLargeRailCore core, int previous, int split, double x, double y, double z) {
        // Opt-in, at most one message per second globally; no world/entity cache.
        if (traceAllowed()) {
            System.out.println("[AppleExtended AE lookup] retained: core=" + core.getBlockPos()
                    + ", index=" + previous + "/" + split + ", predicted=" + x + "," + y + "," + z);
        }
        return core;
    }

    private static boolean traceAllowed() {
        if (!debugLookup) return false;
        long now = System.nanoTime(), next = nextTrace.get();
        return (next == 0 || now - next >= 0) && nextTrace.compareAndSet(next, now + 1000000000L);
    }

    private static double projection(double x, double z, double yaw) {
        double angle = Math.toRadians(yaw);
        return x * Math.sin(angle) + z * Math.cos(angle);
    }

    private static boolean live(Level world, TileEntityLargeRailCore core) {
        BlockPos position = core.getBlockPos();
        // 1.12 !isInvalid() && world.isBlockLoaded(pos) && world.getTileEntity(pos) == core
        return !core.isRemoved()
                && loaded(world, position)
                && world.getBlockEntity(position) == core;
    }

    private static RailMap activeMap(TileEntityLargeRailCore core, EntityBogie bogie, Level world) {
        // Match resetRailObj rather than selecting an inactive branch from getAllRailMaps.
        if (core instanceof TileEntityLargeRailSwitchCore)
            return ((TileEntityLargeRailSwitchCore) core).getSwitch().getNearestPoint(bogie).getActiveRailMap(world);
        return core.getRailMap(bogie);
    }

    private static Object connected(Level world, EntityBogie bogie, TileEntityLargeRailCore current, RailPosition endpoint, double exitYaw,
                                    double x, double y, double z, double bx, double bz, double movement) {
        double ex = endpoint.posX, ez = endpoint.posZ;
        double ey = endpoint.posY;
        if (projection(x - bx, z - bz, exitYaw) <= 0 || Math.hypot(x - ex, z - ez) > movement + 0.25) return null;
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        TileEntityLargeRailCore selected = null;
        int fx = (int) Math.floor(ex), fy = (int) Math.floor(ey), fz = (int) Math.floor(ez);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                for (int dy = -2; dy <= 2; dy++) {
                    BlockPos position = new BlockPos(fx + dx, fy + dy, fz + dz);
                    if (!loaded(world, position)) continue;
                    BlockEntity tile = world.getBlockEntity(position);
                    if (tile == null) continue;
                    if (!(tile instanceof TileEntityLargeRailBase)) continue; // 1.12: classes without getRailCore()
                    // a core in a chunk not loaded yet is not read (the bogie's own lookup then holds the train)
                    if (!((TileEntityLargeRailBase) tile).isCoreLoaded()) continue;
                    TileEntityLargeRailCore candidate = ((TileEntityLargeRailBase) tile).getRailCore();
                    if (candidate == null || candidate == current || !visited.add(candidate) || !live(world, candidate))
                        continue;
                    RailMap map = activeMap(candidate, bogie, world);
                    if (map == null || map == bogie.getCurrentRailMap()) continue;
                    if (fitsConnection(map, bogie, endpoint, exitYaw, x, y, z, movement)) {
                        if (selected != null && selected != candidate) return null;
                        selected = candidate;
                    }
                }
        return selected;
    }

    private static Object crossed(Level world, EntityBogie bogie, TileEntityLargeRailCore current, RailPosition endpoint, double exitYaw,
                                  double x, double y, double z, double bx, double bz, double movement, boolean free) {
        double ex = endpoint.posX, ez = endpoint.posZ;
        if (projection(x - bx, z - bz, exitYaw) <= 0 || Math.hypot(x - ex, z - ez) > movement + 0.25) return null;
        // Section owner positions survive overlapping ballast ownership. Prefer only a
        // live member of the same logical group with a matching physical endpoint.
        if (current instanceof TileEntityLargeRailSectionCore && ((TileEntityLargeRailSectionCore) current).isRailSection()) {
            List<int[]> corePositions = ((TileEntityLargeRailSectionCore) current).getRailGroupCorePositions();
            TileEntityLargeRailCore selected = null;
            int size = corePositions.size();
            if (size >= 0 && size <= 4096) for (int i = 0; i < size; i++) {
                int[] p = corePositions.get(i);
                if (p == null || p.length < 3) continue;
                BlockPos position = new BlockPos(p[0], p[1], p[2]);
                if (!loaded(world, position)) continue;
                BlockEntity tile = world.getBlockEntity(position);
                if (tile == null || tile == current || !(tile instanceof TileEntityLargeRailSectionCore)) continue;
                TileEntityLargeRailCore candidate = (TileEntityLargeRailCore) tile;
                if (!current.isSameLogicalRail(candidate) || !live(world, candidate))
                    continue;
                RailMap map = activeMap(candidate, bogie, world);
                if (map != null && fitsConnection(map, bogie, endpoint, exitYaw, x, y, z, movement)) {
                    if (selected != null && selected != candidate) return null;
                    selected = candidate;
                }
            }
            if (selected != null) {
                if (traceAllowed()) System.out.println("[AppleExtended AE lookup] section transition: from="
                        + current.getBlockPos() + ", to=" + selected.getBlockPos());
                return selected;
            }
        }
        return free ? connected(world, bogie, current, endpoint, exitYaw, x, y, z, bx, bz, movement) : null;
    }

    private static boolean fitsConnection(RailMap map, EntityBogie bogie, RailPosition endpoint, double exitYaw,
                                          double x, double y, double z, double movement) {
        double ex = endpoint.posX, ez = endpoint.posZ;
        double ey = endpoint.posY;
        RailPosition start = map.getStartRP(), end = map.getEndRP();
        double length = map.getLength();
        if (!EndpointGeometry.finite(length) || length <= 0 || length > Integer.MAX_VALUE / 360.0) return false;
        int count = Math.max(1, (int) (length * 360.0));
        boolean fits = false;
        for (int side = 0; side < 2; side++) {
            RailPosition rp = side == 0 ? start : end;
            if (Math.hypot(rp.posX - ex, rp.posZ - ez) > 0.001
                    || Math.abs(rp.posY - ey) > 0.03) continue;
            double yaw = map.getRailYaw(count, side == 0 ? Math.min(1, count) : Math.max(0, count - 1));
            double inward = side == 0 ? yaw : yaw + 180.0;
            if (!EndpointGeometry.finite(inward) || Math.cos(Math.toRadians(inward - exitYaw)) < 0.95) continue;
            double progress = projection(x - ex, z - ez, inward);
            if (progress < 0 || progress > length + 0.001) continue;
            int reach = Math.min(count, (int) Math.ceil((movement + 0.25) * 360.0));
            int nearest = side == 0 ? 0 : count;
            double best = Double.MAX_VALUE;
            for (int n = 0; n <= reach; n++) {
                int index = side == 0 ? n : count - n;
                double[] point = map.getRailPos(count, index);
                double distance = Math.pow(x - point[1], 2) + Math.pow(z - point[0], 2);
                if (distance < best) {
                    best = distance;
                    nearest = index;
                }
            }
            if (best <= 0.015625 && validHeight(map, bogie, count, nearest, y)) fits = true;
        }
        return fits;
    }

    private static boolean validHeight(RailMap map, EntityBogie bogie, int split, int index, double y) {
        double railY = map.getRailHeight(split, index);
        double offset = bogie.getYOffset();
        return EndpointGeometry.finite(railY) && EndpointGeometry.finite(offset)
                && Math.abs(y - (railY + offset)) <= 0.75;
    }

    /**
     * 1.12 World#isBlockLoaded: the chunk is loaded. Not Level#hasChunkAt: on a server it is already true while the chunk
     * is still loading, and the block entity read then made the server thread wait until the chunk had loaded.
     */
    private static boolean loaded(Level world, BlockPos position) {
        return world.getChunkSource().getChunkNow(position.getX() >> 4, position.getZ() >> 4) != null;
    }
}
