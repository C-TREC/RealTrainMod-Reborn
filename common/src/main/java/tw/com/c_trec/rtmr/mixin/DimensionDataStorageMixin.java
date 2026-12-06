package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.DataFixer;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyMaps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.util.Collections;
import java.util.Map;

/**
 * port: map data files of old worlds through vanilla's map data fixers ({@link LegacyMaps#beforeFixers}). 1.20.1 fixes
 * every saved data file as SAVED_DATA (1.20.2+: SAVED_DATA_MAP_DATA for the maps): the map files are "map_&lt;id&gt;".
 * <p>
 * The saved data cache is a synchronized map. Vanilla upgrades pre-1.13 chunks on the chunk loading worker threads
 * (ChunkMap#readChunk, Util.backgroundExecutor) and the first chunk with legacy structure data of a dimension creates
 * LegacyStructureDataHandler there, which adds its "*_index" data to the overworld storage. The server thread saving the
 * same storage at that moment ("Saving and pausing game..." while an old RTM world converts as it loads) iterates the
 * plain HashMap and threw ConcurrentModificationException out of the server tick. Map#forEach of the synchronized map
 * holds its lock for the whole save, so an entry added from a worker thread waits until the save is done.
 */
@Mixin(DimensionDataStorage.class)
public abstract class DimensionDataStorageMixin {
    @Shadow
    @Final
    @Mutable
    private Map<String, SavedData> cache;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void rtm$synchronizedCache(File folder, DataFixer fixer, CallbackInfo ci) {
        this.cache = Collections.synchronizedMap(this.cache);
    }

    @WrapOperation(method = "readTagFromDisk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/datafix/DataFixTypes;update(Lcom/mojang/datafixers/DataFixer;Lnet/minecraft/nbt/CompoundTag;II)Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag rtm$legacyMapData(DataFixTypes type, DataFixer fixer, CompoundTag tag, int from, int to,
                                          Operation<CompoundTag> original, @Local(argsOnly = true) String name) {
        if (type == DataFixTypes.SAVED_DATA && name.startsWith("map_") && tag.contains("data", Tag.TAG_COMPOUND)) {
            tag = LegacyMaps.beforeFixers(tag, from);
        }
        return original.call(type, fixer, tag, from, to);
    }
}
