package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.DataFixer;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyMaps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * port: map data files of old worlds through vanilla's map data fixers ({@link LegacyMaps#beforeFixers}). 1.20.1 fixes
 * every saved data file as SAVED_DATA (1.20.2+: SAVED_DATA_MAP_DATA for the maps): the map files are "map_&lt;id&gt;".
 */
@Mixin(DimensionDataStorage.class)
public abstract class DimensionDataStorageMixin {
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
