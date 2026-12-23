package tw.com.c_trec.rtmr.render;

import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.vehicle.EntityVehicle;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.modelpack.state.DataMap;
import jp.ngt.rtm.render.PartsRenderer;
import jp.ngt.rtm.render.RenderPass;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;

import java.util.Arrays;

/**
 * the body of a vehicle (one
 * {@code ModelObject#renderWithTexture} call: every material of one RenderPass, i.e. the pack's render script once per
 * material) is drawn from a record of what it drew instead of running the script when that gives the same picture:
 * <ul>
 *   <li>a record made earlier in the same frame by the other pass of an Iris shader pack (shadow map / main view)
 *       for the same vehicle and RenderPass: the same vehicle state, the same frame - the script would draw the same;</li>
 *   <li>a "stable" record - the last runs of the script for this vehicle and RenderPass drew exactly the same
 *       ({@link LegacyDrawRecorder#sameOutput}) {@link #STABLE} times in a row, nothing the script reads from the
 *       vehicle changed since ({@link #signature}: model set, DataMap version - the train states live there -, door /
 *       pantograph / seat / rollsign animation values, speed, passengers, colour, control power, the aimed
 *       ActionParts outline; the tick counter for a body drawn by it, EntityPartsRenderer#getTick: its record holds for
 *       the tick it was made in, and the run of the next tick makes the next one), no animation is in progress
 *       (a vehicle that moves is replayed with the transform of the frame - its body drew the same relative to it -
 *       and rechecked every {@link #recheckMs}), and the last run is less than the body's recheck interval old ({@link #recheckMs}, doubled after
 *       every recheck that drew the same again, up to {@link #maxRecheckMs}; back to {@link #recheckMs} when it differed).
 *       Then the script runs again (and is compared
 *       again). Scripts animated by time (clocks, wipers, blinking) draw differently between runs and keep running
 *       every frame; so do calls that change a DataMap value (DataMap#changedWhileCapturing) or cannot be recorded at
 *       all (raw GL, glBegin geometry, nested sections ... see LegacyDrawRecorder).</li>
 * </ul>
 * Difference from 1.12: while a body is replayed its script is not called, so state the script keeps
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
    /** the longest recheck interval of a body whose rechecks keep drawing the same (ms) */
    public static int maxRecheckMs = Integer.getInteger("rtm.perf.trainreplay.maxrecheck", 8000);
    /** -Drtm.perf.trainreplay.input=false: bodies reading the mouse / keyboard are replayed like the others (dev comparison) */
    private static final boolean INPUT_RUNS = !"false".equals(System.getProperty("rtm.perf.trainreplay.input"));
    /** identical runs in a row before a record is replayed */
    private static final int STABLE = 2;

    /** rendered frames (GameRenderer#render) */
    public static long frame;

    /** why the body ran instead of a replay: the indices of {@link #RUNS} */
    private static final int RAN_OFF = 0, RAN_NO_RECORD = 1, RAN_CHANGED = 2, RAN_UNSTABLE = 3, RAN_RECHECK = 4, RAN_REFUSED = 5,
            RAN_ANIMATING = 6, RAN_INPUT = 7, RAN_GROUP = 8;
    /**
     * statistics: runs by reason ({@link #RAN_OFF} off / not applicable, no record, changed, unstable, recheck, replay
     * refused, animating, reads input, {@link #RAN_GROUP} the layers of render pass 0 run together (Holder))
     */
    public static final long[] RUNS = new long[RAN_GROUP + 1];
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
        /** the last recorded run read the tick counter (LegacyDrawRecorder.Record#readsTick): the tick is in {@link #sig} */
        boolean readsTick;
        /** {@link #sig} without the tick, and the tick of the vehicle when {@link #rec} was made */
        long sigBase;
        int recTick;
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
         * z-fight. So the layers are one group: in each frame and view (Iris
         * shadow pass / main) either all of them replay records made in one frame and view, or all of them run
         * ({@link #replays}, decided by the first layer drawn), and the group is rechecked as one ({@link #lastRun},
         * {@link #interval}). TRANSPARENT (pass 1) draws the texels the NORMAL alpha test leaves out (alpha &lt; 1 vs
         * = 1): no fight with NORMAL, it keeps its own timing - unless the model has light textures
         * ({@link #transparentGrouped}): a LIGHT layer drawn before it on the same faces wrote their depth, and the
         * transparent texels over it are lost in places when the two are drawn by different computations.
         */
        long lastRun, interval;
        /** TRANSPARENT is a layer of the group: the model draws light textures (ModelObject#light) */
        boolean transparentGrouped;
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
        /**
         * a layer of render pass 0 read the tick counter: the tick is in the signature of all of them, so they all run in
         * the frame a new tick starts (one of them run and the others replayed would z-fight, see above)
         */
        boolean readsTick;

        {
            Arrays.fill(this.ownRun, -2L);
            Arrays.fill(this.drawn, -2L);
        }

        /**
         * whether the layers of render pass 0 replay in this frame and view ({@code pass} drawn now, with the light
         * gradient {@code lightGradient}): decided by the first of them drawn, from what the others did last - a layer
         * that runs anyway makes all of them run
         */
        boolean replays(EntityVehicleBase vehicle, RenderPass pass, int lightGradient, boolean shadow, long now, boolean moving) {
            if (this.decidedFrame != frame || this.decidedShadow != shadow) {
                this.decidedFrame = frame;
                this.decidedShadow = shadow;
                this.replay = this.decide(vehicle, pass, lightGradient, shadow, now, moving);
            }
            this.drawn[pass.ordinal()] = frame;
            this.gradient[pass.ordinal()] = lightGradient;
            return this.replay;
        }

        private boolean decide(EntityVehicleBase vehicle, RenderPass pass, int lightGradient, boolean shadow, long now, boolean moving) {
            this.recheckDue = false;
            int drawnNow = pass.ordinal();
            // the light gradient is on or off for the vehicle in a frame: a layer drawn with it as the first one is now
            // is drawn with its state of now (the records of that state are replayed)
            boolean flip = this.drawn[drawnNow] >= 0L && this.gradient[drawnNow] != lightGradient;
            long recFrame = 0L;
            boolean recShadow = false, first = true, stable = true;
            for (RenderPass layer : PASSES) {
                if (!this.inGroup(layer)) continue;
                int i = layer.ordinal();
                if (this.ownRun[i] >= frame - 1L) return false;
                int layerGradient;
                if (i == drawnNow) {
                    layerGradient = lightGradient;
                } else if (this.drawn[i] >= frame - 1L) {
                    layerGradient = flip && this.gradient[i] == this.gradient[drawnNow] ? lightGradient : this.gradient[i];
                } else {
                    continue; // (not drawn lately: lights off)
                }
                Entry other = this.entries[i * 2 + layerGradient];
                if (other == null || other.rec == null) return false;
                // a new tick: the layers drawn by the tick run (all of them, see #readsTick)
                if (this.readsTick && other.recTick != vehicle.tickCount) return false;
                if (first) {
                    recFrame = other.recFrame;
                    recShadow = other.recShadow;
                    first = false;
                } else if (other.recFrame != recFrame || other.recShadow != recShadow) {
                    return false;
                }
                if (other.stable < STABLE || vehicle.isBodyAnimating() || (vehicle.isWheelTurning() && other.readsWheels)) stable = false;
            }
            // the other view of this frame ran them
            if (recFrame == frame && recShadow != shadow) return true;
            this.recheckDue = now - this.lastRun >= (moving ? recheckMs * 1_000_000L : Math.max(this.interval, recheckMs * 1_000_000L));
            return stable && !this.recheckDue;
        }

        /** the layers drawn over the faces of another: NORMAL and the light passes, TRANSPARENT too over light textures */
        boolean inGroup(RenderPass pass) {
            return grouped(pass) || (pass == RenderPass.TRANSPARENT && this.transparentGrouped);
        }
    }

    private static final RenderPass[] PASSES = RenderPass.values();

    private static boolean grouped(RenderPass pass) {
        return pass == RenderPass.NORMAL || pass == RenderPass.LIGHT || pass == RenderPass.LIGHT_FRONT || pass == RenderPass.LIGHT_BACK;
    }

    /** {@link #tryReplay}: the record was replayed */
    private static final int REPLAYED = 0;
    /** {@link #tryReplay}: the body runs for a reason of this layer's own (Holder#ownRun) */
    private static final int RUN_OWN = 1;
    /** {@link #tryReplay}: the body runs for a recheck / for the group of the layers of render pass 0 */
    private static final int RUN_RECHECK = 2;

    /**
     * draws the body of {@code vehicle} for {@code pass}: {@code body} runs the model's renderWithTexture (the pack
     * script); see the class comment
     */
    public static void render(EntityVehicleBase vehicle, PartsRenderer<?, ?> renderer, RenderPass pass, Runnable body) {
        if (!enabled || vehicle == null || vehicle.rtmrPreview) { // RTMR: formation tool previews always run their scripts
            body.run();
            return;
        }
        if (pass == RenderPass.NORMAL && renderer != null && renderer.hasActionParts()) {
            runPicking(vehicle, pass, body);
            return;
        }
        Holder holder = holder(vehicle);
        if (pass == RenderPass.TRANSPARENT && renderer != null && renderer.modelObj != null && renderer.modelObj.light) holder.transparentGrouped = true;
        boolean grouped = holder.inGroup(pass);
        // a vehicle whose light differs along it is drawn with a light gradient (RenderVehicleBase): a record of each,
        // so one that moves over a place where it starts or ends (a rail core) is replayed from either - the call draws
        // differently with it (a script that sets full brightness and turns the lighting back on gets the gradient back)
        int idx = pass.ordinal() * 2 + (LegacyGL.lightmapTexGenOn() ? 1 : 0);
        Entry entry = holder.entries[idx];
        if (entry == null) holder.entries[idx] = entry = new Entry();
        boolean shadow = IrisCompat.loaded() && IrisCompat.isShadowPass();
        // a body whose script reads the mouse / keyboard in its render function runs every frame (a replay would not see the click)
        if (INPUT_RUNS && entry.readsInput && entry.inputRenderer == renderer) {
            runReadingInput(holder, entry, pass, grouped, body);
            return;
        }
        // (the light gradient state of GLHelper: whether the call's setLightmapMaxBrightness / enableLighting turn it off / on)
        long sigBase = signature(vehicle, renderer) * 31 + GLHelper.lightGradientState();
        // a body drawn by the tick counter (EntityPartsRenderer#getTick: a fan turning, wipers, a lamp blinking) draws the
        // same in all frames of a tick and differently in the next: a record holds for its own tick only. Otherwise, at
        // more frames than ticks, a few identical runs in one tick would make it stable and the replays would keep the
        // fan at one angle until the next recheck
        int tick = vehicle.tickCount;
        boolean readsTick = grouped ? holder.readsTick : entry.readsTick;
        long sig = readsTick ? sigBase * 31 + tick : sigBase;
        long now = System.nanoTime();
        // a vehicle that moves (position, yaw, pitch, roll) is replayed as
        // well when its body draws the same relative to where the renderer put it (LegacyDrawRecorder#sameOutput compares
        // the draws relative to the start of the record); the replay takes the transform of this frame. Only an animation
        // in progress (doors, pantographs: different every frame) still runs every frame; turning wheels only for a body
        // whose last recorded run read them (Record#readsWheels: rods, wheels drawn with the body), the others draw the same
        boolean moving = isMoving(vehicle);
        // the layers of render pass 0 replay or run together (see Holder)
        boolean inGroup = !grouped || holder.replays(vehicle, pass, idx & 1, shadow, now, moving);
        boolean animating = vehicle.isBodyAnimating() || (vehicle.isWheelTurning() && entry.readsWheels);
        int outcome = tryReplay(holder, entry, grouped, shadow, sig, now, moving, inGroup, animating);
        if (outcome == REPLAYED) return;
        // (a run below is for a reason of this layer's own, not a recheck / the group's: Holder#ownRun)
        boolean own = outcome == RUN_OWN;
        // only the tick changed for a stable record: the run makes the record of the new tick, replayed for the rest of it
        // (it is not a run of the layer's own: the layers of render pass 0 replay again from the next frame, see Holder);
        // the identical runs that made the record stable, and the rechecks, compare runs of one tick
        boolean tickRun = readsTick && entry.rec != null && entry.sigBase == sigBase && entry.recTick != tick && entry.stable >= STABLE
                && !animating && (shadow || entry.mainRun);
        if (tickRun) own = false;
        if (grouped && (own || now < entry.noCaptureUntil)) holder.ownRun[pass.ordinal()] = frame;
        // animating: only the other pass of this frame could use a record (shader pack)
        if (now < entry.noCaptureUntil || (animating && !(IrisCompat.loaded() && IrisCompat.isShaderPackInUse()))) {
            runUncaptured(holder, entry, grouped, now, body);
            return;
        }
        recordRun(renderer, holder, entry, grouped, shadow, sig, sigBase, tick, now, moving, animating, tickRun, body);
    }

    /**
     * the NORMAL pass of a model with ActionParts runs their picking pass first (PartsRenderer#render): it reads the
     * camera and the mouse and calls the script's onRightClick / onRightDrag, so it must run every frame. A record made
     * while picking was skipped (a screen open) replayed the body without it: after the screen closed, no part could be
     * aimed at / dragged until the next recheck (up to maxRecheckMs)
     */
    private static void runPicking(EntityVehicleBase vehicle, RenderPass pass, Runnable body) {
        RUNS[RAN_OFF]++;
        body.run();
        Holder holder = holder(vehicle);
        holder.ownRun[pass.ordinal()] = frame;
        holder.lastRun = System.nanoTime();
    }

    private static void runReadingInput(Holder holder, Entry entry, RenderPass pass, boolean grouped, Runnable body) {
        RUNS[RAN_INPUT]++;
        if (entry.rec != null) {
            LegacyDrawRecorder.supersede(entry.rec, null, false, 1);
            entry.rec = null;
            entry.stable = 0;
        }
        body.run();
        if (grouped) {
            holder.ownRun[pass.ordinal()] = frame;
            holder.lastRun = System.nanoTime();
        }
    }

    /**
     * replays the entry's record when the other view of this frame made it or it is stable and no recheck is due;
     * {@link #REPLAYED}, else why the body runs ({@link #RUN_OWN}, {@link #RUN_RECHECK})
     */
    private static int tryReplay(Holder holder, Entry entry, boolean grouped, boolean shadow, long sig, long now, boolean moving,
                                 boolean inGroup, boolean animating) {
        if (!((shadow || entry.mainRun) && entry.rec != null && entry.sig == sig)) {
            RUNS[entry.rec == null ? RAN_NO_RECORD : RAN_CHANGED]++;
            return RUN_OWN;
        }
        // the other pass of this frame ran it
        if (entry.recFrame == frame && entry.recShadow != shadow && inGroup) {
            if (LegacyDrawRecorder.replay(entry.rec, 0.0D, 0.0D, 0.0D)) {
                SHARED++;
                GLHelper.setLightGradientSuspended(entry.gradOut);
                return REPLAYED;
            }
            RUNS[RAN_REFUSED]++;
            return RUN_OWN;
        }
        if (!animating && entry.stable >= STABLE && inGroup
                && (grouped || now - entry.lastRun < (moving ? recheckMs * 1_000_000L : Math.max(entry.interval, recheckMs * 1_000_000L)))) {
            // stable (the layers of render pass 0: the group was rechecked by Holder#decide)
            if (LegacyDrawRecorder.replay(entry.rec, 0.0D, 0.0D, 0.0D)) {
                REPLAYS++;
                GLHelper.setLightGradientSuspended(entry.gradOut);
                return REPLAYED;
            }
            RUNS[RAN_REFUSED]++;
            return RUN_OWN;
        }
        boolean recheck = grouped ? holder.recheckDue : inGroup;
        RUNS[animating ? RAN_ANIMATING : entry.stable < STABLE ? RAN_UNSTABLE : recheck ? RAN_RECHECK : RAN_GROUP]++;
        entry.rechecking = !animating && entry.stable >= STABLE && recheck;
        return animating || entry.stable < STABLE ? RUN_OWN : RUN_RECHECK;
    }

    /** a body that keeps changing or cannot be recorded: run without capturing, its record dropped */
    private static void runUncaptured(Holder holder, Entry entry, boolean grouped, long now, Runnable body) {
        RUNS[RAN_OFF]++;
        LegacyDrawRecorder.supersede(entry.rec, null, false, 1);
        entry.rec = null;
        entry.rechecking = false;
        entry.stable = 0;
        body.run();
        if (grouped) {
            holder.lastRun = now;
            holder.intervalFrame = frame;
            holder.interval = recheckMs * 1_000_000L;
        }
    }

    /** runs the body captured into a record, compared with the entry's last one */
    private static void recordRun(PartsRenderer<?, ?> renderer, Holder holder, Entry entry, boolean grouped, boolean shadow, long sig,
                                  long sigBase, int tick, long now, boolean moving, boolean animating, boolean tickRun, Runnable body) {
        boolean capture = LegacyDrawRecorder.begin(0.0D, 0.0D, 0.0D, true);
        boolean wasCapturing = DataMap.capturing, wasChanged = DataMap.changedWhileCapturing;
        DataMap.capturing = capture;
        DataMap.changedWhileCapturing = false;
        boolean ok = false;
        LegacyDrawRecorder.Record record = null;
        boolean sideEffect;
        try {
            body.run();
            ok = true;
        } finally {
            sideEffect = DataMap.changedWhileCapturing;
            DataMap.capturing = wasCapturing;
            DataMap.changedWhileCapturing = wasChanged;
            if (capture) record = LegacyDrawRecorder.end(ok);
        }
        if (record == null) {
            tickRun = false;
            recordFailed(entry, now);
        } else {
            tickRun = keepRecord(renderer, holder, entry, record, grouped, shadow, sig, sideEffect, now, moving, animating, tickRun);
        }
        entry.sig = sig;
        entry.sigBase = sigBase;
        entry.recTick = tick;
        // (a run of a new tick checked nothing: a recheck due stays due)
        if (!tickRun) entry.lastRun = now;
        entry.rechecking = false;
        entry.recFrame = frame;
        entry.recShadow = shadow;
        if (grouped && !tickRun) holder.lastRun = now;
    }

    private static void recordFailed(Entry entry, long now) {
        RECORD_FAILS++;
        LegacyDrawRecorder.supersede(entry.rec, null, false, 1);
        entry.rec = null;
        entry.stable = 0;
        if (++entry.failStreak >= 3) {
            entry.failStreak = 0;
            entry.noCaptureUntil = now + 2 * BACKOFF_NANOS;
        }
    }

    /**
     * the new record becomes the entry's: what it read, whether it drew the same as the last one (stable count, recheck
     * interval, backing off a body that keeps changing); whether it still counts as a run of a new tick
     */
    private static boolean keepRecord(PartsRenderer<?, ?> renderer, Holder holder, Entry entry, LegacyDrawRecorder.Record record,
                                      boolean grouped, boolean shadow, long sig, boolean sideEffect, long now, boolean moving,
                                      boolean animating, boolean tickRun) {
        entry.failStreak = 0;
        if (sideEffect) SIDE_EFFECTS++;
        entry.readsWheels = record.readsWheels;
        entry.readsTick = record.readsTick;
        if (grouped && record.readsTick) holder.readsTick = true;
        if (!shadow) entry.mainRun = true;
        if (record.readsInput) {
            entry.readsInput = true;
            entry.inputRenderer = renderer;
        }
        entry.gradOut = (GLHelper.lightGradientState() & 2) != 0;
        // a call that changed a DataMap value is shared within the frame only (it ran this frame), never stable
        boolean sameOut = !sideEffect && entry.rec != null && LegacyDrawRecorder.sameOutput(entry.rec, record);
        // (a run of a new tick: see tickRun - stable, interval and the time of the last check are kept)
        tickRun &= !sideEffect;
        if (!tickRun) {
            boolean same = sameOut && entry.sig == sig;
            entry.stable = same ? entry.stable + 1 : 0;
            updateIntervals(holder, entry, grouped, same, moving);
        }
        // a standing body that keeps drawing something else / writing DataMap values (its own writes also change
        // the signature) is not captured for a while: no record of it could be replayed, capturing only costs - a
        // moving body that draws its wheels turning, say. Animations change anyway; under a shader pack their records
        // still serve the other pass
        if (sameOut || tickRun) {
            entry.unstableStreak = 0;
        } else if (!animating && (sideEffect || entry.rec != null) && ++entry.unstableStreak >= UNSTABLE_LIMIT) {
            entry.unstableStreak = 0;
            entry.noCaptureUntil = now + BACKOFF_NANOS;
        }
        LegacyDrawRecorder.supersede(entry.rec, record, sameOut, 1);
        entry.rec = record;
        return tickRun;
    }

    /**
     * adaptive recheck: a recheck that drew the same again waits twice as long next time; a body that drew something
     * else, or moves (what it passes by may change what it draws), is rechecked every recheckMs
     */
    private static void updateIntervals(Holder holder, Entry entry, boolean grouped, boolean same, boolean moving) {
        long base = recheckMs * 1_000_000L;
        if (!same || moving) entry.interval = base;
        else if (entry.rechecking) entry.interval = Math.min(Math.max(entry.interval, base) * 2, Math.max(base, maxRecheckMs * 1_000_000L));
        if (grouped) {
            // the group's interval: set by the first layer run of the frame (doubled by a recheck that drew the same
            // again), back to the base by any layer of the frame that drew something else
            if (holder.intervalFrame != frame) {
                holder.intervalFrame = frame;
                if (!same || moving) holder.interval = base;
                else if (entry.rechecking) holder.interval = Math.min(Math.max(holder.interval, base) * 2, Math.max(base, maxRecheckMs * 1_000_000L));
            } else if (!same || moving) {
                holder.interval = base;
            }
        }
    }

    private static Holder holder(EntityVehicleBase vehicle) {
        Holder holder = vehicle.renderCache instanceof Holder existing ? existing : null;
        if (holder == null) vehicle.renderCache = holder = new Holder();
        return holder;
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
        h = h * 31 + v.getVehicleState(TrainState.TrainStateType.Light);
        h = h * 31 + v.getVehicleState(TrainState.TrainStateType.InteriorLight);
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
        } else if (v instanceof EntityVehicle c) {
            h = h * 31 + Float.floatToRawIntBits(c.vibration);
        }
        // the outline ActionParts draw on the aimed part (LIGHT pass, white / orange while the right button is held)
        if (renderer != null && renderer.hasActionParts()) h = h * 31 + renderer.outlineState();
        return h;
    }

}
