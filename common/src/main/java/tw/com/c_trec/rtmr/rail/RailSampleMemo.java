package tw.com.c_trec.rtmr.rail;

import java.util.ArrayList;
import java.util.List;

/**
 * port (perf, user decision 2026-11-30): the samples {@code RailMapBasic#getRailPos / getRailHeight / getRailYaw /
 * getRailPitch / getRailRoll(split, index)} computed on the client render thread, kept per rail map and split. Rail
 * scripts ask for the same samples every frame (switch rails: LibRenderRail renderRailMapDynamic / renderRailMapStatic,
 * a Bezier evaluation and an atan2 per value); a stored sample is the double / float the same computation returned
 * the first time, and getRailPos still returns a new array per call. The owner ({@code RailMapBasic}) checks the
 * inputs the samples depend on before every use ({@link #matches}) and clears them when one changed.
 * <p>
 * Only the render thread uses it (the server and other client threads compute as before). Memory: at most
 * {@link #SLOTS} splits per rail map, splits up to {@link #MAX_SPLIT}, and {@link #BUDGET} samples over all rail maps;
 * splits unused for {@link #IDLE_TICKS} client ticks are freed when the budget is reached and every
 * {@link #SWEEP_TICKS} ticks. {@code -Drtm.perf.railsamples=false} turns it off.
 */
public final class RailSampleMemo {
    public static final int POS = 1, HEIGHT = 2, YAW = 4, PITCH = 8, ROLL = 16;
    public static final int MAX_SPLIT = 4096;
    static final int SLOTS = 4;
    static final int BUDGET = 1 << 18;
    static final int IDLE_TICKS = 200, SWEEP_TICKS = 600;

    public static boolean enabled = !"false".equals(System.getProperty("rtm.perf.railsamples"));
    /** the client render thread (set from the client tick), null on a dedicated server */
    private static volatile Thread thread;
    private static int tick;
    private static int allocated;
    private static final List<RailSampleMemo> REGISTRY = new ArrayList<>();

    /** client tick (render thread): marks the thread that may use the samples, frees idle ones from time to time */
    public static void onClientTick() {
        if (thread == null) thread = Thread.currentThread();
        if (++tick % SWEEP_TICKS == 0) sweep();
    }

    public static boolean active() {
        return enabled && Thread.currentThread() == thread;
    }

    /** samples stored now (dev statistics) */
    public static int allocatedSamples() {
        return allocated;
    }

    public static final class Split {
        final int split;
        int lastUse;
        public final double[] posA, posB, height;
        public final float[] yaw, pitch, roll;
        private final byte[] have;

        Split(int split) {
            this.split = split;
            int n = split + 1;
            this.posA = new double[n];
            this.posB = new double[n];
            this.height = new double[n];
            this.yaw = new float[n];
            this.pitch = new float[n];
            this.roll = new float[n];
            this.have = new byte[n];
        }

        public boolean has(int index, int what) {
            return (this.have[index] & what) != 0;
        }

        public void set(int index, int what) {
            this.have[index] |= (byte) what;
        }
    }

    private Object lineH, lineV;
    private int startY0, startY1, endY0, endY1, cantEdgeS, cantCenter, cantRandom, cantEdgeE;
    private final Split[] splits = new Split[SLOTS];
    private int next;
    private boolean registered;

    /**
     * true when the stored samples were computed from these inputs (the lines by identity, the rail position values
     * read by the sample computations by bit pattern); otherwise the samples are dropped and the inputs taken over
     */
    public boolean matches(Object lineH, Object lineV, double startY, double endY, float cantEdgeS, float cantCenter,
                           float cantRandom, float cantEdgeE) {
        long sy = Double.doubleToRawLongBits(startY), ey = Double.doubleToRawLongBits(endY);
        int ces = Float.floatToRawIntBits(cantEdgeS), cc = Float.floatToRawIntBits(cantCenter),
                cr = Float.floatToRawIntBits(cantRandom), cee = Float.floatToRawIntBits(cantEdgeE);
        if (this.lineH == lineH && this.lineV == lineV && this.startY0 == (int) sy && this.startY1 == (int) (sy >>> 32)
                && this.endY0 == (int) ey && this.endY1 == (int) (ey >>> 32) && this.cantEdgeS == ces
                && this.cantCenter == cc && this.cantRandom == cr && this.cantEdgeE == cee) {
            return true;
        }
        this.clear();
        this.lineH = lineH;
        this.lineV = lineV;
        this.startY0 = (int) sy;
        this.startY1 = (int) (sy >>> 32);
        this.endY0 = (int) ey;
        this.endY1 = (int) (ey >>> 32);
        this.cantEdgeS = ces;
        this.cantCenter = cc;
        this.cantRandom = cr;
        this.cantEdgeE = cee;
        return false;
    }

    /** the samples of {@code split} (render thread, 0 &lt; split &lt;= MAX_SPLIT), null if the budget is used up */
    public Split split(int split) {
        for (Split s : this.splits) {
            if (s != null && s.split == split) {
                s.lastUse = tick;
                return s;
            }
        }
        int n = split + 1;
        if (allocated + n > BUDGET) {
            sweep();
            if (allocated + n > BUDGET) return null;
        }
        int slot = this.next;
        this.next = (slot + 1) % SLOTS;
        if (this.splits[slot] != null) allocated -= this.splits[slot].split + 1;
        Split s = new Split(split);
        s.lastUse = tick;
        this.splits[slot] = s;
        allocated += n;
        if (!this.registered) {
            this.registered = true;
            REGISTRY.add(this);
        }
        return s;
    }

    private void clear() {
        for (int i = 0; i < SLOTS; ++i) {
            if (this.splits[i] != null) {
                allocated -= this.splits[i].split + 1;
                this.splits[i] = null;
            }
        }
    }

    /** frees the splits not used for IDLE_TICKS ticks; rail maps left without samples leave the registry */
    private static void sweep() {
        int limit = tick - IDLE_TICKS;
        int w = 0;
        for (int r = 0; r < REGISTRY.size(); ++r) {
            RailSampleMemo m = REGISTRY.get(r);
            boolean any = false;
            for (int i = 0; i < SLOTS; ++i) {
                Split s = m.splits[i];
                if (s == null) continue;
                if (s.lastUse - limit < 0) {
                    allocated -= s.split + 1;
                    m.splits[i] = null;
                } else {
                    any = true;
                }
            }
            if (any) {
                REGISTRY.set(w++, m);
            } else {
                m.registered = false;
            }
        }
        for (int r = REGISTRY.size() - 1; r >= w; --r) REGISTRY.remove(r);
    }
}
