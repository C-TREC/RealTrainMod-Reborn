package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;

/**
 * port (perf, RenderPerf.iriscache): immediate tessellator geometry (NGTTessellator#draw: signs, poles, ... drawn from
 * client arrays every frame) while an Iris shader pack draws the level. There every such draw builds the mesh again:
 * large faces split for the shadow map (LegacyGL.Mesh), the Iris extended vertex format (tangents, mid texture
 * coordinates) filled per vertex, a fresh upload. The same input (the raw vertex data, its attribute flags and the
 * current normal the mesh starts with) gives the same vertex data, so after the second identical draw within
 * {@link #KEEP_NANOS} the built mesh is kept as a static mesh and drawn again for that input (the same LegacyGL.draw, the
 * fixed-function state of the moment, as the immediate draw would). Input seen once only (geometry that changes every
 * frame) is built every time as before. Entries unused for {@link #KEEP_NANOS} are freed. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class RawMeshCache {
    private RawMeshCache() {
    }

    static final long KEEP_NANOS = 3_000_000_000L;
    private static final int MAX_ENTRIES = 4096;
    /** raw ints of one draw above which nothing is cached (8 ints per vertex) */
    private static final int MAX_RAW = 8 * 16384;

    private static final class Key {
        final int glMode, flags, count, hash;
        final float nx, ny, nz;
        final int[] raw;

        Key(int glMode, int flags, int count, int hash, float nx, float ny, float nz, int[] raw) {
            this.glMode = glMode;
            this.flags = flags;
            this.count = count;
            this.hash = hash;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
            this.raw = raw;
        }

        @Override
        public int hashCode() {
            return this.hash;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Key k)) return false;
            return k.hash == this.hash && k.glMode == this.glMode && k.flags == this.flags && k.count == this.count
                    && Float.compare(k.nx, this.nx) == 0 && Float.compare(k.ny, this.ny) == 0 && Float.compare(k.nz, this.nz) == 0
                    && Arrays.equals(k.raw, 0, k.count * 8, this.raw, 0, this.count * 8);
        }
    }

    private static final class Entry {
        LegacyGL.StaticMesh mesh;
        long lastUse;
    }

    private static final HashMap<Key, Entry> MAP = new HashMap<>();
    private static long lastSweep;
    public static long HITS, BUILT, MISSES;
    /** the entry the last {@link #lookup} found or made (null: not cached), for LegacyDrawRecorder */
    static Object last;

    /** port (perf, vehicle render replay): entries a replayed record drew are in use */
    static void touch(java.util.List<Object> entries, long now) {
        for (Object o : entries) {
            if (o instanceof Entry e) e.lastUse = now;
        }
    }

    /** the mesh for this input if cached, or null: then the caller builds it and passes it to {@link #offer} */
    static Object lookup(int glMode, int[] raw, int count, int flags, float nx, float ny, float nz, long now) {
        last = null;
        if (count * 8 > MAX_RAW) return null;
        int h = glMode * 31 + flags;
        h = h * 31 + count;
        h = h * 31 + Float.floatToIntBits(nx);
        h = h * 31 + Float.floatToIntBits(ny);
        h = h * 31 + Float.floatToIntBits(nz);
        for (int i = 0, n = count * 8; i < n; ++i) h = h * 31 + raw[i];
        Key probe = new Key(glMode, flags, count, h, nx, ny, nz, raw);
        sweep(now);
        Entry e = MAP.get(probe);
        if (e == null) {
            MISSES++;
            if (MAP.size() < MAX_ENTRIES) {
                Entry ne = new Entry();
                ne.lastUse = now;
                MAP.put(new Key(glMode, flags, count, h, nx, ny, nz, Arrays.copyOf(raw, count * 8)), ne);
                last = ne;
            }
            return null;
        }
        e.lastUse = now;
        last = e;
        if (e.mesh != null && !e.mesh.isClosed()) {
            HITS++;
            return e.mesh;
        }
        return e; // seen before: build it as a static mesh this time
    }

    /** the static mesh built for an input {@link #lookup} returned an entry for */
    static void store(Object entry, LegacyGL.StaticMesh mesh) {
        if (entry instanceof Entry e && mesh != null) {
            if (e.mesh != null) e.mesh.close();
            e.mesh = mesh;
            BUILT++;
        }
    }

    private static void sweep(long now) {
        if (now - lastSweep < 1_000_000_000L) return;
        lastSweep = now;
        for (Iterator<Entry> it = MAP.values().iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (now - e.lastUse > KEEP_NANOS) {
                if (e.mesh != null) e.mesh.close();
                it.remove();
            }
        }
    }

    /** frees everything (shader pack change, resource reload) */
    public static void clear() {
        for (Entry e : MAP.values()) {
            if (e.mesh != null) e.mesh.close();
        }
        MAP.clear();
    }

    public static int size() {
        return MAP.size();
    }
}
