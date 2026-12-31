package tw.com.c_trec.rtmr.forge.compat.projectred;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import jp.ngt.rtm.RTMConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.ModList;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ProjectRed 4.21 wires that are powered again after their chunk was unloaded, although the source is off. ProjectRed
 * does not mark the chunk of a wire for saving when its signal changes, and a loaded wire shows the saved signal
 * without computing it, so a chunk in which nothing else changed comes back with the old signal. With
 * {@link RTMConfig#projectRedWireFix} a changed signal marks the chunk (MultipartTileMixin), and wires at the edge of a
 * loaded chunk are computed again here, which clears what was saved wrong before: within one chunk the saved signals
 * always fit together, so a wrong one shows only where two chunks meet.
 */
public final class ProjectRedWires {
    /** a wire takes power from the blocks around it, and through a solid block from what is behind that */
    private static final int REACH = 2;
    /** chunks loaded since the last tick of their level; server thread only */
    private static final Map<ServerLevel, LongSet> LOADED = new HashMap<>();

    private ProjectRedWires() {
    }

    public static void register() {
        if (!ModList.get().isLoaded("projectred_transmission")) return;
        MinecraftForge.EVENT_BUS.addListener(ProjectRedWires::onChunkLoad);
        MinecraftForge.EVENT_BUS.addListener(ProjectRedWires::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> LOADED.clear());
    }

    private static void onChunkLoad(ChunkEvent.Load e) {
        if (RTMConfig.projectRedWireFix && e.getLevel() instanceof ServerLevel level) {
            LOADED.computeIfAbsent(level, l -> new LongOpenHashSet()).add(e.getChunk().getPos().toLong());
        }
    }

    private static void onLevelTick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || LOADED.isEmpty() || !(e.level instanceof ServerLevel level)) return;
        // removed first: a signal passed on into a chunk that is not loaded loads it, which adds to the map
        LongSet loaded = LOADED.remove(level);
        if (loaded == null) return;
        LongSet around = new LongOpenHashSet();
        for (LongIterator it = loaded.iterator(); it.hasNext(); ) {
            long chunk = it.nextLong();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) around.add(ChunkPos.asLong(ChunkPos.getX(chunk) + dx, ChunkPos.getZ(chunk) + dz));
            }
        }
        List<SignalWire> wires = new ArrayList<>();
        for (LongIterator it = around.iterator(); it.hasNext(); ) {
            long pos = it.nextLong();
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
            if (chunk == null) continue;
            for (BlockEntity be : chunk.getBlockEntities().values()) {
                if (be instanceof SignalWireTile tile && isAtNewEdge(level, be.getBlockPos(), loaded)) wires.addAll(tile.rtmr$signalWires());
            }
        }
        wires.forEach(SignalWire::rtmr$recalculate);
    }

    /**
     * whether what a wire there depends on lies in more than one chunk, one of them just loaded. Not while one is
     * missing: it would be loaded for it, and the wire has its turn when that chunk loads
     */
    private static boolean isAtNewEdge(ServerLevel level, BlockPos pos, LongSet loaded) {
        int x0 = (pos.getX() - REACH) >> 4, x1 = (pos.getX() + REACH) >> 4, z0 = (pos.getZ() - REACH) >> 4, z1 = (pos.getZ() + REACH) >> 4;
        if (x0 == x1 && z0 == z1) return false;
        boolean isNew = false;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) return false;
                isNew |= loaded.contains(ChunkPos.asLong(x, z));
            }
        }
        return isNew;
    }
}
