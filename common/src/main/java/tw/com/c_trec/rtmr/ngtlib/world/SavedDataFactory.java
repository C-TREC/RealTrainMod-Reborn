package tw.com.c_trec.rtmr.ngtlib.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * port (1.20.1): the 1.20.2+ {@code SavedData.Factory} the RTM saved data are written against. 1.20.1's
 * DimensionDataStorage takes the loader and the constructor separately (and fixes every file as SAVED_DATA; the 1.20.4
 * factories had no data fix type, which only matters for files of older versions).
 *
 * @param type unused (the 1.20.4 DataFixTypes argument, always null for RTM)
 */
public record SavedDataFactory<T extends SavedData>(Supplier<T> constructor, Function<CompoundTag, T> deserializer, Object type) {
    public static <T extends SavedData> T computeIfAbsent(DimensionDataStorage storage, SavedDataFactory<T> factory, String name) {
        return storage.computeIfAbsent(factory.deserializer(), factory.constructor(), name);
    }

    public static <T extends SavedData> T get(DimensionDataStorage storage, SavedDataFactory<T> factory, String name) {
        return storage.get(factory.deserializer(), name);
    }
}
