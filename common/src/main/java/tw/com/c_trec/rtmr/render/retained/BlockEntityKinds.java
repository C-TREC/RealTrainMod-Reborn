package tw.com.c_trec.rtmr.render.retained;

import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.block.TileEntityPlaceable;
import jp.ngt.rtm.block.tileentity.TileEntityCrossingGate;
import jp.ngt.rtm.block.tileentity.TileEntityMachineBase;
import jp.ngt.rtm.block.tileentity.TileEntityOrnament;
import jp.ngt.rtm.block.tileentity.TileEntityPoint;
import jp.ngt.rtm.block.tileentity.TileEntityRailroadSign;
import jp.ngt.rtm.block.tileentity.TileEntityTurnstile;
import jp.ngt.rtm.electric.TileEntitySignal;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailSwitchCore;
import jp.ngt.rtm.rail.TileEntityTurnTableCore;
import jp.ngt.rtm.rail.util.Point;
import jp.ngt.rtm.rail.util.SwitchType;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.state.ResourceStateWithBlock;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

/**
 * port (perf, retained renderer P1, user decision 2026-12-05): the block entity kinds drawn through a
 * {@link RetainedCache} by the TileEntitySpecialRenderer bridge, in the order decided: ornaments and railroad signs,
 * machines, signals, then rail cores ({@link #RAIL}). Their records are drawn together per 16 x 16 x 16 block
 * section ({@link SectionStore}).
 * <p>
 * The signature of each holds what its renderer and the model's script read (see the survey in the commit):
 * <ul>
 *   <li>all: the data the server sent ({@link TileEntityCustom#renderVersion}), the block state, the blocks next to it
 *       ({@link BlockEpochs}), the model and its data map / colour, and the placement (offset, rotations, scale);</li>
 *   <li>ornaments: the random scale; machines: what MachinePartsRenderer gives scripts (gate bar / light counters,
 *       point state and position, turnstile, redstone power, pitch); signals: the signal, the block direction, the
 *       base block.</li>
 * </ul>
 * Fields the client changes every tick (tick counters, the signboard counter, the flag wave) are not in it: a script
 * that reads them through the renderer (getTick) or reads the time, the camera, the shared data map, or spawns
 * particles / plays sounds is not recorded (LegacyDrawRecorder#volatileInput) and runs every frame as before; one
 * that animates from them otherwise draws differently each time and keeps running as well. Kinds not listed here
 * (signboards, stations, flags, mechanisms, moving machines, effects, paint, markers, miniatures) depend on the time,
 * the camera, the held item or vanilla rendering and are drawn as before.
 */
@Environment(EnvType.CLIENT)
public final class BlockEntityKinds {
    private BlockEntityKinds() {
    }

    /** rtm.cfg Render/replayUnchangedModels, Render/replayRegionMerge (were blockEntityReplay, blockEntityRegionMerge) */
    public static boolean enabled = true, regions = true;

    private static final int RECHECK = Integer.getInteger("rtm.perf.bereplay.recheck", 1000);
    private static final int MAX_RECHECK = Integer.getInteger("rtm.perf.bereplay.maxrecheck", 8000);

    public static final RetainedCache<TileEntityOrnament> ORNAMENT = cache(new Kind<>("ornament") {
        @Override
        long extra(TileEntityOrnament te, long h) {
            return h * 31 + Float.floatToRawIntBits(te.getRandomScale());
        }
    });
    public static final RetainedCache<TileEntityRailroadSign> RAILROAD_SIGN = cache(new Kind<>("railroadSign"));
    public static final RetainedCache<TileEntityMachineBase> MACHINE = cache(new Kind<>("machine") {
        @Override
        long extra(TileEntityMachineBase te, long h) {
            h = h * 31 + (te.isGettingPower ? 1 : 0);
            h = h * 31 + Float.floatToRawIntBits(te.getPitch());
            if (te instanceof TileEntityCrossingGate g) {
                h = h * 31 + g.barMoveCount;
                h = h * 31 + g.lightCount;
            } else if (te instanceof TileEntityPoint p) {
                h = h * 31 + (p.isActivated() ? 1 : 0);
                h = h * 31 + Float.floatToRawIntBits(p.getMove());
            } else if (te instanceof TileEntityTurnstile t) {
                h = h * 31 + (t.canThrough() ? 1 : 0);
            }
            return h;
        }
    });
    public static final RetainedCache<TileEntitySignal> SIGNAL = cache(new Kind<>("signal") {
        @Override
        long extra(TileEntitySignal te, long h) {
            h = h * 31 + te.getSignal();
            h = h * 31 + Float.floatToRawIntBits(te.getBlockDirection());
            ResourceStateWithBlock<?> b = te.getResourceState();
            if (b != null) h = h * 31 + System.identityHashCode(b.getBlockState());
            return h;
        }
    });

    /**
     * rail cores (last in the order decided): the ballast and static rail display lists and the script's dynamic part
     * (turnouts). What the call reads besides the common signature: the sub rails, the display lists and the static render
     * keys they were compiled with, the switch and the movement of each of its points. While a list is to be compiled
     * (shouldRerenderRail / shouldRerenderBlock, a list not made yet, the brightness of a sample still pending) the call
     * runs as before and is not recorded. Turntables (they turn) are not in it.
     */
    public static final RetainedCache<TileEntityLargeRailCore> RAIL = cache(new Kind<>("rail") {
        @Override
        public long signature(TileEntityLargeRailCore te, float partialTicks) {
            // what RenderLargeRail does first every frame (both only raise the refresh flags read below)
            te.checkPackGeneration();
            jp.apple.appleextended.compat.ReplaySyncManager.checkRailModel(te);
            if (te instanceof TileEntityTurnTableCore || !te.isLoaded() || te.shouldRerenderRail || te.shouldRerenderBlock
                    || !jp.ngt.ngtlib.renderer.GLHelper.isValid(te.railBlocks)) {
                return 0L;
            }
            int rails = te.subRails.size() + 1;
            if (te.glLists == null || te.glLists.length != rails) return 0L;
            long h = super.signature(te, partialTicks);
            h = h * 31 + jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.resolveEpoch;
            h = h * 31 + System.identityHashCode(te.railBlocks);
            for (int i = 0; i < rails; ++i) {
                if (!jp.ngt.ngtlib.renderer.GLHelper.isValid(te.glLists[i])) return 0L;
                int key = te.getStaticRenderKey(i);
                if (key == Integer.MIN_VALUE) return 0L; // brightness pending (RailPartsRendererBase)
                h = h * 31 + System.identityHashCode(te.glLists[i]);
                h = h * 31 + key;
                if (i > 0) {
                    ResourceStateRail st = te.subRails.get(i - 1);
                    h = h * 31 + System.identityHashCode(st.getResourceSet());
                    h = h * 31 + System.identityHashCode(st.getDataMap());
                    h = h * 31 + st.getDataMap().version;
                }
            }
            if (te instanceof TileEntityLargeRailSwitchCore sc) {
                SwitchType sw = sc.getSwitch();
                h = h * 31 + System.identityHashCode(sw);
                Point[] points = sw == null ? null : sw.getPoints();
                if (points != null) {
                    for (Point p : points) h = h * 31 + (p == null ? 0 : Float.floatToRawIntBits(p.getMovement()));
                }
            }
            return h == 0L ? 1L : h;
        }
    });

    public static final List<RetainedCache<?>> ALL = List.of(ORNAMENT, RAILROAD_SIGN, MACHINE, SIGNAL, RAIL);

    private static <T extends TileEntityCustom> RetainedCache<T> cache(Kind<T> kind) {
        return new RetainedCache<>(kind, RECHECK, MAX_RECHECK, 16, 16);
    }

    /** dev / diagnosis: -Drtm.perf.bekinds=ornament,machine,... limits the kinds drawn from records (default: all) */
    private static final java.util.Set<String> ONLY = java.util.Arrays.stream(System.getProperty("rtm.perf.bekinds", "").split(","))
            .map(String::trim).filter(s -> !s.isEmpty()).collect(java.util.stream.Collectors.toUnmodifiableSet());

    /** the cache that draws {@code te}, or null (drawn as before) */
    @SuppressWarnings("unchecked")
    public static <T extends BlockEntity> RetainedCache<T> cacheFor(T te) {
        if (!enabled) return null;
        RetainedCache<?> c;
        if (te instanceof TileEntityOrnament) c = ORNAMENT;
        else if (te instanceof TileEntityMachineBase) c = MACHINE;
        else if (te instanceof TileEntitySignal) c = SIGNAL;
        else if (te instanceof TileEntityRailroadSign) c = RAILROAD_SIGN;
        else if (te instanceof TileEntityLargeRailCore && !(te instanceof TileEntityTurnTableCore)) c = RAIL;
        else return null;
        if (!ONLY.isEmpty() && !ONLY.contains(c.kind.name())) return null;
        return (RetainedCache<T>) c;
    }

    /**
     * P2: the pass 0 call of {@code te} is covered by a region already drawn in this pass and needs no legacy section
     * (see {@link RetainedCache#skipSection}); connectors (insulators, wires) are drawn through WiringRenderCache
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean skipSection(BlockEntity te, float partialTicks) {
        RetainedCache c = te instanceof jp.ngt.rtm.electric.TileEntityConnectorBase ? tw.com.c_trec.rtmr.render.WiringRenderCache.CACHE : cacheFor(te);
        return c != null && c.skipSection(te, partialTicks);
    }

    /** P2: the pass 1 call of {@code te} replays a stable record without draws and need not be queued ({@link RetainedCache#skipEmptyPass1}) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean skipEmptyPass1(BlockEntity te, float partialTicks) {
        RetainedCache c = te instanceof jp.ngt.rtm.electric.TileEntityConnectorBase ? tw.com.c_trec.rtmr.render.WiringRenderCache.CACHE : cacheFor(te);
        return c != null && c.skipEmptyPass1(te, partialTicks);
    }

    /** the switches of rtm.cfg (RenderConfig) */
    public static void configure(boolean replay, boolean merge) {
        enabled = replay;
        regions = merge;
        for (RetainedCache<?> c : ALL) {
            c.enabled = replay;
            if (!merge && c.sections.enabled && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) c.sections.clear();
            c.sections.enabled = merge;
        }
    }

    /** statistics of every kind, per frame over {@code frames} frames */
    public static String stats(double frames) {
        StringBuilder sb = new StringBuilder();
        for (RetainedCache<?> c : ALL) sb.append(sb.length() == 0 ? "" : " || ").append(c.stats(frames));
        return sb.toString();
    }

    public static void resetStats() {
        for (RetainedCache<?> c : ALL) c.resetStats();
    }

    /** a kind of TileEntityCustom: the common signature, {@link #extra} per kind */
    private static class Kind<T extends TileEntityCustom> implements RetainedKind<T> {
        private final String name;

        Kind(String name) {
            this.name = name;
        }

        long extra(T te, long h) {
            return h;
        }

        @Override
        public String name() {
            return this.name;
        }

        @Override
        public RetainedCache.Holder holder(T te) {
            return te.retainedRender instanceof RetainedCache.Holder h ? h : null;
        }

        @Override
        public void holder(T te, RetainedCache.Holder h) {
            te.retainedRender = h;
        }

        @Override
        public long signature(T te, float partialTicks) {
            long h = te.renderVersion;
            h = h * 31 + System.identityHashCode(te.getBlockState());
            h = h * 31 + BlockEpochs.at(te.getBlockPos());
            if (te instanceof IResourceSelector<?> sel) {
                ResourceState<?> st = sel.getResourceState();
                if (st != null) {
                    h = h * 31 + System.identityHashCode(st.getResourceSet());
                    h = h * 31 + System.identityHashCode(st.getDataMap());
                    h = h * 31 + st.getDataMap().version;
                    h = h * 31 + st.color;
                }
            }
            if (te instanceof TileEntityPlaceable p) {
                h = h * 31 + Float.floatToRawIntBits(p.getOffsetX());
                h = h * 31 + Float.floatToRawIntBits(p.getOffsetY());
                h = h * 31 + Float.floatToRawIntBits(p.getOffsetZ());
                h = h * 31 + Float.floatToRawIntBits(p.getScale());
                h = h * 31 + Float.floatToRawIntBits(p.getRotation());
                h = h * 31 + Float.floatToRawIntBits(p.getRotationX());
                h = h * 31 + Float.floatToRawIntBits(p.getRotationZ());
            }
            h = this.extra(te, h);
            return h == 0L ? 1L : h;
        }
    }
}
