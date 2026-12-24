package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import com.mojang.blaze3d.systems.RenderSystem;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.IModelNGT;
import jp.ngt.rtm.RTMConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.ref.Cleaner;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * the arrays of a packed model ({@link PackedGeometry}) are released from
 * the heap once the model's geometry is on the GPU, and read back when something needs them again.
 * <p>
 * A model is a candidate from the moment it is packed ({@link #notePacked}): most models of a large pack set are never
 * drawn in a session, and one that is drawn is drawn by its display lists after the first time. A background thread
 * ("RTM geometry release") writes the arrays of a candidate that has not
 * been read for {@link #DELAY_MS} to a spill file of this process and drops them from the heap. Every reader of the
 * arrays (rendering when a list is compiled again - F3+T, a pack reload, another material or Parts of the same model -,
 * inflation for scripts / collision / outlines, the culling bounds) gets them back first: read from the spill file and
 * checked (CRC32), the exact same values, so everything behaves as if they had never left. Models that are drawn
 * without a display list every frame, or whose lists keep being rebuilt, are read all the time and therefore stay.
 * The models of the objects around the player are read back ahead of their first drawing, off the render thread
 * ({@code ModelWarmup}).
 * <p>
 * Kept in the heap: what is not in these arrays - the inflated Face / Vertex objects of groups that scripts, collision
 * parts, ActionParts outlines or rail renderers read (they hold the objects), models that are not packed (OBJ parsed
 * without the fixRTM cache, NGTO / NGTZ, class models), models only ever drawn inside an enclosing display list (rail
 * static lists draw the geometry while they compile and are recompiled when lighting changes), the face counts
 * (size()), and the cached culling bounds.
 * <p>
 * The spill file is {@code <game dir>/rtm-cache/geometry-<pid>.bin} (one per process, deleted on exit; files left by a
 * crashed process are deleted at the next start). If it cannot be written the arrays simply stay in the heap.
 * -Drtm.mem.releaseUploaded=false turns this off; -Drtm.mem.releaseDelay=<seconds> (default 60). With rtm.cfg
 * ModelPack / releaseIdleModelGeometry=false (or -Drtm.mem.releaseIdle=false) only models whose display lists were
 * compiled are candidates ({@link #noteUploaded}).
 */
@Environment(EnvType.CLIENT)
public final class GeometryRelease {
    private static final Logger LOGGER = LoggerFactory.getLogger("RTM memory");
    public static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("rtm.mem.releaseUploaded"));
    static final long DELAY_MS = 1000L * Long.getLong("rtm.mem.releaseDelay", 60L);
    private static final long SWEEP_MS = Math.max(250L, Math.min(5000L, DELAY_MS / 4));

    private static final boolean IDLE_OFF = "false".equalsIgnoreCase(System.getProperty("rtm.mem.releaseIdle"));

    static final AtomicLong RELEASED = new AtomicLong(), RELEASED_BYTES = new AtomicLong(), RESTORED = new AtomicLong(),
            SPILLED_BYTES = new AtomicLong(), RESTORED_ON_RENDER = new AtomicLong(), RESTORE_NANOS_ON_RENDER = new AtomicLong();

    private static final Set<PackedGeometry> CANDIDATES = Collections.newSetFromMap(new WeakHashMap<>());
    private static volatile boolean disabled; // the spill file failed: keep everything in the heap from now on
    private static Thread thread;
    private static RandomAccessFile spillFile;
    private static File file;
    private static final SpillSpace SPACE = new SpillSpace(); // guarded by spillFile
    private static final Cleaner CLEANER = Cleaner.create();

    private GeometryRelease() {
    }

    /** where a model's arrays are in the spill file */
    record Spilled(long offset, int length, long crc) {
    }

    /** whether models that were never drawn give up their arrays too */
    public static boolean releasesIdle() {
        return ENABLED && !IDLE_OFF && !disabled && RTMConfig.releaseIdleModelGeometry;
    }

    /** construct threads: the model's geometry was packed */
    static void notePacked(PackedGeometry geometry) {
        if (!releasesIdle()) return;
        geometry.lastUse = System.currentTimeMillis();
        synchronized (CANDIDATES) {
            CANDIDATES.add(geometry);
        }
        start();
    }

    /** how long arrays nothing reads stay in the heap (milliseconds) */
    public static long delayMillis() {
        return DELAY_MS;
    }

    /**
     * any thread: has the arrays of the model in the heap for its first drawing (read back when they were released)
     * and keeps them for another {@link #delayMillis}. A model whose display lists are compiled is left alone: they
     * draw it.
     */
    public static void prepare(IModelNGT model) {
        if (!ENABLED || model == null) return;
        List<GroupObject> groups = model.getGroupObjects();
        if (groups == null) return;
        PackedGeometry last = null;
        for (int i = 0; i < groups.size(); ++i) {
            GroupObject g = groups.get(i);
            if (g != null && g.faces instanceof PackedGeometry.FaceList list && list.geometry() != last) {
                last = list.geometry();
                if (!last.uploaded) last.data();
            }
        }
    }

    /** render thread: a display list of this model was compiled (Parts) */
    public static void noteUploaded(IModelNGT model) {
        if (!ENABLED || disabled || model == null) return;
        List<GroupObject> groups = model.getGroupObjects();
        if (groups == null) return;
        PackedGeometry last = null;
        for (int i = 0; i < groups.size(); ++i) {
            GroupObject g = groups.get(i);
            if (g != null && g.faces instanceof PackedGeometry.FaceList list && list.geometry() != last) {
                last = list.geometry();
                if (!last.uploaded) {
                    last.lastUse = System.currentTimeMillis();
                    last.uploaded = true;
                    synchronized (CANDIDATES) {
                        CANDIDATES.add(last);
                    }
                    start();
                }
            }
        }
    }

    private static synchronized void start() {
        if (thread != null) return;
        thread = new Thread(GeometryRelease::run, "RTM geometry release");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    private static void run() {
        while (!disabled) {
            try {
                Thread.sleep(SWEEP_MS);
                sweep();
            } catch (InterruptedException e) {
                return;
            } catch (IOException | RuntimeException t) {
                LOGGER.error("[RTM memory] geometry release stopped; models stay in memory", t);
                disabled = true;
            }
        }
    }

    private static void sweep() throws IOException {
        List<PackedGeometry> due = new ArrayList<>();
        long now = System.currentTimeMillis();
        synchronized (CANDIDATES) {
            for (PackedGeometry g : CANDIDATES) {
                if (g.isResident() && now - g.lastUse >= DELAY_MS) due.add(g);
            }
        }
        for (PackedGeometry g : due) {
            g.release();
        }
    }

    // ---- spill file ----

    /**
     * the spill file, opened once. A RandomAccessFile used under its own lock rather than a FileChannel: a thread that
     * is interrupted while reading would close an interruptible channel for every later read.
     */
    private static synchronized RandomAccessFile spillFile() throws IOException {
        if (spillFile == null) {
            File dir = new File(net.minecraft.client.Minecraft.getInstance().gameDirectory, "rtm-cache");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
            File[] old = dir.listFiles((d, n) -> n.startsWith("geometry-") && n.endsWith(".bin"));
            if (old != null) {
                for (File f : old) {
                    // a file another running client still has open cannot be deleted (Windows) and stays
                    if (!f.delete() && f.exists()) LOGGER.debug("[RTM memory] {} is in use", f);
                }
            }
            file = new File(dir, "geometry-" + ProcessHandle.current().pid() + ".bin");
            file.deleteOnExit();
            RandomAccessFile raf = new RandomAccessFile(file, "rw");
            raf.setLength(0L);
            spillFile = raf;
            File f = file;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                synchronized (raf) {
                    try {
                        raf.close();
                    } catch (IOException ignored) {
                        // the JVM is exiting: the file is deleted next whether or not the close worked
                    }
                }
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }, "RTM geometry spill cleanup"));
        }
        return spillFile;
    }

    /** writes the arrays and reads them back to check them; null when that failed (the arrays then stay) */
    static Spilled spill(PackedGeometry.Data data, int vKind, int tKind) {
        if (disabled) return null;
        try {
            byte[] bytes = deflate(data);
            CRC32 crc = new CRC32();
            crc.update(bytes);
            long offset;
            RandomAccessFile raf = spillFile();
            synchronized (raf) {
                offset = SPACE.allocate(bytes.length);
                raf.seek(offset);
                raf.write(bytes);
            }
            Spilled s = new Spilled(offset, bytes.length, crc.getValue());
            // read back: the arrays are dropped only when the file gives them back exactly
            PackedGeometry.Data back = read(s, vKind, tKind);
            if (!back.contentEquals(data)) {
                throw new IOException("spill file returned different data");
            }
            SPILLED_BYTES.addAndGet(bytes.length);
            return s;
        } catch (IOException | RuntimeException t) {
            LOGGER.error("[RTM memory] cannot write the geometry spill file; models stay in memory", t);
            disabled = true;
            return null;
        }
    }

    /** gives the file space of s back once owner, the only reader of it, is no longer reachable */
    static void freeWhenGone(PackedGeometry owner, Spilled s) {
        CLEANER.register(owner, () -> free(s));
    }

    private static void free(Spilled s) {
        RandomAccessFile raf = openedSpillFile(); // open: s was written to it
        synchronized (raf) {
            SPACE.free(s.offset(), s.length());
        }
    }

    static PackedGeometry.Data read(Spilled s, int vKind, int tKind) throws IOException {
        byte[] bytes = new byte[s.length()];
        RandomAccessFile raf = spillFile();
        synchronized (raf) {
            raf.seek(s.offset());
            raf.readFully(bytes);
        }
        CRC32 crc = new CRC32();
        crc.update(bytes);
        if (crc.getValue() != s.crc()) throw new IOException("spill file checksum mismatch");
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new InflaterInputStream(new ByteArrayInputStream(bytes)), 1 << 16))) {
            return PackedGeometry.Data.read(in, vKind, tKind);
        }
    }

    private static byte[] deflate(PackedGeometry.Data data) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream(1 << 16);
        Deflater def = new Deflater(Deflater.BEST_SPEED);
        // buffered: the arrays are written a value at a time, and the deflater takes each write as one input
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new DeflaterOutputStream(raw, def, 1 << 16), 1 << 16))) {
            data.write(out);
        } finally {
            def.end();
        }
        return raw.toByteArray();
    }

    static void noteReleased(PackedGeometry.Data d) {
        long n = RELEASED.incrementAndGet();
        RELEASED_BYTES.addAndGet(d.bytes());
        if (n == 1L || n % 1000L == 0L) LOGGER.info(summary());
    }

    static void noteRestored(PackedGeometry.Data d, long nanos) {
        long n = RESTORED.incrementAndGet();
        if (RenderSystem.isOnRenderThread()) {
            RESTORED_ON_RENDER.incrementAndGet();
            RESTORE_NANOS_ON_RENDER.addAndGet(nanos);
        }
        if (n <= 5L || n % 100L == 0L) LOGGER.info(summary());
    }

    public static String summary() {
        long fileBytes = 0L, freeBytes = 0L;
        RandomAccessFile raf = openedSpillFile();
        if (raf != null) {
            synchronized (raf) {
                fileBytes = SPACE.end();
                freeBytes = SPACE.freeBytes();
            }
        }
        return String.format("[RTM memory] geometry release: %d models released (%d MB of arrays, %d MB written to the spill file, now %d KB long with %d KB free), %d read back (%d on the render thread, %d ms)",
                RELEASED.get(), RELEASED_BYTES.get() >> 20, SPILLED_BYTES.get() >> 20, fileBytes >> 10, freeBytes >> 10,
                RESTORED.get(), RESTORED_ON_RENDER.get(), RESTORE_NANOS_ON_RENDER.get() / 1_000_000L);
    }

    /** null before the first write */
    private static synchronized RandomAccessFile openedSpillFile() {
        return spillFile;
    }
}
