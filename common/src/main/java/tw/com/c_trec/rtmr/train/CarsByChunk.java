package tw.com.c_trec.rtmr.train;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;

/** cars by all chunks they are in, for things that are many and ask which car is near them */
public final class CarsByChunk<T> {
    private final Long2ObjectMap<List<T>> cars = new Long2ObjectOpenHashMap<>();

    public void clear() {
        this.cars.clear();
    }

    public boolean isEmpty() {
        return this.cars.isEmpty();
    }

    /** {@code x} and {@code z}: the middle of the car, {@code halfX} and {@code halfZ}: how far from there it is to be found */
    public void add(T car, double x, double z, double halfX, double halfZ) {
        for (int cx = Mth.floor(x - halfX) >> 4; cx <= Mth.floor(x + halfX) >> 4; ++cx) {
            for (int cz = Mth.floor(z - halfZ) >> 4; cz <= Mth.floor(z + halfZ) >> 4; ++cz) {
                this.cars.computeIfAbsent(ChunkPos.asLong(cx, cz), key -> new ArrayList<>()).add(car);
            }
        }
    }

    public List<T> near(double x, double z) {
        return this.ofChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
    }

    public List<T> ofChunk(int x, int z) {
        return this.cars.isEmpty() ? List.of() : this.cars.getOrDefault(ChunkPos.asLong(x, z), List.of());
    }
}
