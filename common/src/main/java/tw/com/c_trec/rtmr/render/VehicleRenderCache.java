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
 *       pantograph / seat / rollsign animation values, speed, passengers, colour, control power, the aimed
 *       ActionParts outline), no animation is in progress
 *       (a vehicle that moves is replayed with the transform of the frame - its body drew the same relative to it -, P3
 *       of the retained renderer, and rechecked every {@link #recheckMs}), and the last run is less than the body's recheck interval old ({@link #recheckMs}, doubled after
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
    /** -Drtm.perf.trainreplay.input=false: bodies reading the mouse / keyboard are replayed like the others (dev comparison) */
    private static final boolean INPUT_RUNS = !"false".equals(System.getProperty("rtm.perf.trainreplay.input"));
    /** identical runs in a row before a record is replayed */
    private static final int STABLE = 2;

    /** rendered frames (GameRenderer#render) */
    public static long frame;

    /**
     * statistics: runs by reason - 0 off / not applicable, 1 no record, 2 changed, 3 unstable, 4 recheck, 5 replay refused,
     * 6 animating, 7 reads input, 8 the layers of render pass 0 run together (Holder)
     */
    public static final long[] RUNS = new long[9];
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
        /** the last recorded run read the wheel rotation (LegacyDrawRecorder.Record#readsWheels); kept while it runs plainly */
        boolean readsWheels;
        /** GLHelper's light gradient left suspended by the run {@link #rec} was made from (put back after its replays) */
        boolean gradOut;
        /**
         * a recorded run read the mouse / keyboard (LegacyDrawRecorder.Record#readsInput): the script does its own clicking
         * (ND5-0072: hood doors, start buttons, cab windows), so it runs every frame as in 1.12 while the model is
         * {@link #inputRenderer}
         */
        boolean readsInput;
        Object inputRenderer;
        /** a run outside the shadow pass was recorded; until then the main view takes no record (it may read input the shadow pass skips) */
        boolean mainRun;
    }

    /** a body changing this many runs in a row is not captured for {@link #BACKOFF_NANOS} (its immediate geometry would be cached anew every run) */
    private static final int UNSTABLE_LIMIT = 4;
    private static final long BACKOFF_NANOS = 5_000_000_000L;

    private static final class Holder {
        /** per RenderPass, light gradient off / on (see {@link #render}) */
        final Entry[] entries = new Entry[RenderPass.values().length * 2];
        /**
         * The layers of render pass 0 (RenderPass NORMAL, LIGHT, LIGHT_FRONT, LIGHT_BACK) draw the same faces: a Light
         * material is drawn with its texture in NORMAL and with its light texture over it in a LIGHT pass, and the later
         * layer shows because its depth is equal (GL_LEQUAL). Run in one frame the layers get bit-equal modelviews. A
         * replayed record gets its modelviews from its own start matrix under another camera / vehicle pose: next to a
         * layer run in that frame, or to a record of another frame replayed, they differ in the last bits and the layers
         * z-fight (CRH1A light strips and lamps, 2026-12-06). So the layers are one group: in each frame and view (Iris
         * shadow pass / main) either all of them replay records made in one frame and view, or all of them run
         * ({@link #replays}, decided by the first layer drawn), and the group is rechecked as one ({@link #lastRun},
         * {@link #interval}). TRANSPARENT (pass 1) draws the texels the NORMAL alpha test leaves out (alpha &lt; 1 vs
         * = 1), no fight: it keeps its own timing.
         */
        long lastRun, interval;
        /** the frame the group interval was last set (the first layer run of a frame sets it, a later one may reset it) */
        long intervalFrame = -1L;
        /**
         * per RenderPass: the last frame the layer ran for a reason of its own (no record / a changed or unstable one,
         * animating, reading input, ActionParts picking, not captured, a refused replay); it is expected to run again
         */
        final long[] ownRun = new long[RenderPass.values().length];
        /** per RenderPass: the last frame it was drawn, with the light gradient off (0) / on (1) */
        final long[] drawn = new long[RenderPass.values().length];
        final int[] gradient = new int[RenderPass.values().length];
        /** the frame / view {@link #replay} was decided for; whether the layers replay then; whether a recheck is due */
        long decidedFrame = -1L;
        boolean decidedShadow, replay, recheckDue;

        {
            java.util.Arrays.fill(this.ownRun, -2L);
            java.util.Arrays.fill(this.drawn, -2L);
        }

        /**
         * whether the layers of render pass 0 replay in this frame and view ({@code pass} drawn now, with the light
         * gradient {@code g}): decided by the first of them drawn, from what the others did last - a layer that runs
         * anyway makes all of them run
         */
        boolean replays(EntityVehicleBase v, RenderPass pass, int g, boolean shadow, long now, boolean moving) {
            if (this.decidedFrame != frame || this.decidedShadow != shadow) {
                this.decidedFrame = frame;
                this.decidedShadow = shadow;
                this.replay = this.decide(v, pass, g, shadow, now, moving);
            }
            this.drawn[pass.ordinal()] = frame;
            this.gradient[pass.ordinal()] = g;
            return this.replay;
        }

        private boolean decide(EntityVehicleBase v, RenderPass pass, int g, boolean shadow, long now, boolean moving) {
            this.recheckDue = false;
            int d = pass.ordinal();
            // the light gradient is on or off for the vehicle in a frame: a layer drawn with it as the first one is now
            // is drawn with its state of now (the records of that state are replayed)
            boolean flip = this.drawn[d] >= 0L && this.gradient[d] != g;
            long recFrame = 0L;
            boolean recShadow = false, first = true, stable = true;
            for (RenderPass p : PASSES) {
                if (!grouped(p)) continue;
                int i = p.ordinal();
                if (this.ownRun[i] >= frame - 1L) return false;
                int pg;
                if (i == d) {
                    pg = g;
                } else if (this.drawn[i] >= frame - 1L) {
                    pg = flip && this.gradient[i] == this.gradient[d] ? g : this.gradient[i];
                } else {
                    continue; // (not drawn lately: lights off)
                }
                Entry o = this.entries[i * 2 + pg];
                if (o == null || o.rec == null) return false;
                if (first) {
                    recFrame = o.recFrame;
                    recShadow = o.recShadow;
                    first = false;
                } else if (o.recFrame != recFrame || o.recShadow != recShadow) {
                    return false;
                }
                if (o.stable < STABLE || v.isBodyAnimating() || (v.isWheelTurning() && o.readsWheels)) stable = false;
            }
            // A3: the other view of this frame ran them
            if (recFrame == frame && recShadow != shadow) return true;
            this.recheckDue = now - this.lastRun >= (moving ? recheckMs * 1_000_000L : Math.max(this.interval, recheckMs * 1_000_000L));
            return stable && !this.recheckDue;
        }
    }

    private static final RenderPass[] PASSES = RenderPass.values();

    private static boolean grouped(RenderPass pass) {
        return pass == RenderPass.NORMAL || pass == RenderPass.LIGHT || pass == RenderPass.LIGHT_FRONT || pass == RenderPass.LIGHT_BACK;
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
            Holder a = holder(vehicle);
            a.ownRun[pass.ordinal()] = frame;
            a.lastRun = System.nanoTime();
            return;
        }
        Holder h = holder(vehicle);
        boolean grouped = grouped(pass);
        // a vehicle whose light differs along it is drawn with a light gradient (RenderVehicleBase): a record of each,
        // so one that moves over a place where it starts or ends (a rail core) is replayed from either - the call draws
        // differently with it (a script that sets full brightness and turns the lighting back on gets the gradient back)
        int idx = pass.ordinal() * 2 + (tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.lightmapTexGenOn() ? 1 : 0);
        Entry e = h.entries[idx];
        if (e == null) h.entries[idx] = e = new Entry();
        boolean shadow = IrisCompat.loaded() && IrisCompat.isShadowPass();
        // a body whose script reads the mouse / keyboard in its render function runs every frame (a replay would not see the click)
        if (INPUT_RUNS && e.readsInput && e.inputRenderer == renderer) {
            RUNS[7]++;
            if (e.rec != null) {
                LegacyDrawRecorder.supersede(e.rec, null, false, 1);
                e.rec = null;
                e.stable = 0;
            }
            body.run();
            if (grouped) {
                h.ownRun[pass.ordinal()] = frame;
                h.lastRun = System.nanoTime();
            }
            return;
        }
        // (the light gradient state of GLHelper: whether the call's setLightmapMaxBrightness / enableLighting turn it off / on)
        long sig = signature(vehicle, renderer) * 31 + jp.ngt.ngtlib.renderer.GLHelper.lightGradientState();
        long now = System.nanoTime();
        // P3 (retained renderer, user decision 2026-12-05): a vehicle that moves (position, yaw, pitch, roll) is replayed as
        // well when its body draws the same relative to where the renderer put it (LegacyDrawRecorder#sameOutput compares
        // the draws relative to the start of the record); the replay takes the transform of this frame. Only an animation
        // in progress (doors, pantographs: different every frame) still runs every frame; turning wheels only for a body
        // whose last recorded run read them (Record#readsWheels: rods, wheels drawn with the body), the others draw the same
        boolean moving = isMoving(vehicle);
        // the layers of render pass 0 replay or run together (see Holder)
        boolean inGroup = !grouped || h.replays(vehicle, pass, idx & 1, shadow, now, moving);
        boolean animating = vehicle.isBodyAnimating() || (vehicle.isWheelTurning() && e.readsWheels);
        // (a run below is for a reason of this layer's own, not a recheck / the group's: Holder#ownRun)
        boolean own = true;
        if ((shadow || e.mainRun) && e.rec != null && e.sig == sig) {
            // A3: the other pass of this frame ran it
            if (e.recFrame == frame && e.recShadow != shadow && inGroup) {
                if (LegacyDrawRecorder.replay(e.rec, 0.0D, 0.0D, 0.0D)) {
                    SHARED++;
                    jp.ngt.ngtlib.renderer.GLHelper.setLightGradientSuspended(e.gradOut);
                    return;
                }
                RUNS[5]++;
            } else if (!animating && e.stable >= STABLE && inGroup
                    && (grouped || now - e.lastRun < (moving ? recheckMs * 1_000_000L : Math.max(e.interval, recheckMs * 1_000_000L)))) {
                // A1: stable (the layers of render pass 0: the group was rechecked by Holder#decide)
                int v = VERIFY ? verify(e, body) : 0;
                if (LegacyDrawRecorder.replay(e.rec, 0.0D, 0.0D, 0.0D)) {
                    REPLAYS++;
                    jp.ngt.ngtlib.renderer.GLHelper.setLightGradientSuspended(e.gradOut);
                    if (v != 0) { // (counted for replays made only)
                        VERIFIED[moving ? 1 : 0]++;
                        if (v == 2) VERIFY_DIFFS[moving ? 1 : 0]++;
                    }
                    return;
                }
                RUNS[5]++;
            } else {
                boolean recheck = grouped ? h.recheckDue : inGroup;
                RUNS[animating ? 6 : e.stable < STABLE ? 3 : recheck ? 4 : 8]++;
                e.rechecking = !animating && e.stable >= STABLE && recheck;
                own = animating || e.stable < STABLE;
            }
        } else {
            RUNS[e.rec == null ? 1 : 2]++;
        }
        if (grouped && (own || now < e.noCaptureUntil)) h.ownRun[pass.ordinal()] = frame;
        // animating: only the other pass of this frame could use a record (shader pack)
        if (now < e.noCaptureUntil || (animating && !(IrisCompat.loaded() && IrisCompat.isShaderPackInUse()))) {
            RUNS[0]++;
            LegacyDrawRecorder.supersede(e.rec, null, false, 1);
            e.rec = null;
            e.rechecking = false;
            e.stable = 0;
            body.run();
            if (grouped) {
                h.lastRun = now;
                h.intervalFrame = frame;
                h.interval = recheckMs * 1_000_000L;
            }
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
            e.readsWheels = r.readsWheels;
            if (!shadow) e.mainRun = true;
            if (r.readsInput) {
                e.readsInput = true;
                e.inputRenderer = renderer;
            }
            e.gradOut = (jp.ngt.ngtlib.renderer.GLHelper.lightGradientState() & 2) != 0;
            // a call that changed a DataMap value is shared within the frame only (it ran this frame), never stable
            boolean sameOut = !sideEffect && e.rec != null && LegacyDrawRecorder.sameOutput(e.rec, r);
            e.stable = sameOut && e.sig == sig ? e.stable + 1 : 0;
            // adaptive recheck: a recheck that drew the same again waits twice as long next time
            long base = recheckMs * 1_000_000L;
            // (moving: rechecked every recheckMs, what it passes by may change what it draws)
            if (!(sameOut && e.sig == sig) || moving) e.interval = base;
            else if (e.rechecking) e.interval = Math.min(Math.max(e.interval, base) * 2, Math.max(base, maxRecheckMs * 1_000_000L));
            if (grouped) {
                // the group's interval: set by the first layer run of the frame (doubled by a recheck that drew the same
                // again), back to the base by any layer of the frame that drew something else
                if (h.intervalFrame != frame) {
                    h.intervalFrame = frame;
                    if (!(sameOut && e.sig == sig) || moving) h.interval = base;
                    else if (e.rechecking) h.interval = Math.min(Math.max(h.interval, base) * 2, Math.max(base, maxRecheckMs * 1_000_000L));
                } else if (!(sameOut && e.sig == sig) || moving) {
                    h.interval = base;
                }
            }
            // a standing body that keeps drawing something else / writing DataMap values (its own writes also change
            // the signature) is not captured for a while: no record of it could be replayed, capturing only costs - a
            // moving body that draws its wheels turning, say. Animations change anyway; under a shader pack their records
            // still serve the other pass (A3)
            if (sameOut) {
                e.unstableStreak = 0;
            } else if (!animating && (sideEffect || e.rec != null) && ++e.unstableStreak >= UNSTABLE_LIMIT) {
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
        if (grouped) h.lastRun = now;
    }

    private static Holder holder(EntityVehicleBase vehicle) {
        Holder h = vehicle.renderCache instanceof Holder k ? k : null;
        if (h == null) vehicle.renderCache = h = new Holder();
        return h;
    }

    /**
     * dev check (-Drtm.perf.trainreplay.verify=true, benches only): every replay of a stable record also runs the script
     * recorded only (nothing drawn) and compares what it would draw with the record - {@link #VERIFY_DIFFS} replays that
     * showed something else than a run would have ({@code [0]} standing, {@code [1]} moving), of {@link #VERIFIED}
     */
    public static final boolean VERIFY = Boolean.getBoolean("rtm.perf.trainreplay.verify");
    public static final long[] VERIFIED = new long[2], VERIFY_DIFFS = new long[2];

    /** 0 = not checked, 1 = a run would draw the same, 2 = something else */
    private static int verify(Entry e, Runnable body) {
        // the dry run changes the legacy state as the call does (normal, colour, gradient ...): put back, the replay and
        // the calls after it see what they would without the check
        Object[] live = LegacyDrawRecorder.saveLive();
        int grad = jp.ngt.ngtlib.renderer.GLHelper.lightGradientState();
        try {
            return verifyRun(e, body);
        } finally {
            LegacyDrawRecorder.restoreLive(live);
            jp.ngt.ngtlib.renderer.GLHelper.setLightGradientSuspended((grad & 2) != 0);
        }
    }

    private static int verifyRun(Entry e, Runnable body) {
        if (!LegacyDrawRecorder.begin(0.0D, 0.0D, 0.0D, true)) return 0;
        int v = 0;
        boolean ok = false;
        LegacyDrawRecorder.dry = true;
        try {
            body.run();
            ok = true;
        } finally {
            LegacyDrawRecorder.dry = false;
            LegacyDrawRecorder.Record r = LegacyDrawRecorder.end(ok);
            if (r != null) {
                v = LegacyDrawRecorder.sameOutput(e.rec, r) ? 1 : 2;
                LegacyDrawRecorder.supersede(r, null, false, 1);
            }
        }
        return v;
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
        // (not the wheel rotation: it turns every frame while moving - a body that draws it draws differently every run and
        // is never stable; standing it does not change, and starting changes the speed below)
        // (the light states read through the control power: getVehicleState)
        h = h * 31 + v.getVehicleState(jp.ngt.rtm.entity.train.util.TrainState.TrainStateType.Light);
        h = h * 31 + v.getVehicleState(jp.ngt.rtm.entity.train.util.TrainState.TrainStateType.InteriorLight);
        h = h * 31 + System.identityHashCode(v.getFirstPassenger());
        h = h * 31 + v.getPassengers().size();
        if (v instanceof EntityTrainBase t) {
            h = h * 31 + Float.floatToRawIntBits(t.getSpeed());
            // the public fields cab scripts read for the gauges / lamps (brake cylinder and air needles, ATS, compressor
            // lamp): a brake releasing after the start turns the needles for some seconds; and whether a car is coupled
            // in front / behind (head / tail lights, motorman drawn on the free end only)
            h = h * 31 + t.brakeCount;
            h = h * 31 + t.brakeAirCount;
            h = h * 31 + t.atsCount;
            h = h * 31 + (t.complessorActive ? 1 : 0) + (t.onRail ? 2 : 0);
            h = h * 31 + System.identityHashCode(t.getConnectedTrain(0));
            h = h * 31 + System.identityHashCode(t.getConnectedTrain(1));
        } else if (v instanceof jp.ngt.rtm.entity.vehicle.EntityVehicle c) {
            h = h * 31 + Float.floatToRawIntBits(c.vibration);
        }
        // the outline ActionParts draw on the aimed part (LIGHT pass, white / orange while the right button is held)
        if (renderer != null && renderer.hasActionParts()) h = h * 31 + renderer.outlineState();
        return h;
    }

    /** statistics since {@link #resetStats}, per frame */
    public static String stats(double frames) {
        double n = Math.max(1.0D, frames);
        StringBuilder sb = new StringBuilder("runs(off/first/changed/unstable/recheck/refused/animating/input/group)=");
        for (int i = 0; i < RUNS.length; ++i) sb.append(i == 0 ? "" : "/").append(String.format(java.util.Locale.ROOT, "%.1f", RUNS[i] / n));
        sb.append(String.format(java.util.Locale.ROOT, " replays=%.1f shared=%.1f recordFails=%.1f sideEffects=%.1f fails=%s refused=%s",
                REPLAYS / n, SHARED / n, RECORD_FAILS / n, SIDE_EFFECTS / n,
                java.util.Arrays.toString(LegacyDrawRecorder.FAILS), java.util.Arrays.toString(LegacyDrawRecorder.REFUSED)));
        if (VERIFY) sb.append(String.format(java.util.Locale.ROOT, " verify(standing/moving) differ %d/%d of %d/%d", VERIFY_DIFFS[0], VERIFY_DIFFS[1], VERIFIED[0], VERIFIED[1]));
        return sb.toString();
    }

    public static void resetStats() {
        java.util.Arrays.fill(RUNS, 0L);
        REPLAYS = SHARED = RECORD_FAILS = SIDE_EFFECTS = 0L;
        java.util.Arrays.fill(VERIFIED, 0L);
        java.util.Arrays.fill(VERIFY_DIFFS, 0L);
    }
}
