package tw.com.c_trec.rtmr.rail;

import jp.ngt.rtm.rail.RenderRailBlock;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * port (user decision 2026-11-12: K): KaizPatchX draws the ballast in the chunk mesh (ISBRH RenderBlockLargeRail), so
 * it is rebuilt whenever its chunk section is (a block placed or broken next to it - side faces -, a light change).
 * The port draws it in the core's display list (RenderRailBlock); every section vanilla marks dirty
 * (LevelRenderer#setSectionDirty, mixin LevelRendererBallastMixin) marks the ballast of the rail base blocks in it for
 * a rebuild. Collected per frame and handled once at the start of the next world render.
 */
@Environment(EnvType.CLIENT)
public final class RailBallastInvalidator {
    private static final LongOpenHashSet DIRTY = new LongOpenHashSet();

    private RailBallastInvalidator() {
    }

    public static void init() {
        WorldRenderEvents.START.register(ctx -> process(ctx.world()));
    }

    public static void markSection(int x, int y, int z) {
        DIRTY.add(SectionPos.asLong(x, y, z));
    }

    private static void process(ClientLevel level) {
        if (DIRTY.isEmpty()) {
            return;
        }
        if (level != null) {
            for (LongIterator it = DIRTY.iterator(); it.hasNext(); ) {
                long s = it.nextLong();
                int sy = SectionPos.y(s);
                LevelChunk chunk = level.getChunkSource().getChunk(SectionPos.x(s), SectionPos.z(s), false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof TileEntityLargeRailBase base && SectionPos.blockToSectionCoord(be.getBlockPos().getY()) == sy) {
                        TileEntityLargeRailCore core = base.getRailCore();
                        if (core != null) {
                            core.shouldRerenderBlock = true;
                        }
                    }
                }
            }
        }
        DIRTY.clear();
    }
}
