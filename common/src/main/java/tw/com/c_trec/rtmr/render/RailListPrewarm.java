package tw.com.c_trec.rtmr.render;

import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.rtm.modelpack.modelset.ModelSetRail;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.render.RailPartsRendererBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;

import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * port (perf, user decision 2026-12-05): the static display list of a rail (its renderRailStatic, or the parts of a rail
 * without a script) is compiled the first time the rail is drawn. A rail core that was never on screen since its chunk
 * loaded therefore compiles in the frame that first shows it: turning the camera, or enabling a shader pack (its shadow
 * pass draws the rails all around), compiled many at once (hundreds of milliseconds). After the level is rendered, the
 * loaded rail cores whose lists are missing are compiled here in turns, within {@link #budgetMs} per frame on average
 * (one compile may take longer: the time is carried over), with the same inputs as the first draw would use; nothing is
 * drawn. A rail whose brightness cannot be read yet (neighbouring chunk not loaded) is tried again later. Renderers
 * whose static drawing is not RTM's own (pack renderer classes) are left to their first draw, as before. Render thread
 * only. Settings: rtm.cfg Render/railListPrewarm, railListPrewarmBudgetMs.
 */
@Environment(EnvType.CLIENT)
public final class RailListPrewarm {
    private RailListPrewarm() {
    }

    public static boolean enabled = true;
    public static double budgetMs = 1.0;

    /** statistics: cores done, list compiles, time spent (ns) */
    public static long CORES, COMPILES, NANOS;

    /** a core is tried again after this many frames when it could not be done yet */
    private static final int RETRY_FRAMES = 20;
    /** ... and given up after this many tries (its first draw compiles it, as before) */
    private static final int MAX_TRIES = 150;
    /** carried time is not allowed to grow past this many budgets */
    private static final double MAX_CARRY = 8.0D;

    private static final ConcurrentLinkedQueue<TileEntityLargeRailCore> ADDED = new ConcurrentLinkedQueue<>();
    private static final ArrayDeque<TileEntityLargeRailCore> QUEUE = new ArrayDeque<>();
    private static final ArrayDeque<TileEntityLargeRailCore> LATER = new ArrayDeque<>();
    private static long frame;
    private static double allowance;

    /** a rail core was added to a client level */
    public static void loaded(TileEntityLargeRailCore te) {
        if (enabled) ADDED.add(te);
    }

    /** after the level was rendered */
    public static void frame(float partialTicks) {
        if (!enabled) {
            ADDED.clear();
            QUEUE.clear();
            LATER.clear();
            allowance = 0.0D;
            return;
        }
        frame++;
        for (TileEntityLargeRailCore te; (te = ADDED.poll()) != null; ) {
            te.prewarmTries = 0;
            QUEUE.add(te);
        }
        if (frame % RETRY_FRAMES == 0) {
            QUEUE.addAll(LATER);
            LATER.clear();
        }
        if (QUEUE.isEmpty()) {
            allowance = 0.0D;
            return;
        }
        double budget = Math.max(0.0D, budgetMs) * 1.0E6D;
        allowance = Math.min(allowance + budget, budget * MAX_CARRY);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || allowance <= 0.0D) return;
        boolean section = false;
        try {
            while (allowance > 0.0D && !QUEUE.isEmpty()) {
                TileEntityLargeRailCore te = QUEUE.poll();
                if (te.isRemoved() || te.getLevel() != mc.level) continue;
                if (!section) {
                    // as a block entity is drawn (TileEntitySpecialRenderer): the lists record, nothing is drawn
                    LegacyGL.begin(new Matrix4f(), false);
                    MinecraftForgeClient.setRenderPass(0);
                    section = true;
                }
                long t0 = System.nanoTime();
                long c0 = RailPartsRendererBase.STATIC_COMPILES;
                int r = prewarm(te, partialTicks);
                long dt = System.nanoTime() - t0;
                allowance -= dt;
                NANOS += dt;
                COMPILES += RailPartsRendererBase.STATIC_COMPILES - c0;
                if (r == DONE) {
                    CORES++;
                } else if (r == AGAIN && ++te.prewarmTries < MAX_TRIES) {
                    LATER.add(te);
                }
            }
        } finally {
            if (section) {
                MinecraftForgeClient.setRenderPass(-1);
                LegacyGL.end();
                LegacyGL.restoreVanillaState();
            }
        }
    }

    private static final int DONE = 0, AGAIN = 1, SKIP = 2;

    private static int prewarm(TileEntityLargeRailCore te, float partialTicks) {
        te.checkPackGeneration();
        if (!te.isLoaded()) return AGAIN;
        ModelSetRail modelSet = te.getResourceState().getResourceSet();
        if (modelSet == null || modelSet.isDummy()) return AGAIN;
        RailPartsRendererBase[] renderers = new RailPartsRendererBase[te.subRails.size() + 1];
        if (!(modelSet.modelObj.renderer instanceof RailPartsRendererBase main)) return SKIP;
        renderers[0] = main;
        for (int i = 0; i < te.subRails.size(); ++i) {
            ResourceStateRail state = te.subRails.get(i);
            ModelSetRail sub = state.getResourceSet();
            if (sub == null || sub.isDummy()) return AGAIN;
            if (!(sub.modelObj.renderer instanceof RailPartsRendererBase r)) return SKIP;
            renderers[i + 1] = r;
        }
        for (RailPartsRendererBase r : renderers) {
            if (!r.canPrewarmStaticDisplayList()) return SKIP;
        }
        boolean done = true;
        // the order of RenderLargeRail: the main rail, then the sub rails
        for (int i = 0; i < renderers.length; ++i) {
            done &= renderers[i].prewarmStaticDisplayList(te, i, partialTicks);
        }
        if (!done) return AGAIN;
        for (int i = 0; i < renderers.length; ++i) {
            if (!GLHelper.isValid(te.glLists[i])) return AGAIN;
        }
        return DONE;
    }

    /** statistics since the last call: cores, compiles, ms */
    public static String stats() {
        String s = String.format(java.util.Locale.ROOT, "on=%b budget=%.2fms queued=%d later=%d cores=%d compiles=%d ms=%.1f",
                enabled, budgetMs, QUEUE.size() + ADDED.size(), LATER.size(), CORES, COMPILES, NANOS / 1e6);
        CORES = COMPILES = NANOS = 0L;
        return s;
    }
}
