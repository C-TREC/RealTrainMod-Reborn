package tw.com.c_trec.rtmr.mixin;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Codec;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyConverter;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyWorld;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * RTM world conversion around vanilla's chunk upgrade (ChunkMap loading and the world upgrader / --forceUpgrade):
 * RTM and other mods' content is taken out of pre-1.13 chunks before vanilla's fixers and RTM content is put back
 * after them ({@link LegacyConverter}). The world is found from the region folder of this storage.
 */
@Mixin(ChunkStorage.class)
public abstract class ChunkStorageMixin {
    @Unique
    private static final ThreadLocal<LegacyConverter.Pending> RTM_PENDING = new ThreadLocal<>();
    @Unique
    private LegacyWorld rtm$legacyWorld;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void rtm$findWorld(Path path, DataFixer dataFixer, boolean sync, CallbackInfo ci) {
        this.rtm$legacyWorld = LegacyWorld.forStoragePath(path);
    }

    @Inject(method = "upgradeChunkTag", at = @At("HEAD"))
    private void rtm$beforeUpgrade(ResourceKey<Level> dimension, Supplier<DimensionDataStorage> storage, CompoundTag tag,
                                   Optional<ResourceKey<Codec<? extends ChunkGenerator>>> generator,
                                   CallbackInfoReturnable<CompoundTag> cir) {
        RTM_PENDING.remove();
        LegacyWorld w = this.rtm$legacyWorld;
        if (w == null || !w.isLegacy()) return;
        try {
            RTM_PENDING.set(LegacyConverter.preChunk(w, tag, dimension));
        } catch (RuntimeException e) {
            RTMCore.LOGGER.error("[RTM world conversion] chunk {} {}: RTM content not converted", tag.getCompound("Level").getInt("xPos"),
                    tag.getCompound("Level").getInt("zPos"), e);
            w.stats().inc("failed chunk");
        }
    }

    @Inject(method = "upgradeChunkTag", at = @At("RETURN"))
    private void rtm$afterUpgrade(ResourceKey<Level> dimension, Supplier<DimensionDataStorage> storage, CompoundTag tag,
                                  Optional<ResourceKey<Codec<? extends ChunkGenerator>>> generator,
                                  CallbackInfoReturnable<CompoundTag> cir) {
        LegacyConverter.Pending p = RTM_PENDING.get();
        RTM_PENDING.remove();
        if (p == null) return;
        try {
            LegacyConverter.postChunk(p, cir.getReturnValue());
        } catch (RuntimeException e) {
            RTMCore.LOGGER.error("[RTM world conversion] chunk: RTM content not written back", e);
        }
    }
}
