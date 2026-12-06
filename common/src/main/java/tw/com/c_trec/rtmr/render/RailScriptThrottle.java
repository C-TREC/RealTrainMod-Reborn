package tw.com.c_trec.rtmr.render;

import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailSwitchCore;
import jp.ngt.rtm.rail.util.Point;
import jp.ngt.rtm.rail.util.SwitchType;
import jp.ngt.rtm.render.RailPartsRendererBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * port (perf, user decision 2026-11-30, "C", 2+3 hybrid; an approved change from 1.12, which runs the script every
 * frame): the pack script's renderRailDynamic (turnouts: the moving rails, every half block a few Parts) of rail cores
 * farther than {@link #nearBlocks} from the camera is not run every frame. When it runs, what it draws is recorded
 * ({@link LegacyDrawRecorder}); on the other frames the record is drawn again (camera transform of the frame, the same
 * draw path and batching as the script's own draws).
 * <ul>
 *   <li>within {@link #nearBlocks} (distance from the camera to the core's render box): every frame, as before, unless
 *       {@link #nearReplay} (user decision 2026-12-01, rtm.cfg Render/replayUnchangedModels, was nearRailScriptReplay): then like a standing train
 *       (VehicleRenderCache) - recorded every run, replayed once the last {@link #NEAR_STABLE} runs of every rail of the
 *       core drew exactly the same (LegacyDrawRecorder#sameOutput) with the switch state unchanged, run again when the
 *       switch state changes or moves (immediately, as before) and at least every {@link #nearRecheckMs}; a core whose
 *       script keeps drawing differently (animated) or writes DataMap values is run plainly for a while;</li>
 *   <li>farther: run (and record) when there is no record yet / it cannot be replayed (state before it differs, a mesh was
 *       recompiled), when the switch state changed or moves (the movement of every point, Point#getMovement), when the
 *       record is older than {@link #maxStaleMs}; otherwise the cores that ran longest ago, as many as the per-frame
 *       time budget {@link #budgetMs} holds (measured cost of their last run; at least one per frame), replay the rest;</li>
 *   <li>a script that cannot be recorded (raw GL, immediate geometry, ... see LegacyDrawRecorder) runs every frame; after
 *       three failed recordings in a row it is not tried again for 10 s;</li>
 *   <li>with an Iris shader pack in use as well (the replayed draws go through the Iris programs like the script's own;
 *       RenderPerf.iristhrottle), not in pass 1, not for scripts using raw GL (ScriptRawGl).</li>
 * </ul>
 * Cores off screen are not rendered at all (as before), so neither run nor replayed; a core coming into view with a
 * record older than the staleness bound runs. Render thread only. Settings: rtm.cfg Render (RTMConfig) with
 * {@code -Drtm.perf.railthrottle[.near|.budget|.stale]} as overrides (RenderConfig).
 */
@Environment(EnvType.CLIENT)
public final class RailScriptThrottle {
    private RailScriptThrottle() {
    }

    public static boolean enabled = true;
    public static int nearBlocks = 64;
    public static double budgetMs = 1.5;
    public static int maxStaleMs = 1000;
    /** rtm.cfg Render/replayUnchangedModels, was nearRailScriptReplay: near cores replay as well when their script keeps drawing the same */
    public static boolean nearReplay = true;
    /** a near replayed core runs its script again at least this often (ms) */
    public static int nearRecheckMs = Integer.getInteger("rtm.perf.railthrottle.nearrecheck", 1000);
    /** identical runs in a row before a near core is replayed */
    static final int NEAR_STABLE = 2;
    /** statistics: near cores - 0 run plainly, 1 run (recorded), 2 replayed */
    public static final long[] NEAR_STATS = new long[3];

    /** statistics: runs by reason - 0 near, 1 no record, 2 switch changed / moving, 3 stale, 4 round robin, 5 replay refused, 6 not recordable */
    public static final long[] RUNS = new long[7];
    public static long REPLAYS, FRAMES, DISTANT_NANOS;
    /** dev check: the longest time (ns) a core was drawn with another switch state than its current one */
    public static long MAX_LAG_NANOS;

    private static final int NEAR = 0, PLAIN = 1, RUN = 2, REPLAY = 3;
    private static final long DEFAULT_COST = 100_000L, NO_CAPTURE_NANOS = 10_000_000_000L;

    private static final class Core {
        LegacyDrawRecorder.Record[] recs = new LegacyDrawRecorder.Record[1];
        /** switch state each record shows */
        Object[] recSw = new Object[1];
        float[][] recMoves = new float[1][];
        long lastRun = Long.MIN_VALUE;
        long cost = DEFAULT_COST;
        long costFrame = -1L;
        long decided = -1L;
        int mode;
        Object curSw;
        float[] curMoves;
        int failStreak;
        long noCaptureUntil = Long.MIN_VALUE;
        /** near (nearReplay): identical runs in a row per rail, runs in a row that drew differently, plain until then */
        int[] stable = new int[1];
        int unstableStreak;
        long nearPlainUntil = Long.MIN_VALUE;
        /** decided near this frame */
        boolean near;
        // dev check: drawn switch state
        Object drawnSw;
        float[] drawnMoves;
        long changeSeen;
    }

    private static long frame;
    private static long frameNanos;
    private static long spent;
    private static int rrRuns;
    private static long threshold = Long.MIN_VALUE;
    private static boolean irisPack;
    private static ArrayList<Core> seen = new ArrayList<>(), seenPrev = new ArrayList<>();
    private static final Comparator<Core> OLDEST_FIRST = (a, b) -> Long.compare(a.lastRun, b.lastRun);

    /** LevelRenderer#renderLevel start: a new frame (budget, round-robin cut) */
    public static void beginFrame() {
        frame++;
        frameNanos = System.nanoTime();
        ArrayList<Core> t = seenPrev;
        seenPrev = seen;
        seen = t;
        seen.clear();
        spent = 0L;
        rrRuns = 0;
        threshold = Long.MIN_VALUE;
        if (!enabled) {
            seenPrev.clear();
            return;
        }
        FRAMES++;
        // the distant cores of the last frame, oldest run first, as many as the budget holds (at least one): those that
        // ran at or before the last of them are due this frame
        seenPrev.sort(OLDEST_FIRST);
        long budget = budgetNanos(), acc = 0L;
        int k = 0;
        for (Core c : seenPrev) {
            if (k > 0 && acc + c.cost > budget) break;
            acc += c.cost;
            threshold = c.lastRun;
            k++;
        }
        seenPrev.clear();
        // shader pack in use: replayed as well since the Iris draw path (RenderPerf.iristhrottle; was: always run)
        irisPack = !tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderPerf.iristhrottle && IrisCompat.loaded() && IrisCompat.isShaderPackInUse();
    }

    private static long budgetNanos() {
        return (long) (Math.max(0.0D, budgetMs) * 1.0E6D);
    }

    /** RailPartsRendererBase#renderRailDynamic of rail {@code index} of {@code te} (x, y, z = block - camera) */
    public static void renderDynamic(RailPartsRendererBase r, TileEntityLargeRailCore te, int index, double x, double y, double z, float pt) {
        if (irisPack || MinecraftForgeClient.getRenderPass() > 0 || r.scriptUsesRawGl() || LegacyDrawRecorder.capturing()) {
            // (capturing: the rail core is being recorded as a whole by the retained renderer, BlockEntityKinds.RAIL)
            r.runRailDynamicScript(te, x, y, z, pt);
            return;
        }
        Core c = te.railScriptThrottle instanceof Core k ? k : null;
        if (c == null) te.railScriptThrottle = c = new Core();
        int rails = te.subRails.size() + 1;
        if (c.recs.length != rails) {
            c.recs = new LegacyDrawRecorder.Record[rails];
            c.recSw = new Object[rails];
            c.recMoves = new float[rails][];
            c.stable = new int[rails];
        }
        if (index < 0 || index >= rails) {
            r.runRailDynamicScript(te, x, y, z, pt);
            return;
        }
        if (c.decided != frame) decide(c, te, x, y, z);
        switch (c.mode) {
            case NEAR, PLAIN -> {
                r.runRailDynamicScript(te, x, y, z, pt);
                drawn(c);
                return;
            }
            case REPLAY -> {
                LegacyDrawRecorder.Record rec = c.recs[index];
                if (rec != null && LegacyDrawRecorder.replay(rec, x, y, z)) {
                    REPLAYS++;
                    if (c.near) NEAR_STATS[2]++;
                    if (index == 0) {
                        c.drawnSw = c.recSw[0];
                        c.drawnMoves = c.recMoves[0];
                    }
                    return;
                }
                RUNS[5]++;
            }
            default -> {
            }
        }
        long t0 = System.nanoTime();
        boolean capture = LegacyDrawRecorder.begin(x, y, z);
        boolean wasCapturing = jp.ngt.rtm.modelpack.state.DataMap.capturing, wasChanged = jp.ngt.rtm.modelpack.state.DataMap.changedWhileCapturing;
        jp.ngt.rtm.modelpack.state.DataMap.capturing = capture;
        jp.ngt.rtm.modelpack.state.DataMap.changedWhileCapturing = false;
        boolean ok = false, sideEffect;
        try {
            ok = r.runRailDynamicScript(te, x, y, z, pt);
        } finally {
            sideEffect = jp.ngt.rtm.modelpack.state.DataMap.changedWhileCapturing;
            jp.ngt.rtm.modelpack.state.DataMap.capturing = wasCapturing;
            jp.ngt.rtm.modelpack.state.DataMap.changedWhileCapturing = wasChanged;
        }
        LegacyDrawRecorder.Record rec = capture ? LegacyDrawRecorder.end(ok) : null;
        LegacyDrawRecorder.Record prev = c.recs[index];
        boolean sameState = prev != null && c.recSw[index] == c.curSw && java.util.Arrays.equals(c.recMoves[index], c.curMoves);
        boolean sameOut = rec != null && sameState && !sideEffect && LegacyDrawRecorder.sameOutput(prev, rec);
        c.stable[index] = sameOut ? c.stable[index] + 1 : 0;
        if (c.near && rec != null) {
            // a near core that keeps drawing differently with the switch standing (animated script) / writing DataMap
            // values: no record of it would be replayed, recording only costs - run plainly for a while
            if (sameOut) {
                c.unstableStreak = 0;
            } else if ((sameState || sideEffect) && ++c.unstableStreak >= 4 * c.recs.length) {
                c.unstableStreak = 0;
                c.nearPlainUntil = frameNanos + 5_000_000_000L;
            }
        }
        LegacyDrawRecorder.supersede(prev, rec, sameOut);
        c.recs[index] = rec;
        c.recSw[index] = c.curSw;
        c.recMoves[index] = c.curMoves == null ? null : c.curMoves.clone();
        c.lastRun = frameNanos;
        if (rec == null) {
            if (++c.failStreak >= 3) c.noCaptureUntil = frameNanos + NO_CAPTURE_NANOS;
        } else {
            c.failStreak = 0;
        }
        long dt = System.nanoTime() - t0;
        if (c.costFrame != frame) {
            c.costFrame = frame;
            c.cost = 0L;
        }
        c.cost += dt;
        if (!c.near) {
            spent += dt;
            DISTANT_NANOS += dt;
        }
        if (index == 0) drawn(c);
    }

    private static void decide(Core c, TileEntityLargeRailCore te, double x, double y, double z) {
        c.decided = frame;
        BlockPos pos = te.getBlockPos();
        double camX = pos.getX() - x, camY = pos.getY() - y, camZ = pos.getZ() - z;
        AABB box = te.getRenderBoundingBox();
        double dx, dy, dz;
        if (box == TileEntityCustom.INFINITE_EXTENT_AABB || !Double.isFinite(box.minX) || !Double.isFinite(box.maxX)) {
            dx = x + 0.5D;
            dy = y + 0.5D;
            dz = z + 0.5D;
        } else {
            dx = Math.max(Math.max(box.minX - camX, camX - box.maxX), 0.0D);
            dy = Math.max(Math.max(box.minY - camY, camY - box.maxY), 0.0D);
            dz = Math.max(Math.max(box.minZ - camZ, camZ - box.maxZ), 0.0D);
        }
        signature(c, te);
        if (c.drawnMoves != null || c.drawnSw != null || c.curSw != null) {
            boolean same = c.drawnSw == c.curSw && java.util.Arrays.equals(c.drawnMoves, c.curMoves);
            if (!same && c.changeSeen == 0L) c.changeSeen = frameNanos;
        }
        double near = nearBlocks;
        c.near = dx * dx + dy * dy + dz * dz <= near * near;
        if (c.near) {
            RUNS[0]++;
            decideNear(c);
            return;
        }
        if (c.noCaptureUntil > frameNanos) {
            c.mode = PLAIN;
            RUNS[6]++;
            return;
        }
        seen.add(c);
        boolean missing = false, changed = false;
        for (int i = 0; i < c.recs.length; ++i) {
            if (c.recs[i] == null) missing = true;
            else if (c.recSw[i] != c.curSw || !java.util.Arrays.equals(c.recMoves[i], c.curMoves)) changed = true;
        }
        if (missing) {
            c.mode = RUN;
            RUNS[1]++;
        } else if (changed) {
            c.mode = RUN;
            RUNS[2]++;
        } else if (frameNanos - c.lastRun >= (long) maxStaleMs * 1_000_000L) {
            c.mode = RUN;
            RUNS[3]++;
        } else if (c.lastRun <= threshold && (spent < budgetNanos() || rrRuns == 0)) {
            c.mode = RUN;
            rrRuns++;
            RUNS[4]++;
        } else {
            c.mode = REPLAY;
        }
    }

    /** a core within {@link #nearBlocks}: run every frame (as before), or with {@link #nearReplay} see the class comment */
    private static void decideNear(Core c) {
        if (!nearReplay || c.noCaptureUntil > frameNanos || c.nearPlainUntil > frameNanos) {
            c.mode = NEAR;
            NEAR_STATS[0]++;
            return;
        }
        boolean replay = frameNanos - c.lastRun < (long) nearRecheckMs * 1_000_000L;
        for (int i = 0; i < c.recs.length && replay; ++i) {
            replay = c.recs[i] != null && c.stable[i] >= NEAR_STABLE && c.recSw[i] == c.curSw && java.util.Arrays.equals(c.recMoves[i], c.curMoves);
        }
        if (replay) {
            c.mode = REPLAY;
        } else {
            c.mode = RUN;
            NEAR_STATS[1]++;
        }
    }

    /** the switch state the script draws: the switch object and the movement of each of its points */
    private static void signature(Core c, TileEntityLargeRailCore te) {
        if (!(te instanceof TileEntityLargeRailSwitchCore sc)) {
            c.curSw = null;
            c.curMoves = null;
            return;
        }
        SwitchType sw = sc.getSwitch();
        c.curSw = sw;
        Point[] points = sw == null ? null : sw.getPoints();
        if (points == null) {
            c.curMoves = null;
            return;
        }
        float[] m = c.curMoves;
        if (m == null || m.length != points.length) m = new float[points.length];
        for (int i = 0; i < points.length; ++i) m[i] = points[i] == null ? 0.0F : points[i].getMovement();
        c.curMoves = m;
    }

    /** dev check: the core now shows its current switch state */
    private static void drawn(Core c) {
        if (c.changeSeen != 0L) {
            MAX_LAG_NANOS = Math.max(MAX_LAG_NANOS, frameNanos - c.changeSeen);
            c.changeSeen = 0L;
        }
        c.drawnSw = c.curSw;
        c.drawnMoves = c.curMoves == null ? null : c.curMoves.clone();
    }

    /** statistics since {@link #resetStats}, per frame over {@code frames} frames */
    public static String stats(double frames) {
        double n = Math.max(1.0D, frames);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(java.util.Locale.ROOT, "on=%b near=%d budget=%.2fms stale=%dms runs(near/first/changed/stale/rr/refused/plain)=", enabled, nearBlocks, budgetMs, maxStaleMs));
        for (int i = 0; i < RUNS.length; ++i) sb.append(i == 0 ? "" : "/").append(String.format(java.util.Locale.ROOT, "%.1f", RUNS[i] / n));
        sb.append(String.format(java.util.Locale.ROOT, " replays=%.1f replayDraws=%.1f lane=%.1f moved=%.1f distantScriptMs=%.3f recorded=%.1f fails=%s refused=%s maxLagMs=%.1f",
                REPLAYS / n, LegacyDrawRecorder.REPLAYED_DRAWS / n, LegacyDrawRecorder.LANE_DRAWS / n, LegacyDrawRecorder.MOVED_REPLAYS / n, DISTANT_NANOS / 1e6 / n,
                LegacyDrawRecorder.RECORDED / n, java.util.Arrays.toString(LegacyDrawRecorder.FAILS), java.util.Arrays.toString(LegacyDrawRecorder.REFUSED),
                MAX_LAG_NANOS / 1e6));
        sb.append(String.format(java.util.Locale.ROOT, " nearReplay=%b near(plain/run/replay)=%.1f/%.1f/%.1f", nearReplay, NEAR_STATS[0] / n, NEAR_STATS[1] / n, NEAR_STATS[2] / n));
        return sb.toString();
    }

    public static void resetStats() {
        java.util.Arrays.fill(NEAR_STATS, 0L);
        java.util.Arrays.fill(RUNS, 0L);
        REPLAYS = FRAMES = DISTANT_NANOS = 0L;
        MAX_LAG_NANOS = 0L;
        LegacyDrawRecorder.resetStats();
    }
}
