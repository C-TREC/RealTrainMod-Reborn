package tw.com.c_trec.rtmr.forge.mixin;

import jp.ngt.rtm.RTMConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.extensions.IForgeBlockGetter;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Forge 1.20.1's IForgeBlockGetter#getExistingBlockEntity on a Level gets the chunk with Level#getChunk, which off the
 * server thread hands the call to the server thread and waits for it. The light engine calls it that way (CB Multipart's
 * BlockMultipart#getLightEmission), and if the server thread is itself waiting for a chunk to load at that moment (a
 * chunk needs the light engine to load) neither ever goes on: the server hangs for good. Vanilla Level#getBlockEntity
 * does not load chunks off the server thread for this reason. Off the server thread the block entity is read from the
 * chunk the server keeps in memory (loaded or loading), as the light engine reads the blocks themselves; on the server
 * thread, or with {@link RTMConfig#offThreadBlockEntityFix} off, it is Forge's method.
 */
@Mixin(Level.class)
public abstract class LevelExistingBlockEntityMixin implements IForgeBlockGetter {
    @Override
    public @Nullable BlockEntity getExistingBlockEntity(BlockPos pos) {
        Level self = (Level) (Object) this;
        int cx = SectionPos.blockToSectionCoord(pos.getX()), cz = SectionPos.blockToSectionCoord(pos.getZ());
        if (RTMConfig.offThreadBlockEntityFix && self instanceof ServerLevel level && !level.getServer().isSameThread()) {
            ChunkHolder holder = ((ChunkMapVisibleInvoker) level.getChunkSource().chunkMap).rtmr$getVisibleChunkIfPresent(ChunkPos.asLong(cx, cz));
            ChunkAccess chunk = holder == null ? null : holder.getLastAvailable();
            if (chunk instanceof ImposterProtoChunk imposter) chunk = imposter.getWrapped();
            if (chunk instanceof LevelChunk lc) return lc.getBlockEntities().get(pos);
            return chunk == null ? null : chunk.getBlockEntity(pos);
        }
        // Forge's IForgeBlockGetter#getExistingBlockEntity for a Level
        if (!self.hasChunk(cx, cz)) return null;
        return self.getChunk(pos).getExistingBlockEntity(pos);
    }
}
