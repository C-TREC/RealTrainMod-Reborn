package tw.com.c_trec.rtmr.render.retained;

import jp.ngt.rtm.modelpack.state.DataMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RegionBake;
import tw.com.c_trec.rtmr.render.VehicleRenderCache;

import java.util.Locale;

/**
 * port (perf, retained renderer): a block entity of one {@link RetainedKind} (one renderer call per render pass) is drawn
 * from a record of what it drew instead of running its renderer (model scripts, wire builders, ...) again, as standing
 * trains are (VehicleRenderCache, A1): the last {@link #STABLE} runs drew exactly the same
 * ({@link LegacyDrawRecorder#sameOutput}), nothing the drawing depends on changed ({@link RetainedKind#signature}), and
 * the last run is less than the recheck interval old ({@link #recheckMs}, doubled per recheck that drew the same up to
 * {@link #maxRecheckMs}). The brightness is part of the record (the state before the call): a changed light level runs
 * it again at once. Calls that keep drawing differently with nothing changed (animated scripts) or write DataMap values
 * keep running every frame (backoff); so do calls that cannot be recorded (see LegacyDrawRecorder). A replay goes through
 * the same LegacyGL draw path; its runs of equal draws are baked into one draw (RenderPerf.replaybake). Under a shader
 * pack, the shadow pass and the main view keep a record each. Stable records of pass 0 are drawn together per region
 * ({@link SectionStore}). The signature is made once per frame. Render thread only.
 * <p>
 * The behaviour is that of the insulator cache it was made from (WiringRenderCache, 2026-12-05); the wiring is its first
 * kind.
 */
@Environment(EnvType.CLIENT)
public final class RetainedCache<T extends BlockEntity> {
    static final int STABLE = 2;
    /**
     * retained renderer P2: the Iris shadow pass draws the regions of the main view instead of regions of its own (half
     * the video memory; -Drtm.perf.region.sharedshadow=false: regions of its own as before)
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
     * modelviews, so coplanar faces differ in the last bits of their depth and the overlay is lost in places (stress bench
     * 2026-12-05: signal lamps at night). Not recorded yet counts as drawing.
     * <p>
     * P2 ({@link #OVERLAYS}): the pass 1 record is baked into the region as well, moved into the same frame by the same
     * computation, so both are drawn with the same depth ({@link SectionStore}); then only a pass 1 record that is not
     * stable yet (or made for another signature) keeps it out, until it is.
     */
    static boolean overlaysPass0(BlockEntity obj, Holder h, int shadow, long sig) {
        if (!(obj instanceof jp.ngt.ngtlib.block.TileEntityCustom tc) || !tc.shouldRenderInPass(1)) return false;
        Entry p1 = h.entries[2 + shadow];
        if (OVERLAYS) return p1 == null || !stable(p1) || p1.sig != sig;
        return p1 == null || p1.rec == null || p1.rec.draws() > 0;
    }

    /** P2: pass 1 records baked into the regions of their pass 0 (-Drtm.perf.region.overlays=false: kept out as before) */
    static final boolean OVERLAYS = !"false".equals(System.getProperty("rtm.perf.region.overlays"));

    /** the pass 1 record {@code obj} would bake into its region now (stable, current signature, draws something), or null */
    static LegacyDrawRecorder.Record overlayOf(BlockEntity obj, Holder h, int shadow) {
        if (!OVERLAYS || !(obj instanceof jp.ngt.ngtlib.block.TileEntityCustom tc) || !tc.shouldRenderInPass(1)) return null;
        Entry p1 = h.entries[2 + shadow];
        return p1 != null && p1.rec != null && p1.rec.draws() > 0 ? p1.rec : null;
    }

    /** {@link RetainedKind#signature} of {@code obj}, made once per frame */
    long signatureOf(T obj, Holder h, float partialTicks) {
        long frame = VehicleRenderCache.frame;
        if (h.sigFrame != frame) {
            // (timed for the statistics only while measuring: two clock reads were a tenth of a covered call)
            long tSig = tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.ON ? System.nanoTime() : 0L;
            h.sigVal = this.kind.signature(obj, partialTicks);
            h.sigFrame = frame;
            if (tSig != 0L) this.sigNanos += System.nanoTime() - tSig;
        }
        return h.sigVal;
    }

    /**
     * retained renderer P2: the pass 0 call of {@code obj} needs no legacy section at all (no GL state set up, no call):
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
     * P2: the pass 1 call of {@code obj} would replay a stable record that draws nothing (and leaves nothing: every pass 1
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

    /** draws {@code obj} at {@code x, y, z} (block - camera) for render pass {@code pass}; {@code body} draws it as before */
    public void render(T obj, int pass, double x, double y, double z, float partialTicks, Runnable body) {
        if (!this.enabled || pass < 0 || pass > 1) {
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
            // P3: back to a state it was stable in before: that record draws it, no recording runs to find it stable again
            due = false;
            this.altHits++;
            if (e.region != null) store.recorded(e, e.rec, false, now);
        }
        // P2: a member of a region whose pass 1 record is baked into the region as well: the region draws it (first call
        // of the pass); a recheck runs its call recorded only (dry), as its draws are on screen already
        boolean dry = false;
        Entry e0 = null;
        if (pass == 1 && store.enabled && OVERLAYS) {
            e0 = h.entries[shadow && !SHARED_SHADOW ? 1 : 0];
            LegacyDrawRecorder.Record ov = e0 != null && e0.baked ? e0.overlay : null;
            if (ov != null && RegionBake.inMatchesLive(ov) && store.drawOverlay(obj, e0, x, y, z, shadow)) {
                if (shadow || (e.rec == ov && e.sig == sig && !due)) {
                    RegionBake.applyOut(ov);
                    return;
                }
                dry = true;
                store.rechecks++;
            } else {
                e0 = null;
            }
        }
        if (shadow && pass == 0 && SHARED_SHADOW && store.enabled) {
            // P2: the shadow pass draws the region of the main view (one bake for both); its own call when that is not drawn
            Entry em = h.entries[0];
            if (em != null && em.baked && em.rec != null && em.sig == sig && store.covered(obj, em, x, y, z, partialTicks, now, true)) {
                store.sharedShadow++;
                RegionBake.applyOut(em.rec);
                return;
            }
        }
        if (e.baked && pass == 0) {
            if (!store.enabled) {
                store.clear();
            } else if (e.rec != null && e.sig == sig && RegionBake.inMatchesLive(e.rec)) {
                if (store.covered(obj, e, x, y, z, partialTicks, now, shadow)) {
                    if (!due) {
                        RegionBake.applyOut(e.rec);
                        return;
                    }
                    store.rechecks++; // runs below, drawn over the region's copy of it
                }
            } else if (e.region != null) {
                store.why[9]++;
                store.invalidate(e.region, now);
            }
        }
        if (e.rec != null && e.sig == sig) {
            if (!dry && e.stable >= STABLE && !due) {
                long tRep = System.nanoTime();
                boolean replayed = LegacyDrawRecorder.replay(e.rec, x, y, z);
                this.replayNanos += System.nanoTime() - tRep;
                if (replayed) {
                    this.replayDraws += e.rec.draws();
                    this.replays++;
                    if (pass == 0 && store.enabled && !e.baked && !(shadow && SHARED_SHADOW)) store.offer(obj, h, e, shadow ? 1 : 0, partialTicks, now);
                    return;
                }
                this.runs[5]++;
            } else {
                this.runs[e.stable < STABLE ? 3 : 4]++;
                e.rechecking = e.stable >= STABLE;
            }
        } else {
            this.runs[e.rec == null ? 1 : 2]++;
        }
        if (now < e.noCaptureUntil) {
            if (dry) {
                store.overlayRecorded(e0, null, false, now);
                return;
            }
            LegacyDrawRecorder.supersede(e.rec, null, false, 1);
            e.rec = null;
            e.stable = 0;
            e.rechecking = false;
            body.run();
            return;
        }
        // vehicle mode of the recorder: the immediate (tessellator) geometry scripts build every frame is kept
        // (RawMeshCache); block entities set no camera-dependent lighting
        boolean capture = LegacyDrawRecorder.begin(x, y, z, true, true);
        if (dry && !capture) {
            store.overlayRecorded(e0, null, false, now);
            e.lastRun = now;
            return;
        }
        boolean wasCapturing = DataMap.capturing, wasChanged = DataMap.changedWhileCapturing;
        DataMap.capturing = capture;
        DataMap.changedWhileCapturing = false;
        boolean ok = false, sideEffect;
        LegacyDrawRecorder.Record r = null;
        try {
            LegacyDrawRecorder.dry = dry;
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
            this.recordFails++;
            LegacyDrawRecorder.supersede(e.rec, null, false, 1);
            e.rec = null;
            e.stable = 0;
            if (++e.failStreak >= 3) {
                e.failStreak = 0;
                e.noCaptureUntil = now + 2 * BACKOFF_NANOS;
            }
        } else {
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
            if (ALT_STATES > 0 && !dry && wasStable && e.sig != sig && !sideEffect) keepAlt(e, e.rec, e.sig); // P3: kept for its state
            else LegacyDrawRecorder.supersede(e.rec, r, sameOut, 1);
            e.rec = r;
            if (e.region != null) store.recorded(e, r, sameOut && e.sig == sig, now);
        }
        if (r == null && e.region != null) store.recorded(e, null, false, now);
        if (dry) store.overlayRecorded(e0, r, r != null && e.rec == r && e.stable > 0 && e.sig == sig, now);
        e.sig = sig;
        e.lastRun = now;
        e.rechecking = false;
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

    /** statistics since {@link #resetStats}, per frame */
    public String stats(double frames) {
        double n = Math.max(1.0D, frames);
        StringBuilder sb = new StringBuilder(this.kind.name()).append(" runs(n/a/first/changed/unstable/recheck/refused)=");
        for (int i = 0; i < this.runs.length; ++i) sb.append(i == 0 ? "" : "/").append(String.format(Locale.ROOT, "%.1f", this.runs[i] / n));
        sb.append(String.format(Locale.ROOT, " skipped=%.1f replays=%.1f recordFails=%.1f sigMs=%.3f replayMs=%.3f replayDraws=%.1f", this.skipped / n, this.replays / n, this.recordFails / n, this.sigNanos / 1e6 / n, this.replayNanos / 1e6 / n, this.replayDraws / n));
        if (ALT_STATES > 0) sb.append(String.format(Locale.ROOT, " stateHits=%.2f", this.altHits / n));
        sb.append(" fails=").append(java.util.Arrays.toString(LegacyDrawRecorder.FAILS)).append(" glSites=").append(LegacyDrawRecorder.glSites(4));
        sb.append(" | ").append(this.sections.stats(n));
        return sb.toString();
    }

    public void resetStats() {
        java.util.Arrays.fill(this.runs, 0L);
        this.replays = this.recordFails = this.sigNanos = this.replayNanos = this.replayDraws = this.skipped = this.altHits = 0L;
        this.sections.resetStats();
    }
}
