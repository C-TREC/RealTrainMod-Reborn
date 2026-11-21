package tw.com.c_trec.rtmr.mixin;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import tw.com.c_trec.rtmr.util.EntityPerfIndex;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * port (perf): per-level indexes of {@link EntityPerfIndex} (client and server levels each have their own). Created on
 * first use (synchronized: chunk events and entity callbacks may come before the level constructor has finished).
 */
@Mixin(Level.class)
public abstract class LevelPerfIndexMixin implements EntityPerfIndex.LevelIndex {
    /** identity set: Entity#equals compares entity ids, which a client may reuse for a new entity */
    @Unique
    private volatile Set<Entity> rtm$resourceSelectorSet;
    /** LevelChunk keeps Object identity equals; weak so that a missed unload event cannot keep a chunk alive */
    @Unique
    private volatile Set<LevelChunk> rtm$scaffoldChunkSet;

    @Override
    public Set<Entity> rtm$resourceSelectors() {
        Set<Entity> set = this.rtm$resourceSelectorSet;
        if (set == null) {
            synchronized (this) {
                set = this.rtm$resourceSelectorSet;
                if (set == null) {
                    this.rtm$resourceSelectorSet = set = new ReferenceOpenHashSet<>();
                }
            }
        }
        return set;
    }

    @Override
    public Set<LevelChunk> rtm$scaffoldChunks() {
        Set<LevelChunk> set = this.rtm$scaffoldChunkSet;
        if (set == null) {
            synchronized (this) {
                set = this.rtm$scaffoldChunkSet;
                if (set == null) {
                    this.rtm$scaffoldChunkSet = set = Collections.newSetFromMap(new WeakHashMap<>());
                }
            }
        }
        return set;
    }
}
