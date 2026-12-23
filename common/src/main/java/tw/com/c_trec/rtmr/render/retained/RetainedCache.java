package tw.com.c_trec.rtmr.render.retained;

import jp.ngt.rtm.modelpack.state.DataMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RegionBake;
import tw.com.c_trec.rtmr.render.VehicleRenderCache;

/**
 * a block entity of one {@link RetainedKind} (one renderer call per render pass) is drawn
 * from a record of what it drew instead of running its renderer (model scripts, wire builders, ...) again, as standing
 * trains are (VehicleRenderCache): the last {@link #STABLE} runs drew exactly the same
 * ({@link LegacyDrawRecorder#sameOutput}), nothing the drawing depends on changed ({@link RetainedKind#signature}), and
 * the last run is less than the recheck interval old ({@link #recheckMs}, doubled per recheck that drew the same up to
 * {@link #maxRecheckMs}). The brightness is part of the record (the state before the call): a changed light level runs
 * it again at once. Calls that keep drawing differently with nothing changed (animated scripts) or write DataMap values
 * keep running every frame (backoff); so do calls that cannot be recorded (see LegacyDrawRecorder). A replay goes through
 * the same LegacyGL draw path; its runs of equal draws are baked into one draw (RenderPerf.replaybake). Under a shader
 * pack, the shadow pass and the main view keep a record each. Stable records of pass 0 are drawn together per region
 * ({@link SectionStore}). The signature is made once per frame. Render thread only.
 * <p>
 * The wiring (WiringRenderCache) is its first kind.
 */
@Environment(EnvType.CLIENT)
public final class RetainedCache<T extends BlockEntity> {
    static final int STABLE = 2;
    /**
     * the Iris shadow pass draws the regions of the main view instead of regions of its own (half
     * the video memory; -Drtm.perf.region.sharedshadow=false: regions of its own)
     */
    static final boolean SHARED_SHADOW = !"false".equals(System.getProperty("rtm.perf.region.sharedshadow"));
    private static final int UNSTABLE_LIMIT = 4;
    private static final long BACKOFF_NANOS = 5_000_000_000L;

    public final RetainedKind<T> kind;
    public final SectionStore<T> sections;
    /** replay switch of this kind (rtm.cfg) */
    public boolean enabled = true;
    public int recheckMs, maxRecheckMs;

    /** statistics: runs by reason - 0 not applicable, 1 no record, 2 changed, 3 unstable, 4 recheck, 5 replay refused */
    public final long[] runs = new long[6];
    public long replays, recordFails, sigNanos, replayNanos, replayDraws, skipped;

    /** per render pass (0 / 1) and Iris pass (main / shadow) */
    public static final class Entry {
        LegacyDrawRecorder.Record rec;
        long sig;
        int stable;
        long lastRun;
        long interval;
        boolean rechecking;
        int unstableStreak, failStreak;
        long noCaptureUntil = Long.MIN_VALUE;
        /** SectionStore: the region it is a member / candidate of, baked into its mesh; a record found not eligible */
        SectionStore.Region<?> region;
        boolean baked;
        LegacyDrawRecorder.Record ineligible;
        /** SectionStore (pass 0 entry of a member): its pass 1 record baked into the region's overlay mesh, or null */
        LegacyDrawRecorder.Record overlay;
        /** SectionStore#strike: changes that remade its region, held out of regions until, baked into a region at */
        int strikes;
        long heldOutUntil = Long.MIN_VALUE, bakedAt = Long.MIN_VALUE;
        /** P3 multi-state: stable records of other signatures it showed before (signal aspects, gates at rest), newest first */
        long[] altSig;
        LegacyDrawRecorder.Record[] altRec;
    }

    /** the cache state of one block entity */
    public static final class Holder {
        final Entry[] entries = new Entry[4];
        /** signature of the frame {@link #sigFrame} (the same for every pass of a frame) */
        long sigFrame = Long.MIN_VALUE, sigVal;
        /** {@link #groupReplays}: the frame and view it was decided for, and whether both layers replay */
        long groupFrame = Long.MIN_VALUE;
        boolean groupShadow, groupReplay;
    }

    /**
     * @param regionSize region edge in blocks (x / z), {@code regionHeight} 0 = the whole block column
     */
    public RetainedCache(RetainedKind<T> kind, int recheckMs, int maxRecheckMs, int regionSize, int regionHeight) {
        this.kind = kind;
        this.recheckMs = recheckMs;
        this.maxRecheckMs = maxRecheckMs;
        this.sections = new SectionStore<>(this, regionSize, regionHeight);
    }

    /** the entry replays its record (a pass that is not due for a recheck) */
    static boolean stable(Entry e) {
        return e.rec != null && e.stable >= STABLE;
    }

    /**
     * {@code obj} draws over its pass 0 faces in pass 1 (RTM "Light" and alpha textures draw the same faces again): its
     * pass 0 stays out of regions. A region draws vertices moved into the region's frame, the pass 1 replay the recorded
     * modelviews, so coplanar faces differ in the last bits of their depth and the overlay is lost in places. Not
     * recorded yet counts as drawing.
     * <p>
     * With {@link #OVERLAYS} the pass 1 record is baked into the region as well, moved into the same frame by the same
     * computation, so both are drawn with the same depth ({@link SectionStore}); then only a pass 1 record that is not
     * stable yet (or made for another signature) keeps it out, until it is. The computation is the same only for records
     * made at the same start matrix: a region bakes each draw by its modelview relative to its record's start
     * (RegionBake), which differs in the last bits between records made at different camera poses - the two layers
     * baked from such records z-fight while the camera moves. Such a pair keeps pass 0 out until both layers ran in one
     * frame ({@link #groupReplays}).
     */
    static boolean overlaysPass0(BlockEntity obj, Holder h, int shadow, long sig) {
        if (!drawsOverPass0(obj)) return false;
        Entry p1 = h.entries[2 + shadow];
        if (OVERLAYS) {
            if (p1 == null || !stable(p1) || p1.sig != sig) return true;
            Entry p0 = h.entries[shadow];
            return p1.rec.draws() > 0 && (p0 == null || p0.rec == null || !LegacyDrawRecorder.sameStart(p0.rec, p1.rec));
        }
        return p1 == null || p1.rec == null || p1.rec.draws() > 0;
    }

    /** {@code obj} draws in pass 1 too: RTM "Light" and AlphaBlend textures draw over the faces of pass 0 again */
    static boolean drawsOverPass0(BlockEntity obj) {
        return obj instanceof jp.ngt.ngtlib.block.TileEntityCustom tc && tc.shouldRenderInPass(1);
    }

    /**
     * The two layers of {@code obj} (pass 0 and the pass 1 drawn over its faces) replay in this frame and view, or both
     * run: decided by the first of them drawn. A layer shows over the other because its depth is equal (GL_LEQUAL); a
     * replay at another camera computes its modelviews from its record's start matrix, so a layer run now next to one
     * replayed, or two records made at different camera poses replayed, differ in the last bits and the layers z-fight
     * while the camera moves. Both replay only records made
     * at the same start matrix and block offset (LegacyDrawRecorder#sameStart: bit for bit the same transforms); a run of
     * both makes such a pair. Vehicles do the same per frame (VehicleRenderCache.Holder).
     */
    private boolean groupReplays(Holder h, boolean shadow, long sig, long now) {
        long frame = VehicleRenderCache.frame;
        if (h.groupFrame == frame && h.groupShadow == shadow) return h.groupReplay;
        h.groupFrame = frame;
        h.groupShadow = shadow;
        int v = shadow ? 1 : 0;
        Entry a = h.entries[v], b = h.entries[2 + v];
        h.groupReplay = a != null && b != null && this.replayable(a, sig, now) && this.replayable(b, sig, now)
                && LegacyDrawRecorder.sameStart(a.rec, b.rec);
        return h.groupReplay;
    }

    /** {@code e} on its own would replay now: a stable record of this signature, no recheck due, not held off capture */
    private boolean replayable(Entry e, long sig, long now) {
        return e.rec != null && e.sig == sig && e.stable >= STABLE && now >= e.noCaptureUntil
                && now - e.lastRun < Math.max(e.interval, this.recheckMs * 1_000_000L);
    }

    /** pass 1 records baked into the regions of their pass 0 (-Drtm.perf.region.overlays=false: kept out) */
    static final boolean OVERLAYS = !"false".equals(System.getProperty("rtm.perf.region.overlays"));

    /** the pass 1 record {@code obj} would bake into its region now (stable, current signature, draws something), or null */
    static LegacyDrawRecorder.Record overlayOf(BlockEntity obj, Holder h, int shadow) {
        if (!OVERLAYS || !drawsOverPass0(obj)) return null;
        Entry p1 = h.entries[2 + shadow];
        return p1 != null && p1.rec != null && p1.rec.draws() > 0 ? p1.rec : null;
    }

    /** {@link RetainedKind#signature} of {@code obj}, made once per frame */
    long signatureOf(T obj, Holder h, float partialTicks) {
        long frame = VehicleRenderCache.frame;
        if (h.sigFrame != frame) {
            h.sigVal = this.kind.signature(obj, partialTicks);
            h.sigFrame = frame;
        }
        return h.sigVal;
    }

    /**
     * the pass 0 call of {@code obj} needs no legacy section at all (no GL state set up, no call):
     * its record is drawn by a region that is valid and already drawn in this pass (the shadow pass: the main view's
     * region), its signature is unchanged and no recheck is due. The block entity bridge asks before it begins a section.
     */
    public boolean skipSection(T obj, float partialTicks) {
        if (!this.enabled || !this.sections.enabled) return false;
        Holder h = this.kind.holder(obj);
        if (h == null) return false;
        boolean shadow = IrisCompat.loaded() && IrisCompat.isShadowPass();
        Entry e = h.entries[shadow && !SHARED_SHADOW ? 1 : 0];
        if (e == null || !e.baked || e.rec == null) return false;
        if (this.signatureOf(obj, h, partialTicks) != e.sig) return false;
        if (!shadow && System.nanoTime() - e.lastRun >= Math.max(e.interval, this.recheckMs * 1_000_000L)) return false;
        if (!this.sections.drawnThisPass(e, shadow)) return false;
        RegionBake.applyOutLater(e.rec); // the state its call leaves for the next (1.12 leaked GL state from one TESR to the next), applied when the next section begins
        if (shadow && SHARED_SHADOW) this.sections.sharedShadow++;
        this.sections.covered++;
        this.skipped++;
        return true;
    }

    /**
     * the pass 1 call of {@code obj} would replay a stable record that draws nothing (and leaves nothing: every pass 1
     * call starts from the same state, LegacyTranslucentPass), its signature is unchanged and no recheck is due
     */
    public boolean skipEmptyPass1(T obj, float partialTicks) {
        if (!this.enabled) return false;
        Holder h = this.kind.holder(obj);
        if (h == null) return false;
        boolean shadow = IrisCompat.loaded() && IrisCompat.isShadowPass();
        Entry e = h.entries[shadow ? 3 : 2];
        if (e == null || !stable(e) || e.rec.draws() != 0) return false;
        if (this.signatureOf(obj, h, partialTicks) != e.sig) return false;
        if (System.nanoTime() - e.lastRun >= Math.max(e.interval, this.recheckMs * 1_000_000L)) return false;
        this.skipped++;
        return true;
    }

    /** {@link #drawOverlay} / {@link #drawFromRegion}: the call is not drawn by a region */
    private static final int NOT_DRAWN = 0;
    /** {@link #drawOverlay} / {@link #drawFromRegion}: a region drew it, the call is done */
    private static final int DRAWN = 1;
    /** {@link #drawOverlay} / {@link #drawFromRegion}: a region drew it, a recheck runs the call recorded only (dry) */
    private static final int RECHECK_DRY = 2;

    /** draws {@code obj} at {@code x, y, z} (block - camera) for render pass {@code pass}; {@code body} draws it directly */
    public void render(T obj, int pass, double x, double y, double z, float partialTicks, Runnable body) {
        // the far view taking the model's triangles (LegacyGL.farTap): its own draws, not a region's or a record's
        if (!this.enabled || pass < 0 || pass > 1 || LegacyGL.farTap != null) {
            this.runs[0]++;
            body.run();
            return;
        }
        Holder h = this.kind.holder(obj);
        if (h == null) this.kind.holder(obj, h = new Holder());
        long sig = this.signatureOf(obj, h, partialTicks);
        if (sig == 0L) {
            this.runs[0]++;
            body.run();
            return;
        }
        boolean shadow = IrisCompat.loaded() && IrisCompat.isShadowPass();
        int idx = pass * 2 + (shadow ? 1 : 0);
        Entry e = h.entries[idx];
        if (e == null) h.entries[idx] = e = new Entry();
        long now = System.nanoTime();
        boolean due = now - e.lastRun >= Math.max(e.interval, this.recheckMs * 1_000_000L);
        SectionStore<T> store = this.sections;
        if (ALT_STATES > 0 && e.sig != sig && pass >= 0 && takeAlt(e, sig, now)) {
            // back to a state it was stable in before: that record draws it, no recording runs to find it stable again
            due = false;
            this.altHits++;
            if (e.region != null) store.recorded(e, e.rec, false, now);
        }
        // a member of a region whose pass 1 record is baked into the region as well: the region draws it (first call
        // of the pass); a recheck runs its call recorded only (dry), as its draws are on screen already
        int overlay = pass == 1 && store.enabled && OVERLAYS ? this.drawOverlay(h, e, sig, shadow, due) : NOT_DRAWN;
        if (overlay == DRAWN) return;
        boolean dry = overlay == RECHECK_DRY;
        Entry e0 = dry ? h.entries[shadow && !SHARED_SHADOW ? 1 : 0] : null;
        if (shadow && pass == 0 && SHARED_SHADOW && store.enabled) {
            // the shadow pass draws the region of the main view (one bake for both); its own call when that is not drawn
            Entry em = h.entries[0];
            if (em != null && em.baked && em.rec != null && em.sig == sig && store.covered(obj, em, x, y, z, partialTicks, now, true)) {
                store.sharedShadow++;
                RegionBake.applyOut(em.rec);
                return;
            }
        }
        boolean dryBase = false;
        if (e.baked && pass == 0) {
            int region = this.drawFromRegion(obj, e, sig, x, y, z, partialTicks, now, shadow, due);
            if (region == DRAWN) return;
            dryBase = region == RECHECK_DRY;
        }
        if (e.rec != null && e.sig == sig) {
            boolean replay = drawsOverPass0(obj) ? this.groupReplays(h, shadow, sig, now) : e.stable >= STABLE && !due;
            if (!dry && !dryBase && replay) {
                if (this.replay(obj, h, e, pass, shadow, x, y, z, partialTicks, now)) return;
                this.runs[5]++;
            } else {
                this.runs[e.stable < STABLE ? 3 : 4]++;
                e.rechecking = e.stable >= STABLE;
            }
        } else {
            this.runs[e.rec == null ? 1 : 2]++;
        }
        if (now < e.noCaptureUntil) {
            this.runUncaptured(e, e0, dry, now, body);
            return;
        }
        this.recordRun(e, e0, sig, dry, dryBase, x, y, z, now, body);
    }

    /** a call held off capture (it keeps changing / cannot be recorded): run plainly, its record dropped */
    private void runUncaptured(Entry e, Entry e0, boolean dry, long now, Runnable body) {
        if (dry) {
            this.sections.overlayRecorded(e0, null, false, now);
            return;
        }
        LegacyDrawRecorder.supersede(e.rec, null, false, 1);
        e.rec = null;
        e.stable = 0;
        e.rechecking = false;
        body.run();
    }

    /**
     * pass 1 of a region member whose pass 1 record is baked into the region's overlay mesh: {@link #DRAWN} when the
     * region drew it and nothing is due, {@link #RECHECK_DRY} when a recheck still runs the call, else {@link #NOT_DRAWN}
     */
    private int drawOverlay(Holder h, Entry e, long sig, boolean shadow, boolean due) {
        Entry e0 = h.entries[shadow && !SHARED_SHADOW ? 1 : 0];
        LegacyDrawRecorder.Record ov = e0 != null && e0.baked ? e0.overlay : null;
        if (ov == null || !RegionBake.inMatchesLive(ov) || !this.sections.drawOverlay(e0, shadow)) return NOT_DRAWN;
        if (shadow || (e.rec == ov && e.sig == sig && !due)) {
            RegionBake.applyOut(ov);
            return DRAWN;
        }
        this.sections.rechecks++;
        return RECHECK_DRY;
    }

    /**
     * pass 0 of a member baked into a region: {@link #DRAWN} when the region drew it and no recheck is due,
     * {@link #RECHECK_DRY} when a recheck runs the call recorded only, else {@link #NOT_DRAWN} (the region made again
     * when the member changed)
     */
    private int drawFromRegion(T obj, Entry e, long sig, double x, double y, double z, float partialTicks, long now, boolean shadow, boolean due) {
        SectionStore<T> store = this.sections;
        if (!store.enabled) {
            store.clear();
        } else if (e.rec != null && e.sig == sig && RegionBake.inMatchesLive(e.rec)) {
            if (store.covered(obj, e, x, y, z, partialTicks, now, shadow)) {
                if (!due) {
                    RegionBake.applyOut(e.rec);
                    return DRAWN;
                }
                store.rechecks++;
                // runs below, drawn over the region's copy of it - recorded only when the region draws its pass 1
                // too (a baked overlay): drawn live, it would not have the region's depth for that overlay
                return e.overlay != null && now >= e.noCaptureUntil ? RECHECK_DRY : NOT_DRAWN;
            }
        } else if (e.region != null) {
            store.why[SectionStore.WHY_STATE]++;
            store.invalidate(e.region, now);
        }
        return NOT_DRAWN;
    }

    /** replays the entry's record; true = drawn (a stable pass 0 record is offered to its region) */
    private boolean replay(T obj, Holder h, Entry e, int pass, boolean shadow, double x, double y, double z, float partialTicks, long now) {
        long tRep = System.nanoTime();
        boolean replayed = LegacyDrawRecorder.replay(e.rec, x, y, z);
        this.replayNanos += System.nanoTime() - tRep;
        if (!replayed) return false;
        this.replayDraws += e.rec.draws();
        this.replays++;
        SectionStore<T> store = this.sections;
        if (pass == 0 && store.enabled && !e.baked && !(shadow && SHARED_SHADOW)) store.offer(obj, h, e, shadow ? 1 : 0, partialTicks, now);
        return true;
    }

    /** runs the call captured into a record (dry: recorded only, a region draws it), compared with the entry's last one */
    private void recordRun(Entry e, Entry e0, long sig, boolean dry, boolean dryBase, double x, double y, double z, long now, Runnable body) {
        SectionStore<T> store = this.sections;
        // vehicle mode of the recorder: the immediate (tessellator) geometry scripts build every frame is kept
        // (RawMeshCache); block entities set no camera-dependent lighting
        boolean capture = LegacyDrawRecorder.begin(x, y, z, true, true);
        if (dry && !capture) {
            store.overlayRecorded(e0, null, false, now);
            e.lastRun = now;
            return;
        }
        if (dryBase && !capture) {
            store.recorded(e, null, false, now);
            e.lastRun = now;
            return;
        }
        boolean wasCapturing = DataMap.capturing, wasChanged = DataMap.changedWhileCapturing;
        DataMap.capturing = capture;
        DataMap.changedWhileCapturing = false;
        boolean ok = false, sideEffect;
        LegacyDrawRecorder.Record r = null;
        try {
            LegacyDrawRecorder.dry = dry || dryBase;
            body.run();
            ok = true;
        } finally {
            LegacyDrawRecorder.dry = false;
            sideEffect = DataMap.changedWhileCapturing;
            DataMap.capturing = wasCapturing;
            DataMap.changedWhileCapturing = wasChanged;
            if (capture) r = LegacyDrawRecorder.end(ok);
        }
        if (r == null) {
            this.recordFailed(e, now);
        } else {
            this.keepRecord(e, r, sig, dry, sideEffect, now);
        }
        if (r == null && e.region != null) store.recorded(e, null, false, now);
        if (dry) store.overlayRecorded(e0, r, r != null && e.rec == r && e.stable > 0 && e.sig == sig, now);
        e.sig = sig;
        e.lastRun = now;
        e.rechecking = false;
    }

    private void recordFailed(Entry e, long now) {
        this.recordFails++;
        LegacyDrawRecorder.supersede(e.rec, null, false, 1);
        e.rec = null;
        e.stable = 0;
        if (++e.failStreak >= 3) {
            e.failStreak = 0;
            e.noCaptureUntil = now + 2 * BACKOFF_NANOS;
        }
    }

    /**
     * the new record becomes the entry's: stable count, adaptive recheck interval (doubled per recheck that drew the
     * same), backing off a call that keeps changing; the record it replaces kept for its state when it was stable
     */
    private void keepRecord(Entry e, LegacyDrawRecorder.Record r, long sig, boolean dry, boolean sideEffect, long now) {
        e.failStreak = 0;
        boolean wasStable = e.rec != null && e.stable >= STABLE;
        boolean sameOut = !sideEffect && e.rec != null && e.sig == sig && LegacyDrawRecorder.sameOutput(e.rec, r);
        e.stable = sameOut ? e.stable + 1 : 0;
        long base = this.recheckMs * 1_000_000L;
        if (!sameOut) e.interval = base;
        else if (e.rechecking) e.interval = Math.min(Math.max(e.interval, base) * 2, Math.max(base, this.maxRecheckMs * 1_000_000L));
        if (sameOut) {
            e.unstableStreak = 0;
        } else if ((sideEffect || (e.rec != null && e.sig == sig)) && ++e.unstableStreak >= UNSTABLE_LIMIT) {
            // keeps drawing differently with nothing changed (animated script) / writes DataMap values
            e.unstableStreak = 0;
            e.noCaptureUntil = now + BACKOFF_NANOS;
        }
        if (ALT_STATES > 0 && !dry && wasStable && e.sig != sig && !sideEffect) keepAlt(e, e.rec, e.sig); // kept for its state
        else LegacyDrawRecorder.supersede(e.rec, r, sameOut, 1);
        e.rec = r;
        if (e.region != null) this.sections.recorded(e, r, sameOut && e.sig == sig, now);
    }

    /**
     * P3 (retained renderer): stable records kept per object for signatures it showed before (-Drtm.perf.multistate, 0 =
     * off): a signal back to an aspect, a gate back at rest, a machine back to a state is drawn from that record at once
     * instead of running its script until two runs drew the same again. The record is rechecked as any other.
     */
    static final int ALT_STATES = Integer.getInteger("rtm.perf.multistate", 3);
    /** statistics: state changes drawn from a kept record */
    public long altHits;

    /** {@code sig} has a kept record: it becomes the current one (the current one kept in turn when stable) */
    private boolean takeAlt(Entry e, long sig, long now) {
        if (e.altSig == null) return false;
        for (int i = 0; i < e.altRec.length; ++i) {
            LegacyDrawRecorder.Record a = e.altRec[i];
            if (a == null || e.altSig[i] != sig) continue;
            System.arraycopy(e.altRec, i + 1, e.altRec, i, e.altRec.length - i - 1);
            System.arraycopy(e.altSig, i + 1, e.altSig, i, e.altSig.length - i - 1);
            e.altRec[e.altRec.length - 1] = null;
            if (e.rec != null && e.stable >= STABLE) keepAlt(e, e.rec, e.sig);
            else LegacyDrawRecorder.supersede(e.rec, null, false, 1);
            e.rec = a;
            e.sig = sig;
            e.stable = STABLE;
            e.interval = this.recheckMs * 1_000_000L;
            e.lastRun = now;
            e.rechecking = false;
            e.unstableStreak = 0;
            return true;
        }
        return false;
    }

    /** keeps {@code rec} (stable, signature {@code sig}) as the newest state of {@code e}; the oldest beyond ALT_STATES is freed */
    private static void keepAlt(Entry e, LegacyDrawRecorder.Record rec, long sig) {
        if (e.altSig == null) {
            e.altSig = new long[ALT_STATES];
            e.altRec = new LegacyDrawRecorder.Record[ALT_STATES];
        }
        int n = e.altRec.length;
        int at = n - 1;
        for (int i = 0; i < n; ++i) {
            if (e.altRec[i] != null && e.altSig[i] == sig) {
                at = i;
                break;
            }
        }
        LegacyDrawRecorder.Record drop = e.altRec[at];
        if (drop != null && drop != rec) LegacyDrawRecorder.supersede(drop, null, false, 1);
        System.arraycopy(e.altRec, 0, e.altRec, 1, at);
        System.arraycopy(e.altSig, 0, e.altSig, 1, at);
        e.altRec[0] = rec;
        e.altSig[0] = sig;
    }

}
