package tw.com.c_trec.rtmr.mixin;

import jp.ngt.rtm.electric.TileEntitySignal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/**
 * Height maps are saved with a chunk and only change with its blocks, so those of worlds in which signals did not stop
 * rain and snow yet would keep the holes in their roofs.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkSignalHeightMixin {
    @Inject(method = "registerAllBlockEntitiesAfterLevelLoad", at = @At("HEAD"))
    private void rtmr$raiseToSignals(CallbackInfo ci) {
        for (BlockEntity be : ((LevelChunk) (Object) this).getBlockEntities().values()) {
            if (!(be instanceof TileEntitySignal)) continue;
            BlockPos pos = be.getBlockPos();
            for (Map.Entry<Heightmap.Types, Heightmap> map : ((ChunkAccess) (Object) this).getHeightmaps()) {
                map.getValue().update(pos.getX() & 15, pos.getY(), pos.getZ() & 15, be.getBlockState());
            }
        }
    }
}
