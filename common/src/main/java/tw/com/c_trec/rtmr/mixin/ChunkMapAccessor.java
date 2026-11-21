package tw.com.c_trec.rtmr.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * fixRTM NotifyUntracked: 1.12 EntityTracker#trackedEntityHashTable
 */
@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
    /** values are ChunkMap.TrackedEntity (package-private), see {@link TrackedEntityAccessor} */
    @Accessor("entityMap")
    Int2ObjectMap<?> rtm$getEntityMap();
}
