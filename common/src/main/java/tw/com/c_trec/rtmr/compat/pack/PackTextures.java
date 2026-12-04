package tw.com.c_trec.rtmr.compat.pack;

import tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.LoadThreads;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GLCapabilities;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * port (user decision 2026-11-14): add-on pack textures without a frame hitch.
 * <p>
 * 1.12 / before: the first {@code bindTexture} of a model texture created a SimpleTexture, which read the PNG from the
 * pack zip, decoded it and uploaded it, all on the render thread (an 8192x8192 texture froze the game for seconds).
 * Now (pack textures only, see {@link #isAsyncCandidate}):
 * <ol>
 * <li>{@code NGTUtilClient.bindTexture} registers an {@link AsyncPackTexture} under the same name in the vanilla
 *     TextureManager (render thread, like before);</li>
 * <li>a decoder thread (at most 2, below normal priority, LoadThreads) reads and decodes it
 *     with SimpleTexture.TextureImage#load, the very code SimpleTexture used (same NativeImage, same .mcmeta);</li>
 * <li>{@link #pump()} (start of every frame, render thread) uploads it in row slices within a time budget per frame
 *     (-Drtm.texture.uploadBudgetMs, default 2) into a texture prepared like SimpleTexture#doLoad: TextureUtil.prepareImage
 *     (level 0, RGBA) + NativeImage.upload with the same blur / clamp, no mipmaps;</li>
 * <li>until the last row is uploaded the texture's id is the placeholder: a 1x1 transparent texture, and LegacyGL does
 *     not draw a mesh while it is bound with GL_TEXTURE_2D on (= the textured parts are left out for those frames).</li>
 * </ol>
 * -Drtm.texture.async=false restores the synchronous load (before / after measurements).
 */
@Environment(EnvType.CLIENT)
public final class PackTextures {
    public static final boolean ASYNC = !"false".equals(System.getProperty("rtm.texture.async"));
    /** dev: -Drtm.texture.trace=<location> logs the stack of the first bind of that texture */
    private static final String TRACE = System.getProperty("rtm.texture.trace");
    private static final long BUDGET_NS = (long) (Double.parseDouble(System.getProperty("rtm.texture.uploadBudgetMs", "2")) * 1.0E6);
    /** while a blocking preload runs (model pack load window, nothing to draw but the title screen) */
    private static final long PRELOAD_BUDGET_NS = (long) (Double.parseDouble(System.getProperty("rtm.texture.preloadBudgetMs", "30")) * 1.0E6);
    /** bytes per glTexSubImage2D slice */
    private static final int SLICE_BYTES = Integer.getInteger("rtm.texture.sliceKB", 2048) * 1024;
    /** decoded images waiting for their upload: decoders wait above this (off-heap memory) */
    private static final long PENDING_LIMIT = Long.getLong("rtm.texture.pendingMB", 768L) << 20;
    static final int DECODE_THREADS_MAX = 2;
    private static final int DECODE_THREADS = Math.max(1, Math.min(DECODE_THREADS_MAX, Runtime.getRuntime().availableProcessors() / 4));

    private static final ThreadPoolExecutor DECODE;

    static {
        DECODE = new ThreadPoolExecutor(DECODE_THREADS, DECODE_THREADS, 30L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(),
                LoadThreads.factory("RTM texture decode", true));
        DECODE.allowCoreThreadTimeOut(true);
    }

    /** a decoded image (or the failure) for the render thread */
    private record Decoded(AsyncPackTexture tex, int serial, NativeImage image, boolean blur, boolean clamp, Throwable error) {
        long bytes() {
            return this.image == null ? 0L : (long) this.image.getWidth() * this.image.getHeight() * this.image.format().components();
        }
    }

    private static final ConcurrentLinkedQueue<Decoded> READY = new ConcurrentLinkedQueue<>();
    private static final AtomicLong PENDING_BYTES = new AtomicLong();
    // ---- render thread ----
    private static final ArrayDeque<Decoded> QUEUE = new ArrayDeque<>();
    private static Decoded current;
    private static int currentId = -1;
    private static int currentRow;
    private static int placeholder = -1;
    /** the last texture bound while still loading: target of glTexParameteri calls the placeholder receives */
    private static AsyncPackTexture lastPending;
    private static final ConcurrentLinkedQueue<Runnable> RENDER_TASKS = new ConcurrentLinkedQueue<>();
    private static volatile boolean clientReady;
    private static volatile int blockingPreloads;

    // ---- statistics ----
    private static final AtomicLong REQUESTED = new AtomicLong();
    private static final AtomicLong COMPLETED = new AtomicLong();
    private static final AtomicLong FAILED = new AtomicLong();
    private static final AtomicLong DECODE_NS = new AtomicLong();
    private static long uploadedBytes;
    private static long maxPumpNs;
    private static long liveBytes;

    /** names of model / sign / rollsign textures seen while building model sets (preload) */
    private static final Set<ResourceLocation> PRELOAD_NAMES = ConcurrentHashMap.newKeySet();

    private PackTextures() {
    }

    // ------------------------------------------------------------------ binding

    /**
     * The GL id {@code NGTUtilClient.bindTexture} binds for an (already Minecraft-sanitized) location. Textures that are
     * not pack textures, and every texture with -Drtm.texture.async=false, load as before (TextureManager#getTexture).
     */
    public static int bindId(ResourceLocation rl) {
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        AbstractTexture t = tm.getTexture(rl, null);
        if (t == null) {
            if (TRACE != null && TRACE.equals(rl.toString())) RTMCore.LOGGER.info("[textures] first bind of {}", rl, new Throwable("trace"));
            // bbmodel support: an image embedded in a .bbmodel (rtm:bbmodel/...) is made from its kept PNG
            AbstractTexture embedded = tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModelTextures.create(rl);
            if (embedded != null) {
                tm.register(rl, embedded);
                return embedded.getId();
            }
            if (!isAsyncCandidate(rl)) return tm.getTexture(rl).getId();
            t = new AsyncPackTexture(rl);
            tm.register(rl, t);
        }
        if (t instanceof AsyncPackTexture a && a.realId == -1) {
            lastPending = a;
            return placeholderId();
        }
        return t.getId();
    }

    /** pack textures (served by the add-on pack bridge) load in the background; GUI textures stay synchronous */
    public static boolean isAsyncCandidate(ResourceLocation rl) {
        if (!ASYNC) return false;
        String path = rl.getPath();
        if (!path.endsWith(".png") || path.startsWith("textures/gui/")) return false;
        return RTMPackSource.resources().serves(rl);
    }

    /** the shared 1x1 transparent placeholder (render thread) */
    public static int placeholderId() {
        if (placeholder == -1) {
            int id = TextureUtil.generateTextureId();
            TextureUtil.prepareImage(id, 0, 1, 1);
            NativeImage img = new NativeImage(1, 1, true);
            img.setPixelRGBA(0, 0, 0);
            img.upload(0, 0, 0, 0, 0, 1, 1, false, false, false, true);
            placeholder = id;
            LegacyGL.placeholderTexture = id;
            LegacyGL.placeholderTexParameter = PackTextures::deferTexParameter;
        }
        return placeholder;
    }

    /** glTexParameteri while the placeholder is bound (LegacyGL): remembered for the texture it stands in for */
    private static void deferTexParameter(int pname, int param) {
        AsyncPackTexture a = lastPending;
        if (a == null || a.realId != -1) return;
        int[] p = a.deferredParams;
        if (p != null) {
            for (int i = 0; i < p.length; i += 2) {
                if (p[i] == pname) {
                    p[i + 1] = param;
                    return;
                }
            }
            int[] q = java.util.Arrays.copyOf(p, p.length + 2);
            q[p.length] = pname;
            q[p.length + 1] = param;
            a.deferredParams = q;
        } else {
            a.deferredParams = new int[]{pname, param};
        }
    }

    // ------------------------------------------------------------------ loading

    /** AsyncPackTexture#load (TextureManager#register, resource reload): render thread */
    static void request(AsyncPackTexture tex, ResourceManager rm) {
        int serial = ++tex.serial;
        tex.failed = false;
        tex.requestedAt = System.nanoTime();
        REQUESTED.incrementAndGet();
        ResourceLocation rl = tex.location;
        DECODE.execute(() -> decode(tex, serial, rm, rl));
    }

    private static void decode(AsyncPackTexture tex, int serial, ResourceManager rm, ResourceLocation rl) {
        try {
            while (PENDING_BYTES.get() > PENDING_LIMIT && tex.serial == serial) {
                Thread.sleep(5L);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (tex.serial != serial) return; // released / reloaded meanwhile
        long t0 = System.nanoTime();
        // the code SimpleTexture#load used on the render thread: resource lookup, .mcmeta, NativeImage.read
        Decoded d;
        try {
            d = VanillaDecode.decode(tex, serial, rm, rl);
        } catch (Throwable e) {
            if (e instanceof VirtualMachineError) throw (VirtualMachineError) e;
            READY.add(new Decoded(tex, serial, null, false, false, e));
            return;
        }
        DECODE_NS.addAndGet(System.nanoTime() - t0);
        PENDING_BYTES.addAndGet(d.bytes());
        READY.add(d);
    }

    /**
     * Start of every frame (GameRenderer#render HEAD): uploads decoded images in row slices until the frame's budget is
     * used (at least one step per frame, so every texture finishes).
     */
    public static void pump() {
        if (!clientReady && Minecraft.getInstance().getOverlay() == null) clientReady = true;
        Runnable task;
        while ((task = RENDER_TASKS.poll()) != null) task.run();
        Decoded d;
        while ((d = READY.poll()) != null) QUEUE.add(d);
        if (current == null && QUEUE.isEmpty()) return;
        long start = System.nanoTime();
        long budget = blockingPreloads > 0 ? PRELOAD_BUDGET_NS : BUDGET_NS;
        int activeTexture = GlStateManager._getActiveTexture();
        if (activeTexture != GL13.GL_TEXTURE0) GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        try {
            do {
                if (current == null) {
                    if (!startNext()) break;
                    continue;
                }
                if (current.tex.serial != current.serial) {
                    abortCurrent();
                    continue;
                }
                NativeImage img = current.image;
                int w = img.getWidth();
                int h = img.getHeight();
                int rows = Math.max(1, SLICE_BYTES / (w * img.format().components()));
                int n = Math.min(rows, h - currentRow);
                GlStateManager._bindTexture(currentId);
                // = NativeImage#upload(0, 0, 0, 0, 0, w, h, blur, clamp, false, true) of SimpleTexture#doLoad, n rows at a time
                img.upload(0, 0, currentRow, 0, currentRow, w, n, current.blur, current.clamp, false, false);
                currentRow += n;
                uploadedBytes += (long) n * w * img.format().components();
                if (currentRow >= h) finishCurrent();
            } while (System.nanoTime() - start < budget);
        } finally {
            if (activeTexture != GL13.GL_TEXTURE0) GlStateManager._activeTexture(activeTexture);
        }
        long took = System.nanoTime() - start;
        if (took > maxPumpNs) maxPumpNs = took;
    }

    private static boolean startNext() {
        Decoded d = QUEUE.poll();
        if (d == null) return false;
        if (d.tex.serial != d.serial) {
            closeImage(d);
            return true;
        }
        if (d.error != null) {
            fail(d);
            return true;
        }
        current = d;
        currentRow = 0;
        currentId = TextureUtil.generateTextureId();
        // SimpleTexture#doLoad: TextureUtil.prepareImage(getId(), 0, w, h)
        TextureUtil.prepareImage(currentId, 0, d.image.getWidth(), d.image.getHeight());
        return true;
    }

    private static void finishCurrent() {
        Decoded d = current;
        AsyncPackTexture tex = d.tex;
        long bytes = d.bytes();
        closeImage(d);
        current = null;
        int old = tex.realId;
        tex.realId = currentId;
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisPbr.track(currentId, tex); // port (fix): Iris finds the PBR maps of this id
        currentId = -1;
        if (old != -1) {
            TextureUtil.releaseTextureId(old); // resource reload: the previous image stayed bound until now
            liveBytes -= tex.bytes;
        }
        tex.bytes = bytes;
        liveBytes += tex.bytes;
        if (tex.deferredFilter != null) {
            boolean[] f = tex.deferredFilter;
            tex.deferredFilter = null;
            tex.setFilter(f[0], f[1]);
        }
        if (tex.deferredParams != null) {
            int[] p = tex.deferredParams;
            tex.deferredParams = null;
            GlStateManager._bindTexture(tex.realId);
            for (int i = 0; i < p.length; i += 2) {
                GlStateManager._texParameter(GL11.GL_TEXTURE_2D, p[i], p[i + 1]);
            }
        }
        COMPLETED.incrementAndGet();
        if (tex.bytes >= (32L << 20)) {
            RTMCore.LOGGER.info("[textures] {} ({} MB) ready {} ms after the request", tex.location, tex.bytes >> 20,
                    (System.nanoTime() - tex.requestedAt) / 1000000L);
        }
    }

    private static void abortCurrent() {
        closeImage(current);
        current = null;
        if (currentId != -1) {
            TextureUtil.releaseTextureId(currentId);
            currentId = -1;
        }
    }

    private static void closeImage(Decoded d) {
        if (d.image != null) {
            PENDING_BYTES.addAndGet(-d.bytes());
            d.image.close();
        }
    }

    /** as TextureManager#loadTexture for an IOException: warning, the missing texture registered under the name */
    private static void fail(Decoded d) {
        FAILED.incrementAndGet();
        d.tex.failed = true;
        RTMCore.LOGGER.warn("Failed to load texture: {}", d.tex.location, d.error);
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        if (tm.getTexture(d.tex.location, null) == d.tex) {
            tm.register(d.tex.location, MissingTextureAtlasSprite.getTexture()); // closes d.tex
        }
    }

    /** AsyncPackTexture#releaseId: an upload in progress of that texture is dropped (render thread) */
    static void dropUpload(AsyncPackTexture tex) {
        if (current != null && current.tex == tex) abortCurrent();
        if (lastPending == tex) lastPending = null;
    }

    static void onReleased(AsyncPackTexture tex) {
        liveBytes -= tex.bytes;
        tex.bytes = 0L;
    }

    /** loads waiting for a decode or an upload */
    public static boolean isBusy() {
        return current != null || !QUEUE.isEmpty() || !READY.isEmpty() || DECODE.getActiveCount() > 0 || !DECODE.getQueue().isEmpty();
    }

    public static String stats() {
        return String.format("requested %d, completed %d, failed %d, decode %d ms total, uploaded %d MB, live %d MB, max pump %.2f ms, pending %d MB, placeholder draws skipped %d",
                REQUESTED.get(), COMPLETED.get(), FAILED.get(), DECODE_NS.get() / 1000000L, uploadedBytes >> 20, liveBytes >> 20,
                maxPumpNs / 1.0E6, PENDING_BYTES.get() >> 20, LegacyGL.placeholderSkipped());
    }

    public static void resetMaxPump() {
        maxPumpNs = 0L;
    }

    // ------------------------------------------------------------------ preload (rtm.cfg Model / preloadTextures)

    /** a model / sign / rollsign texture name (any thread, while model sets are built) */
    public static void notePreload(ResourceLocation rl) {
        if (rl != null) PRELOAD_NAMES.add(PackPaths.toMinecraft(rl));
    }

    public interface PreloadProgress {
        void update(int done, int total, String label);
    }

    private static volatile String overBudgetNotice;
    private static final Object PRELOAD_LOCK = new Object();

    /** chat notice once: the preload left textures out (null = nothing to say) */
    public static Object[] takeNotice() {
        String s = overBudgetNotice;
        if (s == null) return null;
        overBudgetNotice = null;
        String[] a = s.split(",");
        return new Object[]{"rtm.texpreload.over_budget", a[0], a[1], a[2]};
    }

    /** option switched on in game, or after a pack reload: preload in the background */
    public static void preloadInBackground() {
        if (!RTMConfig.preloadTextures || !ASYNC) return;
        Thread t = new Thread(() -> preload(false, null), "RTM texture preload");
        t.setDaemon(true);
        t.setPriority(LoadThreads.PRIORITY);
        t.start();
    }

    /**
     * Decodes and uploads every model / sign / rollsign texture of the built model sets (not on the render thread).
     * {@code blocking}: from the model pack load thread, returns when all are uploaded (the load window stays open
     * meanwhile and the upload budget per frame is larger).
     */
    public static void preload(boolean blocking, PreloadProgress progress) {
        synchronized (PRELOAD_LOCK) {
            try {
                preload0(blocking, progress);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Throwable t) {
                if (t instanceof VirtualMachineError) throw (VirtualMachineError) t;
                RTMCore.LOGGER.error("[texpreload] failed", t);
            }
        }
    }

    private static void preload0(boolean blocking, PreloadProgress progress) throws Exception {
        long t0 = System.nanoTime();
        // the client's first resource load must be done (the bridge pack is in the resource manager, frames are drawn)
        long waitUntil = System.currentTimeMillis() + 600000L;
        while (!clientReady) {
            if (System.currentTimeMillis() > waitUntil) {
                RTMCore.LOGGER.warn("[texpreload] the client did not finish loading in 10 minutes; textures load on first use");
                return;
            }
            if (progress != null) progress.update(0, 0, "Waiting for Minecraft to load");
            Thread.sleep(100L);
        }
        long waited = System.nanoTime() - t0;
        Minecraft mc = Minecraft.getInstance();
        ResourceManager rm = mc.getResourceManager();
        // candidates and their size from the PNG header (no decode)
        List<ResourceLocation> names = new ArrayList<>(new LinkedHashSet<>(PRELOAD_NAMES));
        names.sort(java.util.Comparator.comparing(ResourceLocation::toString));
        List<ResourceLocation> chosen = new ArrayList<>();
        long total = 0L;
        long chosenBytes = 0L;
        int candidates = 0;
        long budget = preloadBudget();
        for (ResourceLocation rl : names) {
            if (!isAsyncCandidate(rl)) continue;
            long bytes = pngBytes(rm, rl);
            if (bytes < 0L) continue; // missing: loads (and fails) on first use as before
            ++candidates;
            total += bytes;
            if (chosenBytes + bytes <= budget) {
                chosen.add(rl);
                chosenBytes += bytes;
            }
        }
        if (chosen.size() < candidates) {
            RTMCore.LOGGER.warn("[texpreload] the model textures need {} MB of video memory, more than the preload budget of {} MB: {} of {} preloaded, the rest load on first use",
                    total >> 20, budget >> 20, chosen.size(), candidates);
            overBudgetNotice = (total >> 20) + "," + (budget >> 20) + "," + (candidates - chosen.size());
        }
        // register on the render thread (TextureManager is not thread safe)
        CompletableFuture<List<AsyncPackTexture>> registered = new CompletableFuture<>();
        RENDER_TASKS.add(() -> {
            try {
                TextureManager tm = mc.getTextureManager();
                List<AsyncPackTexture> out = new ArrayList<>();
                for (ResourceLocation rl : chosen) {
                    AbstractTexture t = tm.getTexture(rl, null);
                    if (t == null) {
                        t = new AsyncPackTexture(rl);
                        tm.register(rl, t);
                    }
                    if (t instanceof AsyncPackTexture a) out.add(a);
                }
                registered.complete(out);
            } catch (Throwable t) {
                registered.completeExceptionally(t);
            }
        });
        if (blocking) ++blockingPreloads;
        try {
            List<AsyncPackTexture> list = registered.get();
            int done = 0;
            while (true) {
                done = 0;
                for (AsyncPackTexture a : list) {
                    if (a.realId != -1 || a.failed) ++done;
                }
                if (progress != null) progress.update(done, list.size(), "Preloading textures");
                if (done >= list.size()) break;
                Thread.sleep(blocking ? 20L : 200L);
            }
            RTMCore.LOGGER.info("[texpreload] {} textures ({} MB) ready in {} ms ({} ms waiting for the client first); {} of {} model textures preloaded",
                    list.size(), chosenBytes >> 20, (System.nanoTime() - t0) / 1000000L, waited / 1000000L, chosen.size(), candidates);
        } finally {
            if (blocking) --blockingPreloads;
        }
    }

    /** decoded size (w * h * 4) from the PNG header, -1 when it cannot be read */
    private static long pngBytes(ResourceManager rm, ResourceLocation rl) {
        Optional<Resource> r = rm.getResource(rl);
        if (r.isEmpty()) return -1L;
        try (InputStream in = r.get().open()) {
            byte[] h = in.readNBytes(24);
            if (h.length < 24 || (h[0] & 0xFF) != 0x89 || h[1] != 'P' || h[2] != 'N' || h[3] != 'G') return 0L;
            long w = ((h[16] & 0xFFL) << 24) | ((h[17] & 0xFF) << 16) | ((h[18] & 0xFF) << 8) | (h[19] & 0xFF);
            long ht = ((h[20] & 0xFFL) << 24) | ((h[21] & 0xFF) << 16) | ((h[22] & 0xFF) << 8) | (h[23] & 0xFF);
            return w * ht * 4L;
        } catch (IOException e) {
            return -1L;
        }
    }

    private static volatile long vramBudget = -1L;

    /**
     * Video memory the preload may fill: -Drtm.texture.preloadBudgetMB, else half the dedicated video memory
     * (GL_NVX_gpu_memory_info) or half the free texture memory (GL_ATI_meminfo), else 2 GiB.
     */
    private static long preloadBudget() throws Exception {
        Long prop = Long.getLong("rtm.texture.preloadBudgetMB");
        if (prop != null) return prop << 20;
        if (vramBudget < 0L) {
            CompletableFuture<Long> f = new CompletableFuture<>();
            RENDER_TASKS.add(() -> {
                long b = 2048L << 20;
                try {
                    GLCapabilities caps = GL.getCapabilities();
                    if (caps.GL_NVX_gpu_memory_info) {
                        b = (GL11.glGetInteger(0x9047) & 0xFFFFFFFFL) * 1024L / 2L; // GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX (KB)
                    } else if (caps.GL_ATI_meminfo) {
                        int[] v = new int[4];
                        GL11.glGetIntegerv(0x87FC, v); // TEXTURE_FREE_MEMORY_ATI (KB)
                        b = (v[0] & 0xFFFFFFFFL) * 1024L / 2L;
                    }
                    while (GL11.glGetError() != GL11.GL_NO_ERROR) {
                    }
                } catch (Throwable t) {
                    RTMCore.LOGGER.warn("[texpreload] video memory query failed", t);
                }
                f.complete(b);
            });
            vramBudget = f.get();
            RTMCore.LOGGER.info("[texpreload] budget {} MB of video memory", vramBudget >> 20);
        }
        return vramBudget;
    }

    /** SimpleTexture.TextureImage is protected: a subclass may use it */
    private static final class VanillaDecode extends SimpleTexture {
        private VanillaDecode() {
            super(null);
        }

        static Decoded decode(AsyncPackTexture tex, int serial, ResourceManager rm, ResourceLocation rl) throws IOException {
            TextureImage ti = TextureImage.load(rm, rl);
            ti.throwIfError();
            NativeImage image = ti.getImage();
            TextureMetadataSection meta = ti.getTextureMetadata();
            // SimpleTexture#load: blur / clamp from the .mcmeta, else false / false
            boolean blur = meta != null && meta.isBlur();
            boolean clamp = meta != null && meta.isClamp();
            return new Decoded(tex, serial, image, blur, clamp, null);
        }
    }
}
