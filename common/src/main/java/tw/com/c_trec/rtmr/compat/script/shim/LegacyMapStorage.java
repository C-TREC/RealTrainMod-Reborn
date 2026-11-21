package tw.com.c_trec.rtmr.compat.script.shim;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

/**
 * 1.12 / 1.7.10 World#mapStorage for pack scripts: the saved data of the overworld (shared by all dimensions, as in
 * 1.12), holding {@link LegacyStructureData} (the only WorldSavedData class scripts can construct)
 */
public final class LegacyMapStorage {
    private final DimensionDataStorage storage;

    private LegacyMapStorage(DimensionDataStorage storage) {
        this.storage = storage;
    }

    public static LegacyMapStorage of(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        return new LegacyMapStorage((overworld != null ? overworld : level).getDataStorage());
    }

    /** 1.12 getOrLoadData(Class, name): null when there is none (the class argument is ignored: one data class) */
    public SavedData getOrLoadData(Object clazz, String name) {
        return this.storage.get(nbt -> LegacyStructureData.load(name, nbt), name);
    }

    public SavedData func_75742_a(Object clazz, String name) {
        return this.getOrLoadData(clazz, name);
    }

    /** 1.7.10 MapStorage#loadData */
    public SavedData loadData(Object clazz, String name) {
        return this.getOrLoadData(clazz, name);
    }

    public void setData(String name, SavedData data) {
        this.storage.set(name, data);
    }

    public void func_75745_a(String name, SavedData data) {
        this.setData(name, data);
    }

    public void saveAllData() {
        this.storage.save();
    }

    public void func_75744_a() {
        this.storage.save();
    }
}
