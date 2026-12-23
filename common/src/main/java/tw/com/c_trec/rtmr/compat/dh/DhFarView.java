package tw.com.c_trec.rtmr.compat.dh;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.DhApiEventRegister;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockColorOverrideEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockStateWrapperCreatedEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiChunkProcessingEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Distant Horizons side of the far view: while DH turns a chunk into LOD data it asks, block by block, whether a
 * mod wants another block there (DhApiChunkProcessingEvent, run on DH's threads, on the client or on a server running
 * DH). RTM rail blocks have no model of their own (the rail core draws them), so they would go into the LODs as faint
 * strips; they go in as the block of their rail's ballast ({@link RailFarViewBlocks}), gravel when their rail is not
 * known. RTM model blocks (poles, signals ...) go in as air: RTMR draws those models itself (FarMeshes / DhFarModels).
 * Only loaded with Distant Horizons installed (DistantHorizonsCompat).
 */
final class DhFarView {
    private static boolean errorLogged;

    private DhFarView() {
    }

    static void register() {
        DhApiEventRegister.on(DhApiChunkProcessingEvent.class, new RailBlocks());
        DhApiEventRegister.on(DhApiBlockColorOverrideEvent.class, new RailColors());
        DhApiEventRegister.on(DhApiBlockStateWrapperCreatedEvent.class, new ColorableBlocks());
        // the level DH draws (client): where far models go (DhFarModels)
        DhApiEventRegister.on(com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderSetupEvent.class,
                new com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderSetupEvent() {
                    @Override
                    public void beforeSetup(DhApiEventParam<com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam> event) {
                        if (event.value.clientLevelWrapper != null) DhFarModels.rendered = event.value.clientLevelWrapper;
                    }
                });
        // RTM models drawn into DH's far view (client; never fired on a server)
        DhApiEventRegister.on(com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent.class, new DhFarMeshDraw());
        RTMCore.LOGGER.info("[RTM] Distant Horizons {} (API {}.{}): rails shown in the far view", DhApi.getModVersion(),
                DhApi.getApiMajorVersion(), DhApi.getApiMinorVersion());
    }

    private static final Map<BlockState, Boolean> MODEL_BLOCKS = new ConcurrentHashMap<>();

    /** a block of an RTM model: one drawn by its block entity's renderer only (RTM's model blocks are invisible blocks) */
    static boolean modelBlock(BlockState state) {
        Boolean b = MODEL_BLOCKS.get(state);
        if (b == null) {
            b = state.getBlock() instanceof jp.ngt.ngtlib.block.BlockContainerCustom
                    && state.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE;
            MODEL_BLOCKS.put(state, b);
        }
        return b;
    }

    /** DH's render distance in blocks (its LOD chunk radius), 2048 when it cannot be read */
    static int rangeBlocks() {
        try {
            Integer chunks = DhApi.Delayed.configs.graphics().chunkRenderDistance().getValue();
            if (chunks != null && chunks > 0) return chunks * 16;
        } catch (LinkageError | RuntimeException e) {
            if (!errorLogged) {
                errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: Distant Horizons' render distance could not be read, 2048 blocks are used (reported once)", e);
            }
        }
        return 2048;
    }

    /** per DH thread: the thin rail block just made air (x, y, z, 1), whose next block down becomes its ballast */
    private static final ThreadLocal<int[]> UNDER = ThreadLocal.withInitial(() -> new int[4]);

    /** DH asks once per block state whether mods may change its LOD colour: rail blocks and ballast blocks may */
    private static final class ColorableBlocks extends DhApiBlockStateWrapperCreatedEvent {
        @Override
        public void blockStateWrapperCreated(DhApiEventParam<EventParam> event) {
            try {
                if (event.value.getBlockStateWrapper().getWrappedMcObject() instanceof BlockState state
                        && (state.getBlock() instanceof BlockLargeRailBase || RailFarViewBlocks.BALLASTS.contains(state.getBlock()))) {
                    event.value.setAllowApiColorOverride(true);
                }
            } catch (LinkageError | RuntimeException e) {
                if (!errorLogged) {
                    errorLogged = true;
                    RTMCore.LOGGER.warn("[RTM] far view of rails: a block could not be made colourable (reported once)", e);
                }
            }
        }
    }

    private static final class RailBlocks extends DhApiChunkProcessingEvent {
        /** DH's wrapper of each ballast block, per level wrapper (DH makes them per level) */
        private final Map<IDhApiLevelWrapper, Map<BlockState, IDhApiBlockStateWrapper>> wrappers = new ConcurrentHashMap<>();

        @Override
        public void blockOrBiomeChangedDuringChunkProcessing(DhApiEventParam<EventParam> event) {
            if (!RTMConfig.distantHorizonsFarView) return;
            EventParam p = event.value;
            try {
                if (p.currentBlock == null || !(p.currentBlock.getWrappedMcObject() instanceof BlockState state)) return;
                int x = (p.chunkX << 4) + p.relativeBlockPosX, z = (p.chunkZ << 4) + p.relativeBlockPosZ;
                int[] under = UNDER.get();
                if (!(state.getBlock() instanceof BlockLargeRailBase) && modelBlock(state)) {
                    // an RTM model (pole, signal, machine ...): drawn by RTMR (FarMeshes, or DhFarModels' boxes),
                    // not as a block of the LODs (DH would make a column of the block's own colour there)
                    p.setBlockOverride(DhApi.Delayed.wrapperFactory.getAirBlockStateWrapper());
                    under[3] = 0;
                    return;
                }
                if (!(state.getBlock() instanceof BlockLargeRailBase)) {
                    // the block right under a thin rail (DH goes down each column): the ballast, level with the ground
                    if (under[3] == 1 && under[0] == x && under[1] == p.blockPosY + 1 && under[2] == z) {
                        RailFarViewBlocks.FarBlock fb = RailFarViewBlocks.farBlock(p.levelWrapper.getWrappedMcObject(), x, p.blockPosY + 1, z);
                        IDhApiBlockStateWrapper w = this.wrapper(p.levelWrapper, fb.ballast());
                        if (w != null) p.setBlockOverride(w);
                    }
                    under[3] = 0;
                    return;
                }
                RailFarViewBlocks.FarBlock fb = RailFarViewBlocks.farBlock(p.levelWrapper.getWrappedMcObject(), x, p.blockPosY, z);
                // thin ballast: no raised block (air here), the block under it becomes the ballast (see above)
                IDhApiBlockStateWrapper w = fb.thin() ? DhApi.Delayed.wrapperFactory.getAirBlockStateWrapper() : this.wrapper(p.levelWrapper, fb.ballast());
                if (w != null) p.setBlockOverride(w);
                under[0] = x;
                under[1] = p.blockPosY;
                under[2] = z;
                under[3] = fb.thin() ? 1 : 0;
            } catch (LinkageError | RuntimeException e) {
                if (!errorLogged) {
                    errorLogged = true;
                    RTMCore.LOGGER.warn("[RTM] far view of rails: Distant Horizons could not be given a rail block (reported once)", e);
                }
            }
        }

        private IDhApiBlockStateWrapper wrapper(IDhApiLevelWrapper level, BlockState state) {
            Map<BlockState, IDhApiBlockStateWrapper> m = this.wrappers.computeIfAbsent(level, l -> new ConcurrentHashMap<>());
            IDhApiBlockStateWrapper w = m.get(state);
            if (w == null) {
                w = DhApi.Delayed.wrapperFactory.getBlockStateWrapper(new Object[]{state}, level);
                if (w != null) m.put(state, w);
            }
            return w;
        }
    }

    /**
     * Client: the colour DH gives a block of its LODs. A rail block (raised ballast) and the ballast under a thin rail
     * take the rail's colour from above (RailTopColors); not coloured yet, they keep the ballast block's own colour.
     */
    private static final class RailColors extends DhApiBlockColorOverrideEvent {
        @Override
        public void onBlockColorOverridden(DhApiEventParam<EventParam> event) {
            if (!RTMConfig.distantHorizonsFarView) return;
            EventParam p = event.value;
            try {
                Object level = p.getLevelWrapper().getWrappedMcObject();
                int x = p.getBlockPosX(), y = p.getBlockPosY(), z = p.getBlockPosZ();
                int c = RailFarViewBlocks.colorAt(level, x, y, z);
                if (c == 0 || RailFarViewBlocks.thin(c)) {
                    // the ballast under a thin rail: the rail's colour from above (not taken yet: the ballast's own)
                    c = RailFarViewBlocks.colorAt(level, x, y + 1, z);
                    if (c == 0 || !RailFarViewBlocks.thin(c)) return;
                }
                p.setColor((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
            } catch (LinkageError | RuntimeException e) {
                if (!errorLogged) {
                    errorLogged = true;
                    RTMCore.LOGGER.warn("[RTM] far view of rails: a colour could not be given to Distant Horizons (reported once)", e);
                }
            }
        }
    }
}
