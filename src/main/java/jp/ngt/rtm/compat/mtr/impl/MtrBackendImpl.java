package jp.ngt.rtm.compat.mtr.impl;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.compat.mtr.MtrBackend;
import jp.ngt.rtm.compat.mtr.MtrNetwork;
import jp.ngt.rtm.compat.mtr.MtrRail;
import jp.ngt.rtm.compat.mtr.MtrRailCompat;
import jp.ngt.rtm.compat.mtr.MtrRailGeometry;
import net.minecraft.server.MinecraftServer;
import org.mtr.core.Main;
import org.mtr.core.data.Position;
import org.mtr.core.data.Rail;
import org.mtr.core.data.RailMath;
import org.mtr.core.data.TransportMode;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Vector;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.mod.Init;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * port addition (MTR rail compat): the only code that touches MTR (4.0.5, MIT) classes besides the dev self test.
 * Loaded by name from {@link MtrRailCompat#init()} when MTR is installed.
 * <ul>
 * <li>snapshot: at the end of MTR {@code Data#sync} (mixin) or from a poll that MTR runs on its own simulation thread
 * ({@code Simulator#run}), the train rails of {@code Data#positionsToRail} are copied into {@link MtrRail} records;
 * records of unchanged MTR Rail objects (MTR replaces a Rail object whenever it changes) are reused</li>
 * <li>geometry: MTR's RailMath fields are read by reflection (MTR names, never remapped) into
 * {@link MtrRailGeometry.Analytic} and checked against RailMath#getPosition; otherwise sampled</li>
 * <li>signal occupancy: {@code Rail#blockRail} (MTR's own "block rails" operation) on MTR's thread</li>
 * </ul>
 * Never blocks MTR's thread and never waits for it.
 */
public final class MtrBackendImpl implements MtrBackend {
    private static final AtomicLong VERSION = new AtomicLong();
    private static final String[] DOUBLE_FIELDS = {"h1", "k1", "r1", "tStart1", "tEnd1", "h2", "k2", "r2", "tStart2", "tEnd2", "verticalRadius"};
    private static final String[] BOOLEAN_FIELDS = {"reverseT1", "isStraight1", "reverseT2", "isStraight2"};
    private static final String[] LONG_FIELDS = {"yStart", "yEnd"};

    private final Field[] doubleFields = new Field[DOUBLE_FIELDS.length];
    private final Field[] booleanFields = new Field[BOOLEAN_FIELDS.length];
    private final Field[] longFields = new Field[LONG_FIELDS.length];
    private final boolean analytic;
    private int analyticMismatches;

    private final Map<String, Simulator> simulators = new ConcurrentHashMap<>();
    /** per simulator, touched only on that simulator's thread */
    private final Map<Simulator, SimState> states = new WeakHashMap<>();

    private static final class SimState {
        /** MTR Rail -> its record, or Boolean.FALSE (not a train rail RTM can use) */
        IdentityHashMap<Rail, Object> cache = new IdentityHashMap<>();
        long fingerprint = Long.MIN_VALUE;
        volatile boolean pending;
    }

    public MtrBackendImpl() {
        boolean ok = true;
        try {
            for (int i = 0; i < DOUBLE_FIELDS.length; ++i) doubleFields[i] = field(DOUBLE_FIELDS[i]);
            for (int i = 0; i < BOOLEAN_FIELDS.length; ++i) booleanFields[i] = field(BOOLEAN_FIELDS[i]);
            for (int i = 0; i < LONG_FIELDS.length; ++i) longFields[i] = field(LONG_FIELDS[i]);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ok = false;
            RTMCore.LOGGER.warn("[RTM] MTR RailMath fields not found ({}): MTR rails are sampled every 0.25 m instead", e.toString());
        }
        this.analytic = ok;
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field f = RailMath.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private SimState state(Simulator simulator) {
        synchronized (this.states) {
            return this.states.computeIfAbsent(simulator, s -> new SimState());
        }
    }

    /*======================================================================================*/

    @Override
    public void onDataSync(Object data) {
        if (data instanceof Simulator) {
            Simulator simulator = (Simulator) data;
            this.simulators.put(simulator.dimension, simulator);
            this.snapshot(simulator);
        }
    }

    private boolean pollUnavailable;

    @Override
    public void poll(MinecraftServer server) {
        if (this.pollUnavailable) return;
        List<Simulator> list;
        try {
            list = currentSimulators();
        } catch (IllegalStateException e) {
            // another MTR version: only the Data#sync hook remains (the compat itself stays on)
            this.pollUnavailable = true;
            RTMCore.LOGGER.warn("[RTM] MTR simulators not reachable ({}): MTR rail snapshots only from the Data#sync hook", e.getCause() == null ? e : e.getCause());
            return;
        }
        if (list == null) return;
        for (Simulator simulator : list) {
            this.simulators.put(simulator.dimension, simulator);
            SimState st = this.state(simulator);
            if (st.pending) continue;
            st.pending = true;
            // on MTR's thread (the server thread's MTR tick without threaded simulation): consistent data, no waiting here
            simulator.run(() -> {
                try {
                    if (fingerprint(simulator) != st.fingerprint || MtrRailCompat.network(simulator.dimension) == null) {
                        this.snapshot(simulator);
                    }
                } catch (Throwable e) {
                    MtrRailCompat.disable("snapshot poll", e);
                } finally {
                    st.pending = false;
                }
            });
        }
    }

    private static Field mainField, simulatorsField;

    /** MTR's running simulators (Init.main -> Main.simulators, MTR names), null before the server started */
    @SuppressWarnings("unchecked")
    static List<Simulator> currentSimulators() {
        try {
            if (mainField == null) {
                Field f = Init.class.getDeclaredField("main");
                f.setAccessible(true);
                Field g = Main.class.getDeclaredField("simulators");
                g.setAccessible(true);
                mainField = f;
                simulatorsField = g;
            }
            Object main = mainField.get(null);
            if (main == null) return null;
            return new ArrayList<>((Collection<Simulator>) simulatorsField.get(main));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("MTR Init.main / Main.simulators", e);
        }
    }

    static Simulator simulator(String dimension) {
        List<Simulator> list = currentSimulators();
        if (list != null) {
            for (Simulator s : list) {
                if (s.dimension.equals(dimension)) return s;
            }
        }
        return null;
    }

    private static long fingerprint(Simulator simulator) {
        long h = simulator.rails.size();
        for (Rail rail : simulator.rails) {
            h = h * 31L + System.identityHashCode(rail);
        }
        return h;
    }

    /** on the thread that owns the simulator's data */
    private void snapshot(Simulator simulator) {
        SimState st = this.state(simulator);
        IdentityHashMap<Rail, Object> previous = st.cache;
        IdentityHashMap<Rail, Object> next = new IdentityHashMap<>(previous.size() + 16);
        List<MtrRail> records = new ArrayList<>();
        simulator.positionsToRail.forEach((Position p1, Map<Position, Rail> map) -> map.forEach((Position p2, Rail rail) -> {
            if (next.containsKey(rail)) return;
            Object rec = previous.get(rail);
            if (rec == null) {
                MtrRail converted = this.convert(rail, p1, p2);
                rec = converted != null ? converted : Boolean.FALSE;
            }
            next.put(rail, rec);
            if (rec instanceof MtrRail) records.add((MtrRail) rec);
        }));
        st.cache = next;
        st.fingerprint = fingerprint(simulator);
        MtrRailCompat.publish(new MtrNetwork(simulator.dimension, VERSION.incrementAndGet(), records));
    }

    private MtrRail convert(Rail rail, Position p1, Position p2) {
        if (rail.getTransportMode() != TransportMode.TRAIN || !rail.isValid()) return null;
        RailMath math = rail.railMath;
        if (math.getShape() == Rail.Shape.CABLE) return null;
        double length = math.getLength();
        if (!(length >= 0.5D)) return null;
        // RailMath runs from the "smaller" position: the end its s = 0 lies at
        Vector v0 = math.getPosition(0.0D, false);
        double d1 = sq(v0.x() - (p1.getX() + 0.5D)) + sq(v0.z() - (p1.getZ() + 0.5D));
        double d2 = sq(v0.x() - (p2.getX() + 0.5D)) + sq(v0.z() - (p2.getZ() + 0.5D));
        Position a = d1 <= d2 ? p1 : p2;
        Position b = d1 <= d2 ? p2 : p1;
        MtrRailGeometry geometry = this.analytic ? this.analytic(math) : null;
        if (geometry == null) {
            geometry = sampled(math, length);
        }
        return new MtrRail(rail.getHexId(), (int) a.getX(), (int) a.getY(), (int) a.getZ(), (int) b.getX(), (int) b.getY(), (int) b.getZ(), geometry);
    }

    private static double sq(double d) {
        return d * d;
    }

    private MtrRailGeometry analytic(RailMath math) {
        try {
            double[] d = new double[DOUBLE_FIELDS.length];
            for (int i = 0; i < d.length; ++i) d[i] = this.doubleFields[i].getDouble(math);
            boolean[] b = new boolean[BOOLEAN_FIELDS.length];
            for (int i = 0; i < b.length; ++i) b[i] = this.booleanFields[i].getBoolean(math);
            long yStart = this.longFields[0].getLong(math);
            long yEnd = this.longFields[1].getLong(math);
            int shape = math.getShape() == Rail.Shape.TWO_RADII ? MtrRailGeometry.Analytic.SHAPE_TWO_RADII : MtrRailGeometry.Analytic.SHAPE_QUADRATIC;
            MtrRailGeometry.Analytic g = new MtrRailGeometry.Analytic(d[0], d[1], d[2], d[3], d[4], b[0], b[1],
                    d[5], d[6], d[7], d[8], d[9], b[2], b[3], yStart, yEnd, shape, d[10]);
            // same numbers as MTR's own evaluation, else the sampled fallback
            double[] p = new double[2];
            double length = math.getLength();
            for (int i = 0; i <= 8; ++i) {
                double s = length * i / 8.0D;
                Vector v = math.getPosition(s, false);
                g.pointXZ(s, p);
                if (Math.abs(p[0] - v.x()) > 1.0E-6D || Math.abs(p[1] - v.z()) > 1.0E-6D || Math.abs(g.height(s) - v.y()) > 1.0E-6D) {
                    if (this.analyticMismatches++ < 5) {
                        RTMCore.LOGGER.warn("[RTM] MTR rail geometry differs from RailMath at s {} ({} {} {} vs {} {} {}): sampled", s,
                                p[0], g.height(s), p[1], v.x(), v.y(), v.z());
                    }
                    return null;
                }
            }
            return g;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (this.analyticMismatches++ < 5) {
                RTMCore.LOGGER.warn("[RTM] MTR RailMath not readable ({}): sampled", e.toString());
            }
            return null;
        }
    }

    private static MtrRailGeometry sampled(RailMath math, double length) {
        double step = Math.max(0.25D, length / 20000.0D);
        int n = (int) Math.ceil(length / step) + 1;
        double[] xs = new double[n], ys = new double[n], zs = new double[n];
        for (int i = 0; i < n; ++i) {
            Vector v = math.getPosition(Math.min(length, i * step), false);
            xs[i] = v.x();
            ys[i] = v.y();
            zs[i] = v.z();
        }
        return new MtrRailGeometry.Sampled(xs, ys, zs, step, length);
    }

    /*======================================================================================*/

    @Override
    public void blockRails(String dimension, Collection<String> railIds) {
        Simulator simulator = this.simulators.get(dimension);
        if (simulator == null) return;
        List<String> ids = new ArrayList<>(railIds);
        simulator.run(() -> {
            try {
                for (String id : ids) {
                    Rail rail = simulator.railIdMap.get(id);
                    if (rail != null) {
                        // MTR's "block rails" (BlockRails#blockRails): empty colour list = the rail's signal colours, held
                        // for 1000 ms of MTR time, reserved with vehicle id 0 so that every MTR vehicle sees a red block
                        rail.blockRail(new LongArrayList());
                    }
                }
            } catch (Throwable e) {
                MtrRailCompat.disable("blockRails", e);
            }
        });
    }

    @Override
    public void serverStopped() {
        this.simulators.clear();
        synchronized (this.states) {
            this.states.clear();
        }
    }

    @Override
    public List<String> describeRails(String dimension, Collection<String> railIds) {
        List<String> lines = new ArrayList<>();
        Simulator simulator = this.simulators.get(dimension);
        if (simulator == null) return lines;
        // debug only: read from the server thread (racy with threaded simulation; errors are only shown)
        for (String id : railIds) {
            Rail rail = simulator.railIdMap.get(id);
            if (rail == null) continue;
            List<Long> blocked = new ArrayList<>();
            rail.iterateCurrentlyBlockedSignalColors(blocked::add);
            lines.add("  MTR " + id + ": signal colours " + rail.getSignalColors() + ", blocked " + blocked
                    + ", speed limit " + rail.getSpeedLimitKilometersPerHour(false) + "/" + rail.getSpeedLimitKilometersPerHour(true) + " km/h");
        }
        return lines;
    }
}
