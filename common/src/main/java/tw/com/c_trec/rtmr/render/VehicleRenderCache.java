package tw.com.c_trec.rtmr.render;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.modelpack.state.DataMap;
import jp.ngt.rtm.render.PartsRenderer;
import jp.ngt.rtm.render.RenderPass;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder;

/**
 * port (perf, user decision 2026-12-01, "A1 + A3" of the many-trains work): the body of a vehicle (one
 * {@code ModelObject#renderWithTexture} call: every material of one RenderPass, i.e. the pack's render script once per
 * material) is drawn from a record of what it drew instead of running the script when that gives the same picture:
 * <ul>
 *   <li>A3: a record made earlier in the same frame by the other pass of an Iris shader pack (shadow map / main view)
 *       for the same vehicle and RenderPass: the same vehicle state, the same frame - the script would draw the same;</li>
 *   <li>A1: a "stable" record - the last runs of the script for this vehicle and RenderPass drew exactly the same
 *       ({@link LegacyDrawRecorder#sameOutput}) {@link #STABLE} times in a row, nothing the script reads from the
 *       vehicle changed since ({@link #signature}: model set, DataMap version - the train states live there -, door /
 *       pantograph / seat / rollsign / wheel animation values, speed, passengers, colour, control power, the aimed
 *       ActionParts outline), the vehicle is
 *       not moving, and the last run is less than the body's recheck interval old ({@link #recheckMs}, doubled after
 *       every recheck that drew the same again, up to {@link #maxRecheckMs}; back to {@link #recheckMs} when it differed).
 *       Then the script runs again (and is compared
 *       again). Scripts animated by time (clocks, wipers, blinking) draw differently between runs and keep running
 *       every frame; so do calls that change a DataMap value (DataMap#changedWhileCapturing) or cannot be recorded at
 *       all (raw GL, glBegin geometry, nested sections ... see LegacyDrawRecorder).</li>
 * </ul>
 * The approved difference from 1.12: while a body is replayed its script is not called, so state the script keeps
 * for itself (renderer.setData, script globals) is updated only when it runs (at least every {@link #maxRecheckMs}).
 * A record is replayed through the same LegacyGL draw path (fast path / batching); the camera-dependent lightmap
 * gradient / point lights are the ones the renderer set for this frame. The NORMAL pass of a model with ActionParts
 * is never recorded: it runs their picking pass (camera, mouse, the script's click / drag handlers). Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class VehicleRenderCache {
    private VehicleRenderCache() {
    }

    /** RenderPerf / rtm.cfg switch */
    public static boolean enabled = !"false".equals(System.getProperty("rtm.perf.trainreplay"));
    /** a stable record is checked against a new run at least this often (ms) */
    public static int recheckMs = Integer.getInteger("rtm.perf.trainreplay.recheck", 1000);
    /** the longest recheck interval of a body whose rechecks keep drawing the same (ms; user decision 2026-12-01) */
    public static int maxRecheckMs = Integer.getInteger("rtm.perf.trainreplay.maxrecheck", 8000);
    /** identical runs in a row before a record is replayed */
    private static final int STABLE = 2;

    /** rendered frames (GameRenderer#render) */
    public static long frame;

    /** statistics: runs by reason - 0 off / not applicable, 1 no record, 2 changed, 3 unstable, 4 recheck, 5 replay refused, 6 moving */
    public static final long[] RUNS = new long[7];
    public static long REPLAYS, SHARED, RECORD_FAILS, SIDE_EFFECTS;

    private static final class Entry {
        LegacyDrawRecorder.Record rec;
        long sig;
        int stable;
        long lastRun;
        /** the current recheck interval (ns): recheckMs, doubled per identical recheck up to maxRecheckMs */
        long interval;
        /** the run being made is a recheck of a stable record */
        boolean rechecking;
        long recFrame = -1L;
        boolean recShadow;
        /** runs in a row that drew differently from the run before / could not be recorded */
        int unstableStreak, failStreak;
        /** not captured (run plainly) until then: a body that keeps changing (animated) or cannot be recorded */
        long noCaptureUntil = Long.MIN_VALUE;
    }

    /** a body changing this many runs in a row is not captured for {@link #BACKOFF_NANOS} (its immediate geometry would be cached anew every run) */
    private static final int UNSTABLE_LIMIT = 4;
    private static final long BACKOFF_NANOS = 5_000_000_000L;

    private static final class Holder {
        final Entry[] entries = new Entry[RenderPass.values().length];
    }

    /**
     * draws the body of {@code vehicle} for {@code pass}: {@code body} runs the model's renderWithTexture (the pack
     * script); see the class comment
     */
    public static void render(EntityVehicleBase vehicle, PartsRenderer<?, ?> renderer, RenderPass pass, Runnable body) {
        if (!enabled || vehicle == null) {
            body.run();
            return;
        }
        if (pass == RenderPass.NORMAL && renderer != null && renderer.hasActionParts()) {
            // the NORMAL pass of a model with ActionParts runs their picking pass first (PartsRenderer#render): it reads
            // the camera and the mouse and calls the script's onRightClick / onRightDrag, so it must run every frame. A
            // record made while picking was skipped (a screen open) replayed the body without it: after the screen closed,
            // no part could be aimed at / dragged until the next recheck (up to maxRecheckMs)
            RUNS[0]++;
            body.run();
            return;
        }
        Holder h = vehicle.renderCache instanceof Holder k ? k : null;
        if (h == null) vehicle.renderCache = h = new Holder();
        int idx = pass.ordinal();
        Entry e = h.entries[idx];
        if (e == null) h.entries[idx] = e = new Entry();
        boolean shadow = IrisCompat.loaded() && IrisCompat.isShadowPass();
        long sig = signature(vehicle, renderer);
        long now = System.nanoTime();
        boolean moving = isMoving(vehicle);
        if (e.rec != null && e.sig == sig) {
            // A3: the other pass of this frame ran it
            if (e.recFrame == frame && e.recShadow != shadow) {
                if (LegacyDrawRecorder.replay(e.rec, 0.0D, 0.0D, 0.0D)) {
                    SHARED++;
                    return;
                }
                RUNS[5]++;
            } else if (!moving && e.stable >= STABLE && now - e.lastRun < Math.max(e.interval, recheckMs * 1_000_000L)) {
                // A1: stable
                if (LegacyDrawRecorder.replay(e.rec, 0.0D, 0.0D, 0.0D)) {
                    REPLAYS++;
                    return;
                }
                RUNS[5]++;
            } else {
                RUNS[moving ? 6 : e.stable < STABLE ? 3 : 4]++;
                e.rechecking = !moving && e.stable >= STABLE;
            }
        } else {
            RUNS[e.rec == null ? 1 : 2]++;
        }
        // moving: only the other pass of this frame could use a record (shader pack)
        if (now < e.noCaptureUntil || (moving && !(IrisCompat.loaded() && IrisCompat.isShaderPackInUse()))) {
            RUNS[0]++;
            LegacyDrawRecorder.supersede(e.rec, null, false, 1);
            e.rec = null;
            e.rechecking = false;
            e.stable = 0;
            body.run();
            return;
        }
        boolean capture = LegacyDrawRecorder.begin(0.0D, 0.0D, 0.0D, true);
        boolean wasCapturing = DataMap.capturing, wasChanged = DataMap.changedWhileCapturing;
        DataMap.capturing = capture;
        DataMap.changedWhileCapturing = false;
        boolean ok = false;
        LegacyDrawRecorder.Record r = null;
        boolean sideEffect;
        try {
            body.run();
            ok = true;
        } finally {
            sideEffect = DataMap.changedWhileCapturing;
            DataMap.capturing = wasCapturing;
            DataMap.changedWhileCapturing = wasChanged;
            if (capture) r = LegacyDrawRecorder.end(ok);
        }
        if (r == null) {
            RECORD_FAILS++;
            LegacyDrawRecorder.supersede(e.rec, null, false, 1);
            e.rec = null;
            e.stable = 0;
            if (++e.failStreak >= 3) {
                e.failStreak = 0;
                e.noCaptureUntil = now + 2 * BACKOFF_NANOS;
            }
        } else {
            e.failStreak = 0;
            if (sideEffect) SIDE_EFFECTS++;
            // a call that changed a DataMap value is shared within the frame only (it ran this frame), never stable
            boolean sameOut = !sideEffect && e.rec != null && LegacyDrawRecorder.sameOutput(e.rec, r);
            e.stable = sameOut && e.sig == sig ? e.stable + 1 : 0;
            // adaptive recheck: a recheck that drew the same again waits twice as long next time
            long base = recheckMs * 1_000_000L;
            if (!(sameOut && e.sig == sig)) e.interval = base;
            else if (e.rechecking) e.interval = Math.min(Math.max(e.interval, base) * 2, Math.max(base, maxRecheckMs * 1_000_000L));
            // a standing body that keeps drawing something else / writing DataMap values (its own writes also change
            // the signature) is not captured for a while: no record of it could be replayed, capturing only costs.
            // Moving vehicles change anyway; under a shader pack their records still serve the other pass (A3)
            if (sameOut) {
                e.unstableStreak = 0;
            } else if (!moving && (sideEffect || e.rec != null) && ++e.unstableStreak >= UNSTABLE_LIMIT) {
                e.unstableStreak = 0;
                e.noCaptureUntil = now + BACKOFF_NANOS;
            }
            LegacyDrawRecorder.supersede(e.rec, r, sameOut, 1);
            e.rec = r;
        }
        e.sig = sig;
        e.lastRun = now;
        e.rechecking = false;
        e.recFrame = frame;
        e.recShadow = shadow;
    }

    private static boolean isMoving(EntityVehicleBase v) {
        if (v instanceof EntityTrainBase t && t.getSpeed() != 0.0F) return true;
        // an animation in progress (door, pantograph ...): drawn between ticks (AnimSmoothing), different every frame
        if (v.isAnimating()) return true;
        return v.getX() != v.xOld || v.getY() != v.yOld || v.getZ() != v.zOld || v.getYRot() != v.yRotO || v.getXRot() != v.xRotO
                || v.rotationRoll != v.prevRotationRoll;
    }

    /** what the body script may read from the vehicle, hashed */
    private static long signature(EntityVehicleBase v, PartsRenderer<?, ?> renderer) {
        long h = System.identityHashCode(v.getResourceState().getResourceSet());
        DataMap dm = v.getResourceState().getDataMap();
        h = h * 31 + System.identityHashCode(dm);
        h = h * 31 + dm.version;
        h = h * 31 + v.getResourceState().color;
        h = h * 31 + v.seatRotation;
        h = h * 31 + v.rollsignAnimation;
        h = h * 31 + v.rollsignV;
        h = h * 31 + v.doorMoveL;
        h = h * 31 + v.doorMoveR;
        h = h * 31 + v.pantograph_F;
        h = h * 31 + v.pantograph_B;
        h = h * 31 + Float.floatToRawIntBits(v.pantographSmooth[0]);
        h = h * 31 + Float.floatToRawIntBits(v.pantographSmooth[1]);
        h = h * 31 + Float.floatToRawIntBits(v.wheelRotationR);
        h = h * 31 + Float.floatToRawIntBits(v.wheelRotationL);
        // (the light states read through the control power: getVehicleState)
        h = h * 31 + v.getVehicleState(jp.ngt.rtm.entity.train.util.TrainState.TrainStateType.Light);
        h = h * 31 + v.getVehicleState(jp.ngt.rtm.entity.train.util.TrainState.TrainStateType.InteriorLight);
        h = h * 31 + System.identityHashCode(v.getFirstPassenger());
        h = h * 31 + v.getPassengers().size();
        if (v instanceof EntityTrainBase t) h = h * 31 + Float.floatToRawIntBits(t.getSpeed());
        // the outline ActionParts draw on the aimed part (LIGHT pass, white / orange while the right button is held)
        if (renderer != null && renderer.hasActionParts()) h = h * 31 + renderer.outlineState();
        return h;
    }

    /** statistics since {@link #resetStats}, per frame */
    public static String stats(double frames) {
        double n = Math.max(1.0D, frames);
        StringBuilder sb = new StringBuilder("runs(off/first/changed/unstable/recheck/refused/moving)=");
        for (int i = 0; i < RUNS.length; ++i) sb.append(i == 0 ? "" : "/").append(String.format(java.util.Locale.ROOT, "%.1f", RUNS[i] / n));
        sb.append(String.format(java.util.Locale.ROOT, " replays=%.1f shared=%.1f recordFails=%.1f sideEffects=%.1f fails=%s refused=%s",
                REPLAYS / n, SHARED / n, RECORD_FAILS / n, SIDE_EFFECTS / n,
                java.util.Arrays.toString(LegacyDrawRecorder.FAILS), java.util.Arrays.toString(LegacyDrawRecorder.REFUSED)));
        return sb.toString();
    }

    public static void resetStats() {
        java.util.Arrays.fill(RUNS, 0L);
        REPLAYS = SHARED = RECORD_FAILS = SIDE_EFFECTS = 0L;
    }
}
