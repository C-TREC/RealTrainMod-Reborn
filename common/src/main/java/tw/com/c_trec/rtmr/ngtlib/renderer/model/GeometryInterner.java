package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * identical geometry of pack models is stored once. The arrays of
 * {@link PackedGeometry} (the vertex / texture coordinate values of a model and the per-group face arrays) are
 * immutable once built, so two models whose arrays have equal contents - the same model file shipped by several packs
 * under different names or paths, the variants of a car that copy one bogie file - can use the same array objects.
 * Only the arrays are shared: every model keeps its own PolygonModel, GroupObjects, FaceLists and its own inflated
 * Face / Vertex objects (PackedGeometry's vObj / tObj), so scripts that change a model still change only that model.
 * Equality is checked element by element (Arrays.equals), never by hash alone.
 * <p>
 * Entries are weak: arrays no model uses any more (sets replaced by a pack reload) are collected.
 * -Drtm.mem.dedupe=false turns it off (every model keeps its own arrays, the previous behaviour).
 */
@Environment(EnvType.CLIENT)
public final class GeometryInterner {
    private static final Logger LOGGER = LoggerFactory.getLogger("RTM memory");
    public static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("rtm.mem.dedupe"));

    static final AtomicLong SHARED = new AtomicLong(), SHARED_BYTES = new AtomicLong(), UNIQUE = new AtomicLong(),
            UNIQUE_BYTES = new AtomicLong();

    private GeometryInterner() {
    }

    private static final class Key<T> extends WeakReference<T> {
        final int hash;

        Key(T referent, int hash, ReferenceQueue<? super T> q) {
            super(referent, q);
            this.hash = hash;
        }

        @Override
        public int hashCode() {
            return this.hash;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key<?> k) || k.hash != this.hash) return false;
            Object a = this.get(), b = k.get();
            return a != null && b != null && contentEquals(a, b);
        }
    }

    private static final ReferenceQueue<Object> QUEUE = new ReferenceQueue<>();
    private static final Map<Key<Object>, Key<Object>> MAP = new HashMap<>();

    private static boolean contentEquals(Object a, Object b) {
        if (a.getClass() != b.getClass()) return false;
        if (a instanceof int[] x) return Arrays.equals(x, (int[]) b);
        if (a instanceof short[] x) return Arrays.equals(x, (short[]) b);
        if (a instanceof PackedGeometry.Packed x) return x.contentEquals((PackedGeometry.Packed) b);
        return false;
    }

    private static int contentHash(Object a) {
        if (a instanceof int[] x) return Arrays.hashCode(x) * 31 + 1;
        if (a instanceof short[] x) return Arrays.hashCode(x) * 31 + 2;
        return ((PackedGeometry.Packed) a).contentHash() * 31 + 3;
    }

    private static long bytes(Object a) {
        if (a instanceof int[] x) return 16L + 4L * x.length;
        if (a instanceof short[] x) return 16L + 2L * x.length;
        return ((PackedGeometry.Packed) a).bytes();
    }

    /** the array / Packed with these contents that is already stored, else {@code value} itself (stored now) */
    @SuppressWarnings("unchecked")
    static <T> T intern(T value) {
        if (value == null || !ENABLED) return value;
        int hash = contentHash(value);
        synchronized (MAP) {
            Object stale;
            while ((stale = QUEUE.poll()) != null) {
                MAP.remove(stale);
            }
            Key<Object> probe = new Key<>(value, hash, QUEUE);
            Key<Object> existing = MAP.get(probe);
            if (existing != null) {
                Object v = existing.get();
                if (v != null) {
                    probe.clear();
                    SHARED.incrementAndGet();
                    SHARED_BYTES.addAndGet(bytes(value));
                    return (T) v;
                }
                MAP.remove(existing);
            }
            MAP.put(probe, probe);
            UNIQUE.incrementAndGet();
            UNIQUE_BYTES.addAndGet(bytes(value));
            return value;
        }
    }

    public static void logSummary(String when) {
        if (!ENABLED) return;
        LOGGER.info("[RTM memory] geometry dedupe ({}): {} arrays shared ({} MB not stored twice), {} unique ({} MB)",
                when, SHARED.get(), SHARED_BYTES.get() >> 20, UNIQUE.get(), UNIQUE_BYTES.get() >> 20);
    }
}
