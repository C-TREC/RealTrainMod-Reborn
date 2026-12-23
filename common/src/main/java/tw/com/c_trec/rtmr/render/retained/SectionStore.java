package tw.com.c_trec.rtmr.render.retained;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RegionBake;
import tw.com.c_trec.rtmr.render.VehicleRenderCache;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * block entities of one kind whose drawing is replayed from a stable record
 * ({@link RetainedCache}) are drawn together per region ({@link #size} x {@link #size} blocks, {@link #height} blocks
 * high or the whole column): their records are baked into one mesh set ({@link RegionBake}) and the first of them called
 * in a pass draws it; the others draw nothing and leave the state as their replay would. Under a shader pack this
 * replaces one Iris program draw per object and draw (main view and shadow map each) by one per region and state.
 * <p>
 * Every frame, before a region is drawn, each of its members is checked as its own replay would be: still loaded, the
 * same record, the same signature, the same light at its block. Any difference: the region is not drawn, its members
 * draw on their own at once (replayed or run) and the region is made again from the members that are stable again once
 * nothing changed for {@link #SETTLE_NANOS}. A member whose recheck is due runs its call as well (its result is drawn
 * over the region's copy of it: the same geometry). Pass 0 (opaque); the pass 1 records of the members in a mesh of
 * their own in the same frame ({@link Region#overlay}, drawn in pass 1; a recheck there is recorded only), and the Iris
 * shadow pass draws the regions of the main view (RetainedCache#SHARED_SHADOW; else main view and shadow map apart).
 * Builds of all kinds share one time budget per frame. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class SectionStore<T extends BlockEntity> {
    private static final long SETTLE_NANOS = 250_000_000L;
    /**
     * a region of one member is made when its record has at least this many draws (a turnout: hundreds of small parts,
     * each under its own transform, that the record's own bake cannot merge); fewer draws: one object gains nothing and
     * waits for a second member. 0 = never alone (-Drtm.perf.region.soloMinDraws)
     */
    private static final int SOLO_MIN_DRAWS = Integer.getInteger("rtm.perf.region.soloMinDraws", 16);
    private static final long BUDGET_NANOS = (long) (Double.parseDouble(System.getProperty("rtm.perf.wireregion.budgetMs", "2.0")) * 1.0E6D);
    /** a region nothing drew for this long is freed (its members out of view / unloaded) */
    private static final long DROP_NANOS = 10_000_000_000L;
    /** how often a drawn region marks its members' cached immediate geometry used (well within RawMeshCache's 3 s) */
    private static final long TOUCH_NANOS = 1_000_000_000L;
    /** {@link #strike}: hold-out time of the second strike, strikes forgotten after this long in a region */
    private static final long HOLD_NANOS = 500_000_000L, FORGIVE_NANOS = 30_000_000_000L;
    /** build time spent in frame {@link #budgetFrame}, all kinds */
    private static long budgetFrame = Long.MIN_VALUE, budgetSpent;

    private final RetainedCache<T> cache;
    /** region merging switch of this kind (rtm.cfg) */
    public boolean enabled = true;
    public final int size, height;

    /** statistics: region draws, members not drawn on their own, regions found changed, builds, build ns, rechecks over a region */
    public long regionDraws, covered, invalid, builds, buildNanos, rechecks, sharedShadow, overlayDraws, overlayCovered;
    /** why regions were made again / members left: the indices of {@link #why} */
    static final int WHY_DRAW_REFUSED = 0, WHY_MESH_GONE = 1, WHY_MEMBER_RECORD = 2, WHY_SIGNATURE = 3, WHY_LIGHT = 4,
            WHY_DREW_DIFFERENTLY = 5, WHY_REMOVED = 6, WHY_NOT_STABLE = 7, WHY_CHANGED_BEFORE_BUILD = 8, WHY_STATE = 9,
            WHY_HELD_OUT = 10, WHY_PASS1_NOT_STABLE = 11, WHY_PASS1_OTHER_LIGHT = 12, WHY_PASS1_NOT_ELIGIBLE = 13,
            WHY_NOT_ELIGIBLE = 14;
    /**
     * statistics, by the WHY_ indices: draw refused, mesh gone, member record / stability, signature, light, drew
     * differently, removed, not stable / not eligible, changed before the build, state before the call not the recorded
     * one, held out (changed often), pass 1 record not stable yet, pass 1 record of another light, pass 1 record not
     * eligible, record not eligible
     */
    public final long[] why = new long[WHY_NOT_ELIGIBLE + 1];

    static final class Member<T extends BlockEntity> {
        final T obj;
        final RetainedCache.Entry entry;
        final RetainedCache.Holder holder;
        LegacyDrawRecorder.Record rec, overlay;
        long sig;
        int light;

        Member(T obj, RetainedCache.Holder holder, RetainedCache.Entry entry) {
            this.obj = obj;
            this.holder = holder;
            this.entry = entry;
        }
    }

    static final class Region<T extends BlockEntity> {
        final long key;
        final int shadow, ox, oy, oz;
        final ArrayList<Member<T>> members = new ArrayList<>(), candidates = new ArrayList<>();
        RegionBake.Mesh mesh;
        /** the pass 1 records of its members (RetainedCache#OVERLAYS) in the same frame, drawn in pass 1, or null */
        RegionBake.Mesh overlay;
        long overlayFrame = Long.MIN_VALUE, overlayPass = Long.MIN_VALUE;
        boolean dirty;
        long lastChange, lastUsed, touched = Long.MIN_VALUE / 2;
        long checkedFrame = Long.MIN_VALUE, drawnFrame = Long.MIN_VALUE, drawnPass = Long.MIN_VALUE;
        /**
         * the modelview the mesh was drawn with in {@link #drawnFrame} / {@link #drawnPass}; the overlay is drawn with the
         * same. Each member's section derives the camera transform from its own block position, so two members give
         * modelviews differing in the last bits, and the pass 1 calls come in another order (back to front): the overlay
         * drawn under the member that came first there would z-fight the mesh drawn under the first of pass 0
         */
        final Matrix4f drawnMv = new Matrix4f();
        boolean valid;

        Region(long key, int shadow, int ox, int oy, int oz) {
            this.key = key;
            this.shadow = shadow;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
        }
    }

    @SuppressWarnings("unchecked")
    private final Map<Long, Region<T>>[] regions = new Map[]{new HashMap<>(), new HashMap<>()};
    private Level level;
    private long lastSweep;

    SectionStore(RetainedCache<T> cache, int size, int height) {
        this.cache = cache;
        this.size = Math.max(1, size);
        this.height = Math.max(0, height);
    }

    /** every region freed (switch turned off, level left) */
    public void clear() {
        for (Map<Long, Region<T>> m : this.regions) {
            for (Region<T> g : m.values()) drop(g);
            m.clear();
        }
    }

    private static <T extends BlockEntity> void drop(Region<T> g) {
        RegionBake.free(g.mesh);
        g.mesh = null;
        RegionBake.free(g.overlay);
        g.overlay = null;
        for (Member<T> m : g.members) release(m.entry, g);
        for (Member<T> m : g.candidates) release(m.entry, g);
        g.members.clear();
        g.candidates.clear();
    }

    private static void release(RetainedCache.Entry e, Region<?> g) {
        if (e.region == g) {
            if (e.rec != null) e.rec.regionBound = false;
            e.region = null;
            e.baked = false;
            e.overlay = null;
        }
    }

    private void checkLevel() {
        Level now = Minecraft.getInstance().level;
        if (now != this.level) {
            this.clear();
            this.level = now;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> Region<T> regionOf(RetainedCache.Entry e) {
        return (Region<T>) e.region;
    }

    /**
     * the call of member {@code e} (baked into its region) for pass 0: true = its region is drawn this pass (drawn now if
     * this is the first member called), so the call need not draw; false = draw it on its own. {@code shadowPass}: the
     * Iris shadow pass (drawn once there as well)
     */
    boolean covered(T obj, RetainedCache.Entry e, double x, double y, double z, float pt, long now, boolean shadowPass) {
        Region<T> g = regionOf(e);
        if (g == null || g.mesh == null) return false;
        this.checkLevel();
        if (e.region != g) return false;
        this.sweep(now);
        if (e.region != g || g.mesh == null) return false;
        long frame = VehicleRenderCache.frame;
        if (g.checkedFrame != frame) {
            g.checkedFrame = frame;
            g.valid = this.validate(g, pt, now);
        }
        if (!g.valid) return false;
        long pass = shadowPass ? -1L : LegacyGL.blockEntityPasses;
        if (g.drawnFrame != frame || g.drawnPass != pass) {
            BlockPos p = obj.getBlockPos();
            RegionBake.modelviewAt(x + (g.ox - p.getX()), y + (g.oy - p.getY()), z + (g.oz - p.getZ()), g.drawnMv);
            if (!RegionBake.draw(g.mesh, g.drawnMv)) {
                g.valid = false;
                this.why[WHY_DRAW_REFUSED]++;
                this.invalidate(g, now);
                return false;
            }
            g.drawnFrame = frame;
            g.drawnPass = pass;
            g.lastUsed = now;
            this.regionDraws++;
        }
        this.covered++;
        return true;
    }

    /** member {@code e}'s region was validated and drawn in the current pass (main view / Iris shadow pass) */
    boolean drawnThisPass(RetainedCache.Entry e, boolean shadowPass) {
        Region<T> g = regionOf(e);
        long frame = VehicleRenderCache.frame;
        return g != null && g.mesh != null && g.valid && g.checkedFrame == frame && g.drawnFrame == frame
                && g.drawnPass == (shadowPass ? -1L : LegacyGL.blockEntityPasses) && e.region == g;
    }

    /**
     * the pass 1 call of member {@code e0} (its pass 0 entry) whose pass 1 record is baked into the region: true = the
     * region's overlay mesh is drawn in this pass (drawn now if this is the first member called), false = draw it on its
     * own. Only after the region drew pass 0 in the same pass (validated this frame), with the modelview it drew pass 0
     * with ({@link Region#drawnMv}).
     */
    boolean drawOverlay(RetainedCache.Entry e0, boolean shadowPass) {
        Region<T> g = regionOf(e0);
        if (g == null || g.overlay == null || !g.valid || e0.region != g) return false;
        long frame = VehicleRenderCache.frame;
        long pass = shadowPass ? -1L : LegacyGL.blockEntityPasses;
        if (g.checkedFrame != frame || g.drawnFrame != frame || g.drawnPass != pass) return false;
        if (g.overlayFrame != frame || g.overlayPass != pass) {
            if (!RegionBake.draw(g.overlay, g.drawnMv)) {
                g.valid = false;
                this.why[WHY_DRAW_REFUSED]++;
                this.invalidate(g, System.nanoTime());
                return false;
            }
            g.overlayFrame = frame;
            g.overlayPass = pass;
            this.overlayDraws++;
        }
        this.overlayCovered++;
        return true;
    }

    /** member {@code e0}'s pass 1 recheck (recorded only) drew the same as its baked overlay ({@code r}), or not */
    void overlayRecorded(RetainedCache.Entry e0, LegacyDrawRecorder.Record r, boolean same, long now) {
        Region<T> g = regionOf(e0);
        if (g == null || !e0.baked) return;
        if (same && r != null) {
            e0.overlay = r;
            for (Member<T> m : g.members) {
                if (m.entry == e0) m.overlay = r;
            }
            return;
        }
        this.why[WHY_DREW_DIFFERENTLY]++;
        strike(e0, now);
        this.invalidate(g, now);
    }

    /** every member as its replay would find it; false = the region is made again */
    private boolean validate(Region<T> g, float pt, long now) {
        if (!RegionBake.live(g.mesh)) {
            this.why[WHY_MESH_GONE]++;
            this.invalidate(g, now);
            return false;
        }
        for (Member<T> m : g.members) {
            if (!this.stillSame(m, g, pt)) {
                strike(m.entry, now);
                this.invalidate(g, now);
                return false;
            }
        }
        if (now - g.touched >= TOUCH_NANOS) {
            // the members' cached immediate geometry (RawMeshCache, Iris) is in use while the region stands for their
            // replays: kept, so a recheck of a member finds the same meshes and draws the same
            g.touched = now;
            for (Member<T> m : g.members) RegionBake.keepAlive(m.rec, now);
        }
        return true;
    }

    private boolean stillSame(Member<T> m, Region<T> g, float pt) {
        RetainedCache.Entry e = m.entry;
        if (m.obj.isRemoved() || m.obj.getLevel() != this.level || e.region != g || e.rec != m.rec || !RetainedCache.stable(e)) return this.why(WHY_MEMBER_RECORD);
        if (this.cache.signatureOf(m.obj, m.holder, pt) != m.sig) return this.why(WHY_SIGNATURE);
        // the pass 1 record baked with it is still the one its pass 1 would replay (and it draws no other)
        if (RetainedCache.OVERLAYS && RetainedCache.overlayOf(m.obj, m.holder, g.shadow) != e.overlay) return this.why(WHY_MEMBER_RECORD);
        return LevelRenderer.getLightColor(this.level, m.obj.getBlockPos()) == m.light || this.why(WHY_LIGHT);
    }

    /**
     * {@code e} made its region be made again (it changed / drew differently / was not stable at the build): held out of
     * regions for {@link #HOLD_NANOS} doubled per strike (up to 64 times), so one object that keeps changing (an animated
     * part, a flickering light) is drawn on its own and its neighbours stay merged. Strikes are forgotten after it stood
     * in a region for {@link #FORGIVE_NANOS}.
     */
    private static void strike(RetainedCache.Entry e, long now) {
        if (e.bakedAt != Long.MIN_VALUE && now - e.bakedAt >= FORGIVE_NANOS) e.strikes = 0;
        e.bakedAt = Long.MIN_VALUE;
        if (e.strikes++ == 0) return; // the first change is let through (a placed torch, a connected wire)
        e.heldOutUntil = now + (HOLD_NANOS << Math.min(e.strikes - 1, 7));
    }

    private boolean why(int i) {
        this.why[i]++;
        return false;
    }

    /** the region is not drawn any more: its members draw on their own and wait to be baked again */
    void invalidate(Region<?> region, long now) {
        @SuppressWarnings("unchecked") Region<T> g = (Region<T>) region;
        this.invalid++;
        RegionBake.free(g.mesh);
        g.mesh = null;
        RegionBake.free(g.overlay);
        g.overlay = null;
        g.valid = false;
        for (Member<T> m : g.members) {
            m.entry.baked = false;
            m.entry.overlay = null;
            if (m.entry.region == g) g.candidates.add(m);
        }
        g.members.clear();
        g.dirty = true;
        g.lastChange = now;
    }

    /** member {@code e} of a region ran its call (recheck, changed, ...): its new record, or none */
    void recorded(RetainedCache.Entry e, LegacyDrawRecorder.Record r, boolean sameOut, long now) {
        Region<T> g = regionOf(e);
        if (g == null) return;
        if (e.baked) {
            if (sameOut && r != null) {
                // drew the same: the region's copy stays right
                for (Member<T> m : g.members) {
                    if (m.entry == e) m.rec = r;
                }
                return;
            }
            this.why[WHY_DREW_DIFFERENTLY]++;
            strike(e, now);
            this.invalidate(g, now);
        } else {
            g.dirty = true;
            g.lastChange = now;
        }
    }

    /** {@code e} was replayed in pass 0 from a stable record: it joins the region of its block, or builds it when due */
    void offer(T obj, RetainedCache.Holder h, RetainedCache.Entry e, int shadow, float pt, long now) {
        this.checkLevel();
        if (this.level == null || obj.getLevel() != this.level) return;
        Region<T> g = regionOf(e);
        if (g == null) {
            if (RetainedCache.overlaysPass0(obj, h, shadow, e.sig)) return;
            if (e.ineligible == e.rec || !RegionBake.eligible(e.rec)) {
                e.ineligible = e.rec;
                return;
            }
            if (now < e.heldOutUntil) return;
            BlockPos p = obj.getBlockPos();
            int s = this.size;
            int cx = Math.floorDiv(p.getX(), s), cz = Math.floorDiv(p.getZ(), s);
            long key;
            int oy;
            if (this.height == 0) {
                key = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
                oy = p.getY();
            } else {
                int cy = Math.floorDiv(p.getY(), this.height);
                key = ((long) (cx & 0x3FFFFF) << 42) | ((long) (cz & 0x3FFFFF) << 20) | (cy & 0xFFFFFL);
                oy = cy * this.height;
            }
            Map<Long, Region<T>> map = this.regions[shadow];
            g = map.get(key);
            if (g == null) map.put(key, g = new Region<>(key, shadow, cx * s, oy, cz * s));
            g.candidates.add(new Member<>(obj, h, e));
            e.region = g;
            e.baked = false;
            g.dirty = true;
            g.lastChange = now;
            g.lastUsed = now;
        }
        if (!e.baked && e.rec != null) {
            // a region of two or more is coming: the record waits for it instead of taking video memory for a bake of its
            // own (with a full budget no region could be made)
            boolean bound = g.members.size() + g.candidates.size() >= 2 || solo(e.rec);
            if (bound && !e.rec.regionBound) LegacyDrawRecorder.dropBake(e.rec);
            e.rec.regionBound = bound;
        }
        g.lastUsed = now;
        if (!e.baked && g.dirty && now - g.lastChange >= SETTLE_NANOS) this.build(g, pt, now);
        this.sweep(now);
    }

    /** the region's mesh made from its members and candidates that are stable and unchanged now */
    private void build(Region<T> g, float pt, long now) {
        long frame = VehicleRenderCache.frame;
        if (budgetFrame != frame) {
            budgetFrame = frame;
            budgetSpent = 0L;
        }
        if (budgetSpent >= BUDGET_NANOS) return;
        long t0 = System.nanoTime();
        try {
            ArrayList<Member<T>> ok = this.bakeableMembers(g, pt, now);
            RegionBake.free(g.mesh);
            g.mesh = null;
            g.members.clear();
            g.candidates.clear();
            g.valid = false;
            g.dirty = false;
            if (ok.size() < 2 && (ok.isEmpty() || !solo(ok.get(0).rec))) {
                // one object gains nothing: drawn on its own, the region waits for another
                g.candidates.addAll(ok);
                for (Member<T> m : ok) m.entry.baked = false;
                if (ok.isEmpty()) this.regions[g.shadow].remove(g.key);
                return;
            }
            LegacyDrawRecorder.Record[] recs = new LegacyDrawRecorder.Record[ok.size()];
            int[] pos = new int[ok.size() * 3];
            for (int i = 0; i < recs.length; ++i) {
                Member<T> m = ok.get(i);
                recs[i] = m.rec;
                BlockPos p = m.obj.getBlockPos();
                pos[i * 3] = p.getX();
                pos[i * 3 + 1] = p.getY();
                pos[i * 3 + 2] = p.getZ();
            }
            RegionBake.Mesh mesh = RegionBake.bake(recs, pos, recs.length, g.ox, g.oy, g.oz);
            if (mesh == null) {
                // video memory limit / upload failure: on their own, tried again later
                retryLater(g, ok, now);
                return;
            }
            // the region draws them: no second copy of their vertices (before the overlay bake, whose budget they free)
            for (Member<T> m : ok) LegacyDrawRecorder.dropBake(m.rec);
            // the pass 1 records in the same frame, moved there by the same computation (the same depth as pass 0)
            int overlays = 0;
            for (Member<T> m : ok) {
                if (m.overlay != null) overlays++;
            }
            RegionBake.Mesh overlay = null;
            if (overlays > 0) {
                overlay = bakeOverlay(g, ok, pos, overlays);
                if (overlay == null) {
                    RegionBake.free(mesh);
                    retryLater(g, ok, now);
                    return;
                }
            }
            this.install(g, ok, mesh, overlay, now);
        } finally {
            long dt = System.nanoTime() - t0;
            budgetSpent += dt;
            this.buildNanos += dt;
        }
    }

    /** the members and candidates of the region that can be baked now; the others leave it */
    private ArrayList<Member<T>> bakeableMembers(Region<T> g, float pt, long now) {
        ArrayList<Member<T>> all = new ArrayList<>(g.members.size() + g.candidates.size());
        all.addAll(g.members);
        all.addAll(g.candidates);
        ArrayList<Member<T>> ok = new ArrayList<>(all.size());
        HashMap<Long, Integer> texParams = new HashMap<>();
        HashMap<Long, Integer> texParams1 = new HashMap<>();
        for (Member<T> m : all) {
            if (this.bakeable(m, g, pt, now, texParams, texParams1)) {
                ok.add(m);
            } else {
                release(m.entry, g);
            }
        }
        return ok;
    }

    /**
     * {@code m} can be baked into the region now (its record, overlay, signature and light taken into the member);
     * false = it leaves the region (counted in {@link #why}, struck when it changed)
     */
    private boolean bakeable(Member<T> m, Region<T> g, float pt, long now, HashMap<Long, Integer> texParams, HashMap<Long, Integer> texParams1) {
        RetainedCache.Entry e = m.entry;
        if (m.obj.isRemoved() || m.obj.getLevel() != this.level || e.region != g) return this.why(WHY_REMOVED);
        if (now < e.heldOutUntil) return this.why(WHY_HELD_OUT);
        if (!RetainedCache.stable(e) || e.ineligible == e.rec || !RegionBake.eligible(e.rec)) {
            // not stable now: leaves, offers itself again once it is
            if (e.rec != null && e.ineligible != e.rec && RetainedCache.stable(e)) e.ineligible = e.rec;
            this.why[RetainedCache.stable(e) ? WHY_NOT_ELIGIBLE : WHY_NOT_STABLE]++;
            if (!RetainedCache.stable(e)) strike(e, now);
            return false;
        }
        long sig = this.cache.signatureOf(m.obj, m.holder, pt);
        int light = LevelRenderer.getLightColor(this.level, m.obj.getBlockPos());
        if (sig != e.sig || light != RegionBake.inLight(e.rec)) {
            this.why[WHY_CHANGED_BEFORE_BUILD]++;
            strike(e, now);
            return false;
        }
        if (RetainedCache.overlaysPass0(m.obj, m.holder, g.shadow, sig)) {
            // draws over itself in pass 1 and that is not baked with it (RetainedCache#overlaysPass0): on its own
            return this.why(WHY_PASS1_NOT_STABLE);
        }
        LegacyDrawRecorder.Record ov = RetainedCache.overlayOf(m.obj, m.holder, g.shadow);
        if (ov != null && (RegionBake.inLight(ov) != light || !RegionBake.eligible(ov, true) || !RegionBake.texOpsAgree(texParams1, ov))) {
            // its pass 1 record cannot be baked with it (another light, not eligible): on its own
            boolean otherLight = RegionBake.inLight(ov) != light;
            if (!otherLight) e.ineligible = e.rec;
            return this.why(otherLight ? WHY_PASS1_OTHER_LIGHT : WHY_PASS1_NOT_ELIGIBLE);
        }
        if (!RegionBake.texOpsAgree(texParams, e.rec)) {
            // sets a texture parameter to another value than a member before it: drawn on its own
            e.ineligible = e.rec;
            return this.why(WHY_NOT_STABLE);
        }
        m.rec = e.rec;
        m.overlay = ov;
        m.sig = sig;
        m.light = light;
        return true;
    }

    /** the region could not be baked: its members draw on their own and wait as candidates for the next build */
    private static <T extends BlockEntity> void retryLater(Region<T> g, ArrayList<Member<T>> ok, long now) {
        g.candidates.addAll(ok);
        for (Member<T> m : ok) m.entry.baked = false;
        g.dirty = true;
        g.lastChange = now;
    }

    /** the pass 1 records of the members that have one, baked in the frame of the region's mesh; null = failed */
    private static <T extends BlockEntity> RegionBake.Mesh bakeOverlay(Region<T> g, ArrayList<Member<T>> ok, int[] pos, int overlays) {
        LegacyDrawRecorder.Record[] recs1 = new LegacyDrawRecorder.Record[overlays];
        int[] pos1 = new int[overlays * 3];
        int j = 0;
        for (int i = 0; i < ok.size(); ++i) {
            Member<T> m = ok.get(i);
            if (m.overlay == null) continue;
            recs1[j] = m.overlay;
            System.arraycopy(pos, i * 3, pos1, j * 3, 3);
            j++;
        }
        return RegionBake.bake(recs1, pos1, overlays, g.ox, g.oy, g.oz, true);
    }

    /** the baked meshes become the region's, its members those baked into them */
    private void install(Region<T> g, ArrayList<Member<T>> ok, RegionBake.Mesh mesh, RegionBake.Mesh overlay, long now) {
        g.mesh = mesh;
        g.overlay = overlay;
        g.members.addAll(ok);
        for (Member<T> m : ok) {
            m.entry.baked = true;
            m.entry.bakedAt = now;
            m.entry.overlay = m.overlay;
            if (m.overlay != null) LegacyDrawRecorder.dropBake(m.overlay);
        }
        g.checkedFrame = Long.MIN_VALUE;
        g.drawnFrame = Long.MIN_VALUE;
        g.overlayFrame = Long.MIN_VALUE;
        g.lastUsed = now;
        this.builds++;
    }

    /** {@code r} is worth a region of its own ({@link #SOLO_MIN_DRAWS}) */
    private static boolean solo(LegacyDrawRecorder.Record r) {
        return SOLO_MIN_DRAWS > 0 && r != null && r.draws() >= SOLO_MIN_DRAWS;
    }

    /** regions nothing drew or joined for {@link #DROP_NANOS} are freed (once a second) */
    private void sweep(long now) {
        if (now - this.lastSweep < 1_000_000_000L) return;
        this.lastSweep = now;
        for (Map<Long, Region<T>> map : this.regions) {
            for (Iterator<Region<T>> it = map.values().iterator(); it.hasNext(); ) {
                Region<T> g = it.next();
                if (now - Math.max(g.lastUsed, g.lastChange) > DROP_NANOS) {
                    drop(g);
                    it.remove();
                }
            }
        }
    }
}
