package jp.ngt.rtm.compat.mtr;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * port addition (MTR rail compat, docs/MTR_RAIL_COMPAT_research.md, PORTING.md "MTR 軌道相容"): RTM trains run on
 * MTR (Minecraft Transit Railway 4.0.5) rails. Server side only; the client only interpolates the bogies as for RTM
 * rails. This class does not reference MTR classes: the MTR side ({@link MtrBackend}) is loaded by name from
 * {@code jp.ngt.rtm.compat.mtr.impl} only when MTR is installed in the tested version, and it publishes immutable
 * rail snapshots ({@link MtrNetwork}) here. Every MTR hook in RTM code is a fallback after the RTM result is null
 * (or, for a bogie that is already on an MTR rail, before it), so with MTR absent / the option off RTM behaves as
 * before. Any error disables the compat for the rest of the run (logged once).
 * <p>
 * Rules (user decisions 2026-11-12):
 * <ul>
 * <li>a bogie on an MTR rail keeps it while its predicted point projects onto it (lateral deviation &lt;= 0.125 m +
 * movement^2, the AE free-endpoint threshold widened by the chord error at speed), crossing nodes by topology</li>
 * <li>facing switch (2+ rails leave the node on the far side): straightest by default; node block redstone powered
 * = the diverging one; 3+ rails: order index 0 = straightest, then the others by turn angle from left to right (as
 * seen in the direction of travel), band = 16 / N, index = min(N - 1, floor(strength / band)), unpowered = 0</li>
 * <li>trailing through a switch: follow the rail the bogie is on (no RTM rigid point pull / derail)</li>
 * <li>MTR one-way rails and speed limits are ignored</li>
 * <li>end of an MTR rail without continuation (and no RTM rail there): derail (FLY) as soon as the predicted point
 * passes the end node centre, like the end of an RTM rail (its end point is the outer edge of the end marker block,
 * the rail blocks stop there and RTM finds no rail beyond it)</li>
 * <li>RTM rail end next to an MTR dead end node (the one-block gap of a joint): the MTR rail is extended straight to
 * the RTM rail end so bogies cross smoothly in both directions</li>
 * <li>ATC / train detector / bumping post can be placed on MTR rails and act on RTM trains there; RTM trains occupy
 * MTR signal blocks (option mtrSignalOccupancy) so that MTR's automated trains stop behind them</li>
 * </ul>
 */
public final class MtrRailCompat {
    public static final String TESTED_MTR_VERSION = "4.0.5";
    private static final String IMPL = "jp.ngt.rtm.compat.mtr.impl.MtrBackendImpl";
    private static final String SELFTEST = "jp.ngt.rtm.compat.mtr.impl.MtrRailSelfTest";

    /** AE FreeEndpointRailResolver's maximum horizontal deviation to keep the current rail */
    static final double KEEP_TOLERANCE = 0.125D;
    /** numeric tolerance beyond an MTR dead end before the bogie derails (RTM rail ends: none) */
    static final double END_ALLOWANCE = 1.0E-4D;
    /** spatial search radius (bogie placement, reload, from an RTM rail): about the RTM ballast half width */
    static final double SEARCH_RADIUS = 1.5D;
    /** block lookups (getRailFromCoordinates): rails passing within this distance of the block centre */
    static final double BLOCK_RADIUS = 1.25D;
    /** train item / installed object clicked block */
    static final double PLACE_RADIUS = 1.0D;
    /** ATC / train detector: rails through the object's position */
    static final double OBJECT_RADIUS = 0.3D;
    private static final int MAX_HOPS = 16;
    /** Phase 5: interval of the MTR block_rails requests (MTR keeps a manual block for 1000 ms) */
    private static final int OCCUPANCY_INTERVAL = 10;

    private static volatile MtrBackend backend;
    private static volatile boolean healthy = true;
    private static String state = "not initialized";
    private static final Map<String, MtrNetwork> NETWORKS = new ConcurrentHashMap<>();
    /** server thread only */
    private static final Map<ServerLevel, LevelState> LEVELS = new IdentityHashMap<>();

    private MtrRailCompat() {
    }

    /*======================================================================================*/
    /* setup                                                                                */
    /*======================================================================================*/

    /** RTMCore#onInitialize */
    public static void init() {
        Optional<String> version = FabricLoader.getInstance().getModContainer("mtr")
                .map(c -> c.getMetadata().getVersion().getFriendlyString());
        if (version.isEmpty()) {
            state = "MTR not installed";
            return;
        }
        String v = version.get();
        if (!v.startsWith(TESTED_MTR_VERSION) && !Boolean.getBoolean("rtm.mtrcompat.anyversion")) {
            state = "MTR " + v + " is not the tested version " + TESTED_MTR_VERSION + " (-Drtm.mtrcompat.anyversion=true to try)";
            RTMCore.LOGGER.warn("[RTM] MTR rail compat inactive: {}", state);
            return;
        }
        try {
            Class<?> c = Class.forName(IMPL);
            backend = (MtrBackend) c.getDeclaredConstructor().newInstance();
        } catch (ClassNotFoundException e) {
            state = "MTR compat implementation not included in this build";
            RTMCore.LOGGER.warn("[RTM] MTR {} found but {}", v, state);
            return;
        } catch (Throwable e) {
            state = "MTR compat implementation failed to load: " + e;
            RTMCore.LOGGER.error("[RTM] MTR rail compat inactive", e);
            return;
        }
        state = "MTR " + v;
        RTMCore.LOGGER.info("[RTM] MTR {} found: MTR rail compat loaded (option Rail/mtrRailCompat = {})", v, RTMConfig.mtrRailCompat);

        ServerTickEvents.START_SERVER_TICK.register(MtrRailCompat::onServerTick);
        ServerTickEvents.END_WORLD_TICK.register(MtrRailCompat::onWorldTick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LEVELS.clear();
            NETWORKS.clear();
            MtrBackend b = backend;
            if (b != null) {
                try {
                    b.serverStopped();
                } catch (Throwable e) {
                    disable("serverStopped", e);
                }
            }
        });
    }

    /** -Drtm.mtrtest (RTMClient): the dev self test lives in the impl package */
    public static void registerSelfTest() {
        try {
            Class.forName(SELFTEST).getMethod("register").invoke(null);
        } catch (Throwable e) {
            RTMCore.LOGGER.error("[mtrtest] FAIL cannot start the MTR self test ({}): {}", state, e.toString());
        }
    }

    /** MTR loaded, implementation healthy, option on */
    public static boolean isActive() {
        return backend != null && healthy && RTMConfig.mtrRailCompat;
    }

    public static boolean isLoaded() {
        return backend != null && healthy;
    }

    public static String status() {
        if (backend == null) return "inactive: " + state;
        if (!healthy) return "disabled after an error (" + state + ")";
        return (RTMConfig.mtrRailCompat ? "active" : "off (Rail/mtrRailCompat = false)") + ", " + state
                + ", signal occupancy " + (RTMConfig.mtrSignalOccupancy ? "on" : "off");
    }

    /** any error: the compat stays off for the rest of the run, RTM rails are not affected */
    public static void disable(String where, Throwable e) {
        if (healthy) {
            healthy = false;
            state = "error in " + where + ": " + e;
            RTMCore.LOGGER.error("[RTM] MTR rail compat disabled after an error in {} (RTM rails are not affected)", where, e);
        }
    }

    /** rtm.mtr.mixins.json: MTR Data#sync TAIL (any thread) */
    public static void onDataSync(Object data) {
        MtrBackend b = backend;
        if (b != null && healthy) {
            try {
                b.onDataSync(data);
            } catch (Throwable e) {
                disable("Data#sync", e);
            }
        }
    }

    /** the backend publishes a new snapshot (any thread) */
    public static void publish(MtrNetwork network) {
        NETWORKS.put(network.dimension, network);
    }

    public static MtrNetwork network(String dimension) {
        return NETWORKS.get(dimension);
    }

    public static Map<String, MtrNetwork> networks() {
        return NETWORKS;
    }

    /** MTR's world id: "namespace/path" (MTR Init#getWorldId) */
    public static String dimensionKey(Level level) {
        ResourceLocation id = level.dimension().location();
        return id.getNamespace() + "/" + id.getPath();
    }

    private static int tickCounter;

    private static void onServerTick(MinecraftServer server) {
        MtrBackend b = backend;
        if (b == null || !healthy) return;
        if (tickCounter++ % 100 == 0) {
            try {
                b.poll(server);
            } catch (Throwable e) {
                disable("poll", e);
            }
        }
    }

    /** after the block entities ticked: the stand-in cores' occupancy (TileEntityLargeRailCore#update), Phase 5 */
    private static void onWorldTick(ServerLevel level) {
        if (!isLoaded()) return;
        LevelState ls = LEVELS.get(level);
        if (ls == null) return;
        try {
            List<String> occupied = null;
            boolean report = RTMConfig.mtrRailCompat && RTMConfig.mtrSignalOccupancy && level.getGameTime() % OCCUPANCY_INTERVAL == 0;
            for (MtrRailCore core : ls.proxies.values()) {
                core.tickOccupancy();
                if (report && core.isLogicalRailOccupied()) {
                    if (occupied == null) occupied = new ArrayList<>();
                    occupied.add(core.railId());
                }
            }
            if (occupied != null) {
                backend.blockRails(ls.dimension, occupied);
            }
        } catch (Throwable e) {
            disable("world tick", e);
        }
    }

    /*======================================================================================*/
    /* per level state: stand-in cores                                                      */
    /*======================================================================================*/

    static final class LevelState {
        final ServerLevel level;
        final String dimension;
        MtrNetwork net;
        final Map<String, MtrRailCore> proxies = new HashMap<>();

        LevelState(ServerLevel level) {
            this.level = level;
            this.dimension = dimensionKey(level);
        }

        /** follow the published snapshot; drop the cores of removed rails */
        void refresh() {
            MtrNetwork n = NETWORKS.get(this.dimension);
            if (n != this.net) {
                this.net = n;
                if (n == null) {
                    this.proxies.clear();
                } else {
                    this.proxies.values().removeIf(core -> n.get(core.railId()) == null);
                }
            }
        }

        /** the cached core of the rail (a new one when the rail changed; extensions kept while the rail is the same) */
        MtrRailCore proxy(MtrRail rail) {
            MtrRailCore core = this.proxies.get(rail.id);
            if (core != null && core.rail() == rail) {
                return core;
            }
            MtrRailCore created = new MtrRailCore(this.level, new RailMapMtr(rail, 0.0D, 0.0D));
            if (core != null) created.copyStateFrom(core);
            this.proxies.put(rail.id, created);
            return created;
        }

        MtrRailCore proxyWithExtension(MtrRail rail, double extA, double extB) {
            MtrRailCore core = this.proxy(rail);
            if (Math.abs(core.mtrRailMap.extA - extA) < 1.0E-6D && Math.abs(core.mtrRailMap.extB - extB) < 1.0E-6D) {
                return core;
            }
            MtrRailCore created = new MtrRailCore(this.level, new RailMapMtr(rail, extA, extB));
            created.copyStateFrom(core);
            this.proxies.put(rail.id, created);
            return created;
        }

        MtrRailCore existing(String id) {
            return this.proxies.get(id);
        }
    }

    /** server thread; null on the client, without a snapshot for the level, or when inactive */
    static LevelState state(Level level) {
        if (!(level instanceof ServerLevel)) return null;
        ServerLevel sl = (ServerLevel) level;
        LevelState ls = LEVELS.get(sl);
        if (ls == null) {
            if (NETWORKS.get(dimensionKey(sl)) == null) return null;
            ls = new LevelState(sl);
            LEVELS.put(sl, ls);
        }
        ls.refresh();
        return ls.net == null ? null : ls;
    }

    /*======================================================================================*/
    /* bogies (EntityBogie#getRail)                                                         */
    /*======================================================================================*/

    /** the RTM rail lookup of EntityBogie#getRail (free endpoint resolver + getRailFromCoordinates) */
    @FunctionalInterface
    public interface RtmLookup {
        TileEntityLargeRailCore find(double px, double py, double pz);
    }

    /** the bogie runs on an MTR rail and the compat is on: {@link #getRailFromMtr} decides */
    public static boolean handles(TileEntityLargeRailCore current) {
        return current instanceof MtrRailCore && isActive();
    }

    /**
     * EntityBogie#getRail for a bogie on an MTR rail: keep it / follow the MTR network over nodes; at an MTR dead end
     * an RTM rail there (joint) or the end allowance; when the bogie left the rail (or it was removed) the RTM lookup,
     * then the spatial search.
     */
    public static TileEntityLargeRailCore getRailFromMtr(EntityBogie bogie, double px, double py, double pz, RtmLookup rtm) {
        TileEntityLargeRailCore current = bogie.getCurrentRailObj();
        LevelState ls;
        try {
            ls = state(bogie.level());
        } catch (Throwable e) {
            disable("getRailFromMtr", e);
            return rtm.find(px, py, pz);
        }
        if (ls == null) {
            return rtm.find(px, py, pz);
        }
        Walk walk;
        try {
            walk = walk(ls, bogie, (MtrRailCore) current, px, pz);
        } catch (Throwable e) {
            disable("walk", e);
            return rtm.find(px, py, pz);
        }
        if (walk.keep != null) {
            return walk.keep;
        }
        TileEntityLargeRailCore found = rtm.find(px, py, pz);
        if (found != null) {
            return found;
        }
        if (walk.deadEnd != null) {
            if (walk.overshoot > END_ALLOWANCE) {
                debug(bogie, px, py, pz, "dead end of " + walk.deadEnd.mtrRailMap + String.format(", %.3f m beyond", walk.overshoot));
                return null;
            }
            return walk.deadEnd;
        }
        try {
            MtrRailCore found2 = spatial(ls, bogie, px, py, pz);
            if (found2 == null) debug(bogie, px, py, pz, "left " + current + " sideways, no rail near");
            return found2;
        } catch (Throwable e) {
            disable("spatial", e);
            return null;
        }
    }

    private static int debugLines;

    /** -Drtm.mtrcompat.debug=true: why a bogie on an MTR rail found no rail (first 50 cases) */
    private static void debug(EntityBogie bogie, double px, double py, double pz, String why) {
        if (Boolean.getBoolean("rtm.mtrcompat.debug") && debugLines++ < 50) {
            RTMCore.LOGGER.info("[RTM] MTR compat: bogie {} at ({}, {}, {}) yaw {} -> predicted ({}, {}, {}): {}", bogie.getId(),
                    String.format("%.3f", bogie.getX()), String.format("%.3f", bogie.getY()), String.format("%.3f", bogie.getZ()), bogie.getYRot(),
                    String.format("%.3f", px), String.format("%.3f", py), String.format("%.3f", pz), why);
        }
    }

    /**
     * EntityBogie#getRail after an RTM rail was found: a bogie at the end of its RTM rail whose predicted point is
     * beyond that end (still in an RTM rail block, e.g. a diagonal end) goes onto an MTR rail starting right after it.
     */
    public static TileEntityLargeRailCore joinFromRtm(EntityBogie bogie, TileEntityLargeRailCore rtm, double px, double py, double pz) {
        if (rtm == null || rtm != bogie.getCurrentRailObj() || rtm instanceof MtrRailCore || !isActive()) {
            return rtm;
        }
        try {
            LevelState ls = state(bogie.level());
            if (ls == null || ls.net.size() == 0) return rtm;
            MtrRailCore core = fromRtmEnd(ls, bogie, px, pz);
            return core != null ? core : rtm;
        } catch (Throwable e) {
            disable("joinFromRtm", e);
        }
        return rtm;
    }

    /**
     * EntityBogie#getRail when no RTM rail was found (bogie on an RTM rail or none): leaving an RTM rail end onto an
     * MTR rail starting right after it (extended back to the RTM end: no jump), else the spatial search.
     */
    public static TileEntityLargeRailCore findMtrRail(EntityBogie bogie, double px, double py, double pz) {
        if (!isActive()) return null;
        try {
            LevelState ls = state(bogie.level());
            if (ls == null) return null;
            TileEntityLargeRailCore current = bogie.getCurrentRailObj();
            if (current != null && !(current instanceof MtrRailCore)) {
                MtrRailCore core = fromRtmEnd(ls, bogie, px, pz);
                if (core != null) return core;
            }
            return spatial(ls, bogie, px, py, pz);
        } catch (Throwable e) {
            disable("findMtrRail", e);
            return null;
        }
    }

    /** the bogie's predicted point is beyond an end of its current RTM rail map: the MTR rail joined there, if any */
    private static MtrRailCore fromRtmEnd(LevelState ls, EntityBogie bogie, double px, double pz) {
        RailMap m = bogie.getCurrentRailMap();
        int split = bogie.getSplit();
        if (m == null || split <= 0 || m instanceof RailMapMtr) return null;
        for (int end = 0; end < 2; ++end) {
            int index = end == 0 ? 0 : split;
            double[] e = m.getRailPos(split, index);
            double ex = e[1], ez = e[0];
            double yaw = Math.toRadians(m.getRailYaw(split, index));
            double ux = Math.sin(yaw), uz = Math.cos(yaw);
            if (end == 0) {
                ux = -ux;
                uz = -uz;
            }
            double dx = px - ex, dz = pz - ez;
            if (dx * ux + dz * uz <= 1.0E-4D || dx * dx + dz * dz > 9.0D) continue;
            double top = m.getRailHeight(split, index);
            MtrRailCore core = mtrRailAfterRtmEnd(ls, ex, top, ez, ux, uz);
            if (core != null) {
                return core;
            }
        }
        return null;
    }

    static final class Walk {
        MtrRailCore keep;
        MtrRailCore deadEnd;
        double overshoot;
    }

    private static Walk walk(LevelState ls, EntityBogie bogie, MtrRailCore current, double px, double pz) {
        Walk w = new Walk();
        MtrRail rail = ls.net.get(current.railId());
        if (rail == null) {
            return w; // removed / changed id: RTM lookup, spatial search
        }
        MtrRailCore core = ls.proxy(rail);
        double mx = px - bogie.getX(), mz = pz - bogie.getZ();
        double tolerance = KEEP_TOLERANCE + mx * mx + mz * mz;
        long cameThrough = Long.MIN_VALUE;
        for (int hop = 0; hop < MAX_HOPS; ++hop) {
            RailMapMtr map = core.mtrRailMap;
            double u = map.nearestU(px, pz, true);
            if (u >= 0.0D && u <= map.total()) {
                double[] p = map.point(u);
                double lateral = Math.hypot(p[0] - px, p[1] - pz);
                if (lateral <= tolerance) {
                    w.keep = core;
                }
                return w;
            }
            boolean atA = u < 0.0D;
            long node = atA ? rail.nodeA : rail.nodeB;
            if (node == cameThrough) {
                // numerically just behind the node we came through (never back onto the previous rail)
                w.keep = core;
                return w;
            }
            double ux = -rail.dirX(node), uz = -rail.dirZ(node);
            MtrRail next = nextRail(ls.level, ls.net, rail, node, ux, uz);
            if (next == null) {
                // dead end: an RTM rail end in the next block makes a joint (extension across the gap)
                double ext = jointExtension(ls.level, rail, node, ux, uz);
                double curExt = atA ? map.extA : map.extB;
                if (Math.abs(ext - curExt) > 1.0E-6D) {
                    core = ls.proxyWithExtension(rail, atA ? ext : map.extA, atA ? map.extB : ext);
                    map = core.mtrRailMap;
                    u = map.nearestU(px, pz, true);
                    if (u >= 0.0D && u <= map.total()) {
                        w.keep = core;
                        return w;
                    }
                }
                w.deadEnd = core;
                w.overshoot = u < 0.0D ? -u : u - map.total();
                return w;
            }
            rail = next;
            core = ls.proxy(next);
            cameThrough = node;
        }
        w.keep = core;
        return w;
    }

    /** the rail a bogie arriving at the node (travelling in direction u) continues on, or null at a dead end */
    static MtrRail nextRail(Level level, MtrNetwork net, MtrRail from, long node, double ux, double uz) {
        List<MtrRail> ahead = new ArrayList<>(2);
        for (MtrRail r : net.atNode(node)) {
            if (r == from) continue;
            if (r.dirX(node) * ux + r.dirZ(node) * uz > 0.0D) {
                ahead.add(r);
            }
        }
        if (ahead.isEmpty()) return null;
        if (ahead.size() == 1) return ahead.get(0);
        return chooseBranch(level, node, ahead, ux, uz);
    }

    /** facing switch selection (user decision 1 of 2026-11-12), see the class comment */
    static MtrRail chooseBranch(Level level, long node, List<MtrRail> ahead, double ux, double uz) {
        List<MtrRail> ordered = orderBranches(node, ahead, ux, uz);
        int strength = 0;
        BlockPos pos = BlockPos.of(node);
        if (level.hasChunkAt(pos)) {
            strength = level.getBestNeighborSignal(pos);
        }
        return ordered.get(branchIndex(ordered.size(), strength));
    }

    /** 2 branches: powered = diverging; N >= 3: band = 16 / N, index = min(N - 1, floor(strength / band)) */
    public static int branchIndex(int n, int strength) {
        if (strength <= 0 || n <= 1) return 0;
        if (n == 2) return 1;
        double band = 16.0D / n;
        return Math.min(n - 1, (int) Math.floor(strength / band));
    }

    /** index 0 = straightest, then by turn angle from left to right (seen in the direction of travel u) */
    public static List<MtrRail> orderBranches(long node, List<MtrRail> ahead, double ux, double uz) {
        int n = ahead.size();
        double[] angle = new double[n];
        double[] p = new double[2];
        double[] o = new double[2];
        for (int i = 0; i < n; ++i) {
            MtrRail r = ahead.get(i);
            boolean fromA = r.isEndA(node);
            double d = Math.min(8.0D, r.length);
            r.geometry.pointXZ(fromA ? 0.0D : r.length, o);
            r.geometry.pointXZ(fromA ? d : r.length - d, p);
            double wx = p[0] - o[0], wz = p[1] - o[1];
            double along = wx * ux + wz * uz;
            double cross = ux * wz - uz * wx; // < 0 = left of u (x east, z south)
            angle[i] = Math.atan2(cross, along);
        }
        Integer[] idx = new Integer[n];
        for (int i = 0; i < n; ++i) idx[i] = i;
        Comparator<Integer> straightness = Comparator.<Integer>comparingDouble(i -> Math.round(Math.abs(angle[i]) * 1.0E6D))
                .thenComparingDouble(i -> ahead.get(i).length)
                .thenComparing(i -> ahead.get(i).id);
        Integer straightest = Arrays.stream(idx).min(straightness).orElse(0);
        List<MtrRail> ordered = new ArrayList<>(n);
        ordered.add(ahead.get(straightest));
        Arrays.stream(idx).filter(i -> !i.equals(straightest))
                .sorted(Comparator.<Integer>comparingDouble(i -> angle[i]).thenComparing(i -> ahead.get(i).id))
                .forEach(i -> ordered.add(ahead.get(i)));
        return ordered;
    }

    /**
     * Joint MTR -> RTM: an RTM rail end in the block after the dead end node (straight ahead, within 0.25 .. 1.75 m,
     * 0.35 m sideways, 1 m height, the RTM rail leading away): the distance to it, else 0.
     */
    static double jointExtension(Level level, MtrRail rail, long node, double ux, double uz) {
        boolean atA = rail.isEndA(node);
        double s = atA ? 0.0D : rail.length;
        double[] p = new double[2];
        rail.geometry.pointXZ(s, p);
        double top = rail.top(s);
        double best = 0.0D;
        for (double probe : new double[]{1.0D, 1.5D}) {
            double qx = p[0] + ux * probe, qz = p[1] + uz * probe;
            if (!level.hasChunkAt(BlockPos.containing(qx, top, qz))) continue;
            TileEntityLargeRailBase base = TileEntityLargeRailBase.getRtmRailFromCoordinates(level, qx, top + 1.0D, qz, Mth.floor(top) - 2);
            TileEntityLargeRailCore core = base == null ? null : base.getRailCore();
            if (core == null || core instanceof MtrRailCore) continue;
            RailMap[] maps = core.getAllRailMaps();
            if (maps == null) continue;
            for (RailMap m : maps) {
                if (m == null) continue;
                int split = Math.max(1, (int) (m.getLength() * 4.0D));
                for (int end = 0; end < 2; ++end) {
                    int index = end == 0 ? 0 : split;
                    double[] e = m.getRailPos(split, index);
                    double dx = e[1] - p[0], dz = e[0] - p[1];
                    double along = dx * ux + dz * uz;
                    double side = Math.abs(ux * dz - uz * dx);
                    if (along < 0.25D || along > 1.75D || side > 0.35D) continue;
                    if (Math.abs(m.getRailHeight(split, index) - top) > 1.0D) continue;
                    double yaw = Math.toRadians(m.getRailYaw(split, index));
                    double ix = Math.sin(yaw), iz = Math.cos(yaw); // direction of increasing index
                    if (end == 1) {
                        ix = -ix;
                        iz = -iz;
                    }
                    // (ix, iz) = into the RTM rail from its end: must lead away from the MTR node
                    if (ix * ux + iz * uz < 0.5D) continue;
                    if (best == 0.0D || along < best) best = along;
                }
            }
            if (best > 0.0D) break;
        }
        return best;
    }

    /** Joint RTM -> MTR: the MTR rail starting at a dead end node right after the RTM rail end E (outward u) */
    private static MtrRailCore mtrRailAfterRtmEnd(LevelState ls, double ex, double ey, double ez, double ux, double uz) {
        double[] p = new double[2];
        MtrRail[] cands = ls.net.candidates(ex + ux, ez + uz);
        for (MtrRail c : cands) {
            for (int end = 0; end < 2; ++end) {
                long node = end == 0 ? c.nodeA : c.nodeB;
                double s = end == 0 ? 0.0D : c.length;
                c.geometry.pointXZ(s, p);
                double dx = p[0] - ex, dz = p[1] - ez;
                double along = dx * ux + dz * uz;
                double side = Math.abs(ux * dz - uz * dx);
                if (along < 0.25D || along > 1.75D || side > 0.35D) continue;
                if (Math.abs(c.top(s) - ey) > 1.0D) continue;
                if (c.dirX(node) * ux + c.dirZ(node) * uz < 0.9D) continue;
                // the node must be an MTR dead end on the RTM side, and the rail taken is the switch choice there
                List<MtrRail> ahead = new ArrayList<>(2);
                boolean behind = false;
                for (MtrRail r : ls.net.atNode(node)) {
                    double dot = r.dirX(node) * ux + r.dirZ(node) * uz;
                    if (dot > 0.0D) ahead.add(r);
                    else behind = true;
                }
                if (behind || ahead.isEmpty()) continue;
                MtrRail chosen = ahead.size() == 1 ? ahead.get(0) : chooseBranch(ls.level, node, ahead, ux, uz);
                boolean atA = chosen.isEndA(node);
                MtrRailCore current = ls.proxy(chosen);
                return ls.proxyWithExtension(chosen, atA ? along : current.mtrRailMap.extA, atA ? current.mtrRailMap.extB : along);
            }
        }
        return null;
    }

    /**
     * Spatial search (no current MTR rail): rails within {@link #SEARCH_RADIUS} whose top block is not above
     * py + 2 (RTM searches down from py + 2): the highest (the first an RTM search would meet), then the nearest,
     * then the one most aligned with the bogie.
     */
    private static MtrRailCore spatial(LevelState ls, Entity bogie, double px, double py, double pz) {
        int maxLevel = Mth.floor(py + 2.0D);
        int minLevel = ls.level.getMinBuildHeight();
        double yaw = Math.toRadians(bogie.getYRot());
        double bx = Math.sin(yaw), bz = Math.cos(yaw);
        MtrRail best = null;
        int bestLevel = Integer.MIN_VALUE;
        double bestDist = Double.MAX_VALUE, bestAlign = -1.0D;
        double[] p = new double[2];
        double[] t = new double[2];
        for (MtrRail c : ls.net.candidates(px, pz)) {
            double s = c.geometry.nearest(px, pz);
            c.geometry.pointXZ(s, p);
            double dist = Math.hypot(p[0] - px, p[1] - pz);
            if (dist > SEARCH_RADIUS) continue;
            int lvl = Mth.floor(c.top(s));
            if (lvl > maxLevel || lvl < minLevel) continue;
            c.geometry.tangent(s, t);
            double align = Math.abs(t[0] * bx + t[1] * bz);
            boolean better;
            if (best == null || lvl != bestLevel) {
                better = best == null || lvl > bestLevel;
            } else if (Math.abs(dist - bestDist) > 1.0E-3D) {
                better = dist < bestDist;
            } else if (Math.abs(align - bestAlign) > 1.0E-6D) {
                better = align > bestAlign;
            } else {
                better = c.id.compareTo(best.id) < 0;
            }
            if (better) {
                best = c;
                bestLevel = lvl;
                bestDist = dist;
                bestAlign = align;
            }
        }
        return best == null ? null : ls.proxy(best);
    }

    /*======================================================================================*/
    /* block lookups (TileEntityLargeRailBase#getRailFromCoordinates / getRailMapFromCoordinates) */
    /*======================================================================================*/

    /**
     * Fallback of TileEntityLargeRailBase#getRailFromCoordinates: the MTR rail "in" block column (x, z) whose top
     * block is in minY..floor(py), the highest first (as the RTM downward search), then the nearest to the block
     * centre. Server only.
     */
    public static TileEntityLargeRailBase getRailAt(Level level, double px, double py, double pz, int minY) {
        return getRailAt(level, null, px, py, pz, minY);
    }

    /** a player viewer breaks ties (switch root) by its view direction */
    private static TileEntityLargeRailBase getRailAt(Level level, Entity viewer, double px, double py, double pz, int minY) {
        if (level == null || level.isClientSide || !isActive()) return null;
        try {
            LevelState ls = state(level);
            if (ls == null) return null;
            double cx = Mth.floor(px) + 0.5D, cz = Mth.floor(pz) + 0.5D;
            int maxLevel = Mth.floor(py);
            double vx = 0.0D, vz = 0.0D;
            if (viewer instanceof net.minecraft.world.entity.player.Player) {
                double yaw = Math.toRadians(viewer.getYRot());
                vx = -Math.sin(yaw);
                vz = Math.cos(yaw);
            }
            MtrRail best = null;
            int bestLevel = Integer.MIN_VALUE;
            double bestDist = Double.MAX_VALUE, bestAlign = -1.0D;
            double[] p = new double[2];
            double[] t = new double[2];
            for (MtrRail c : ls.net.candidates(cx, cz)) {
                double s = c.geometry.nearest(cx, cz);
                c.geometry.pointXZ(s, p);
                double dist = Math.hypot(p[0] - cx, p[1] - cz);
                if (dist > BLOCK_RADIUS) continue;
                int lvl = Mth.floor(c.top(s));
                if (lvl > maxLevel || lvl < minY) continue;
                c.geometry.tangent(s, t);
                double align = Math.abs(t[0] * vx + t[1] * vz);
                boolean better;
                if (best == null || lvl != bestLevel) {
                    better = best == null || lvl > bestLevel;
                } else if (Math.abs(dist - bestDist) > 0.05D) {
                    better = dist < bestDist;
                } else if (Math.abs(align - bestAlign) > 1.0E-6D) {
                    better = align > bestAlign;
                } else {
                    better = c.id.compareTo(best.id) < 0;
                }
                if (better) {
                    best = c;
                    bestLevel = lvl;
                    bestDist = dist;
                    bestAlign = align;
                }
            }
            return best == null ? null : ls.proxy(best);
        } catch (Throwable e) {
            disable("getRailAt", e);
            return null;
        }
    }

    /** Fallback of getRailMapFromCoordinates: a bogie on an MTR rail answers with its own rail */
    public static RailMap getRailMapAt(Level level, Entity entity, double px, double py, double pz) {
        if (level == null || level.isClientSide || !isActive()) return null;
        if (entity instanceof EntityBogie) {
            EntityBogie b = (EntityBogie) entity;
            if (b.getCurrentRailObj() instanceof MtrRailCore && b.getCurrentRailMap() != null
                    && Math.abs(b.getX() - px) < 2.0D && Math.abs(b.getZ() - pz) < 2.0D) {
                return b.getCurrentRailMap();
            }
        }
        TileEntityLargeRailBase rail = getRailAt(level, entity, px, py, pz, level.getMinBuildHeight());
        return rail != null ? rail.getRailMap(entity) : null;
    }

    /**
     * Train item / installed objects clicked on block (x, y, z): MTR rails have no blocks between their nodes, so the
     * clicked block is the node (rail top block y) or the ground under the rail (y + 1). Ties (switch root): the rail
     * most aligned with the player's view.
     */
    public static RailMap getRailMapForPlacement(Level level, Entity entity, int x, int y, int z) {
        if (level == null || level.isClientSide || !isActive()) return null;
        try {
            LevelState ls = state(level);
            if (ls == null) return null;
            double cx = x + 0.5D, cz = z + 0.5D;
            double vx = 0.0D, vz = 0.0D;
            if (entity != null) {
                double yaw = Math.toRadians(entity.getYRot());
                vx = -Math.sin(yaw);
                vz = Math.cos(yaw);
            }
            MtrRail best = null;
            int bestLevel = 0;
            double bestDist = Double.MAX_VALUE, bestAlign = -1.0D;
            double[] p = new double[2];
            double[] t = new double[2];
            for (MtrRail c : ls.net.candidates(cx, cz)) {
                double s = c.geometry.nearest(cx, cz);
                c.geometry.pointXZ(s, p);
                double dist = Math.hypot(p[0] - cx, p[1] - cz);
                if (dist > PLACE_RADIUS) continue;
                int lvl = Mth.floor(c.top(s));
                if (lvl != y && lvl != y + 1) continue;
                c.geometry.tangent(s, t);
                double align = Math.abs(t[0] * vx + t[1] * vz);
                boolean better;
                if (best == null) {
                    better = true;
                } else if (lvl != bestLevel) {
                    better = lvl == y; // the clicked node block itself first
                } else if (Math.abs(dist - bestDist) > 0.05D) {
                    better = dist < bestDist;
                } else if (Math.abs(align - bestAlign) > 1.0E-6D) {
                    better = align > bestAlign;
                } else {
                    better = c.id.compareTo(best.id) < 0;
                }
                if (better) {
                    best = c;
                    bestLevel = lvl;
                    bestDist = dist;
                    bestAlign = align;
                }
            }
            return best == null ? null : ls.proxy(best).getRailMap(entity);
        } catch (Throwable e) {
            disable("getRailMapForPlacement", e);
            return null;
        }
    }

    /** MTR rails through (x, z) with their top block in floor(y) - depth + 1 .. floor(y) */
    private static List<MtrRail> railsThrough(LevelState ls, double x, double y, double z, int depth) {
        List<MtrRail> list = new ArrayList<>(2);
        int top = Mth.floor(y);
        double[] p = new double[2];
        for (MtrRail c : ls.net.candidates(x, z)) {
            double s = c.geometry.nearest(x, z);
            c.geometry.pointXZ(s, p);
            if (Math.hypot(p[0] - x, p[1] - z) > OBJECT_RADIUS) continue;
            int lvl = Mth.floor(c.top(s));
            if (lvl > top || lvl <= top - depth) continue;
            list.add(c);
        }
        return list;
    }

    /**
     * EntityATC#setSignalToRail fallback (no RTM rail in the 8 blocks below): the signal of every MTR rail through
     * the ATC (at a switch root both branches). False when there is none.
     */
    public static boolean setSignalAt(Level level, double x, double y, double z, int signal) {
        if (level == null || level.isClientSide || !isActive()) return false;
        try {
            LevelState ls = state(level);
            if (ls == null) return false;
            List<MtrRail> rails = railsThrough(ls, x, y, z, 8);
            for (MtrRail r : rails) {
                ls.proxy(r).setSignal(signal);
            }
            return !rails.isEmpty();
        } catch (Throwable e) {
            disable("setSignalAt", e);
            return false;
        }
    }

    /**
     * EntityTrainDetector fallback (no RTM rail in the 8 blocks below): an RTM train on an MTR rail through the
     * detector. Null when there is no MTR rail.
     */
    public static Boolean isOccupiedAt(Level level, double x, double y, double z) {
        if (level == null || level.isClientSide || !isActive()) return null;
        try {
            LevelState ls = state(level);
            if (ls == null) return null;
            List<MtrRail> rails = railsThrough(ls, x, y, z, 8);
            if (rails.isEmpty()) return null;
            for (MtrRail r : rails) {
                MtrRailCore core = ls.existing(r.id);
                if (core != null && core.rail() == r && core.isLogicalRailOccupied()) {
                    return Boolean.TRUE;
                }
            }
            return Boolean.FALSE;
        } catch (Throwable e) {
            disable("isOccupiedAt", e);
            return null;
        }
    }

    /*======================================================================================*/
    /* /rtm mtr probe                                                                        */
    /*======================================================================================*/

    public static List<String> probe(Entity player) {
        List<String> lines = new ArrayList<>();
        lines.add("MTR rail compat: " + status());
        for (MtrNetwork n : NETWORKS.values()) {
            lines.add(String.format("  %s: %d train rails, snapshot #%d (%.1f s old)", n.dimension, n.size(), n.version,
                    (System.currentTimeMillis() - n.createdMillis) / 1000.0D));
        }
        if (player == null || !isLoaded()) return lines;
        Level level = player.level();
        LevelState ls = state(level);
        if (ls == null) {
            lines.add("  no MTR rails in " + dimensionKey(level));
            return lines;
        }
        double x = player.getX(), z = player.getZ();
        List<String> ids = new ArrayList<>();
        double[] p = new double[2];
        for (MtrRail c : ls.net.candidates(x, z)) {
            double s = c.geometry.nearest(x, z);
            c.geometry.pointXZ(s, p);
            double dist = Math.hypot(p[0] - x, p[1] - z);
            if (dist > 3.0D) continue;
            ids.add(c.id);
            MtrRailCore core = ls.existing(c.id);
            lines.add(String.format("  %s: s %.2f / %.2f, %.2f m away, top %.4f (player y %.2f), %s, %s",
                    c, s, c.length, dist, c.top(s), player.getY(), c.geometry instanceof MtrRailGeometry.Analytic ? "exact" : "sampled",
                    core == null ? "no RTM state" : "signal " + core.getSignal() + ", occupied " + core.isLogicalRailOccupied()
                            + (core.mtrRailMap.extA > 0.0D || core.mtrRailMap.extB > 0.0D ? String.format(", joint ext %.2f / %.2f", core.mtrRailMap.extA, core.mtrRailMap.extB) : "")));
            for (long node : new long[]{c.nodeA, c.nodeB}) {
                MtrRail[] at = ls.net.atNode(node);
                if (at.length > 2) {
                    BlockPos pos = BlockPos.of(node);
                    lines.add(String.format("    node %d %d %d: %d rails, redstone %d", pos.getX(), pos.getY(), pos.getZ(), at.length,
                            level.getBestNeighborSignal(pos)));
                }
            }
        }
        if (ids.isEmpty()) {
            lines.add("  no MTR rail within 3 m");
        } else {
            try {
                lines.addAll(backend.describeRails(ls.dimension, ids));
            } catch (Throwable e) {
                lines.add("  (MTR state unavailable: " + e + ")");
            }
        }
        return lines;
    }
}
