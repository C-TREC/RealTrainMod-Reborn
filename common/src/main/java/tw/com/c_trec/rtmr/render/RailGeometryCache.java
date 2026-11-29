package tw.com.c_trec.rtmr.render;

import jp.apple.appleextended.rail.util.RailMapSection;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailMapBasic;
import jp.ngt.rtm.rail.util.RailMapSwitch;
import jp.ngt.rtm.rail.util.RailPosition;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.Arrays;
import java.util.function.Function;

/**
 * port (perf, user decision 2026-11-30): the static rail geometry ({@code RailPartsRendererBase#createRailGeometry})
 * of a rail core, kept on the core while every input it is computed from is unchanged. The geometry is rebuilt by
 * RailPartsRendererBase two or three times per rail and frame while a refresh is pending (shouldRerenderRail, or the
 * brightness of a sample still in an unloaded / unlit chunk: K behaviour, checked every frame); it does not depend on
 * the rail index (sub rails share it).
 * <p>
 * Key (compared before every use, render thread): the core position, railPositions[0] (object, block x / z, pos x / z),
 * minimum split, end offset, and per rail map the map object and what its samples read: lines (by identity), start /
 * end rail positions (objects; posY, cantEdge, cantCenter, cantRandom by bit pattern); for a sectioned rail also the
 * section's start rail position and source map. Rail maps of other classes (script rail maps, turntables) are not
 * cached. {@code -Drtm.perf.railgeom=false} turns it off.
 */
@Environment(EnvType.CLIENT)
public final class RailGeometryCache {
    public static boolean enabled = !"false".equals(System.getProperty("rtm.perf.railgeom"));

    private Object[] refs = new Object[0];
    private long[] vals = new long[0];
    private Object geometry;

    private static Object[] scratchRefs = new Object[32];
    private static long[] scratchVals = new long[64];
    private static int nRefs, nVals;

    private RailGeometryCache() {
    }

    /**
     * the geometry of {@code core}: the stored one if the key is unchanged, else {@code build} applied to the core
     * (stored when not null)
     */
    @SuppressWarnings("unchecked")
    public static <G> G get(TileEntityLargeRailCore core, Object holder, java.util.function.Consumer<Object> setHolder,
                            Function<TileEntityLargeRailCore, G> build) {
        if (!enabled) return build.apply(core);
        try {
            if (!key(core)) return build.apply(core);
            RailGeometryCache c = holder instanceof RailGeometryCache h ? h : null;
            if (c != null && c.geometry != null && c.refs.length == nRefs && c.vals.length == nVals
                    && Arrays.equals(c.vals, 0, nVals, scratchVals, 0, nVals)
                    && Arrays.equals(c.refs, 0, nRefs, scratchRefs, 0, nRefs, IDENTITY)) {
                return (G) c.geometry;
            }
            // the key as read before building (building changes none of it)
            Object[] refs = Arrays.copyOf(scratchRefs, nRefs);
            long[] vals = Arrays.copyOf(scratchVals, nVals);
            G g = build.apply(core);
            if (g != null) {
                if (c == null) {
                    c = new RailGeometryCache();
                    setHolder.accept(c);
                }
                c.refs = refs;
                c.vals = vals;
                c.geometry = g;
            }
            return g;
        } finally {
            Arrays.fill(scratchRefs, 0, scratchRefs.length, null);
        }
    }

    private static final java.util.Comparator<Object> IDENTITY = (a, b) -> a == b ? 0 : 1;

    /** the key of {@code core} into the scratch arrays; false if it cannot be cached */
    private static boolean key(TileEntityLargeRailCore core) {
        nRefs = 0;
        nVals = 0;
        RailMap[] maps = core.getAllRailMaps();
        RailPosition[] rps = core.getRailPositions();
        if (maps == null || rps == null || rps.length == 0 || rps[0] == null) return false;
        RailPosition rp0 = rps[0];
        ref(rp0);
        val(core.getBlockPos().getX());
        val(core.getBlockPos().getZ());
        val(rp0.blockX);
        val(rp0.blockZ);
        val(Double.doubleToRawLongBits(rp0.posX));
        val(Double.doubleToRawLongBits(rp0.posZ));
        val(core.getRailRenderMinimumSplit());
        val(core.getRailRenderEndOffset());
        val(maps.length);
        for (RailMap m : maps) {
            if (m == null) return false;
            ref(m);
            RailMapBasic basic;
            if (m instanceof RailMapSection s) {
                ref(s.getStartRP());
                val(Double.doubleToRawLongBits(s.getStartRP().posY));
                basic = s.getSource();
            } else if (m instanceof RailMapBasic b) {
                basic = b;
            } else {
                return false;
            }
            if (basic == null || (basic.getClass() != RailMapBasic.class && basic.getClass() != RailMapSwitch.class)) {
                return false;
            }
            ref(basic);
            ref(basic.getLineHorizontal());
            ref(basic.getLineVertical());
            RailPosition s = basic.getStartRP(), e = basic.getEndRP();
            ref(s);
            ref(e);
            val(Double.doubleToRawLongBits(s.posY));
            val(Double.doubleToRawLongBits(e.posY));
            val(Float.floatToRawIntBits(s.cantEdge));
            val(Float.floatToRawIntBits(e.cantEdge));
            val(Float.floatToRawIntBits(s.cantCenter));
            val(Float.floatToRawIntBits(s.cantRandom));
        }
        return true;
    }

    private static void ref(Object o) {
        if (nRefs == scratchRefs.length) scratchRefs = Arrays.copyOf(scratchRefs, nRefs * 2);
        scratchRefs[nRefs++] = o;
    }

    private static void val(long v) {
        if (nVals == scratchVals.length) scratchVals = Arrays.copyOf(scratchVals, nVals * 2);
        scratchVals[nVals++] = v;
    }
}
