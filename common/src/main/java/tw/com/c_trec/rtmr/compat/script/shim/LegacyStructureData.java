package tw.com.c_trec.rtmr.compat.script.shim;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 1.12 / 1.7.10 MapGenStructureData for pack scripts, which use it as a plain NBT store in the world's saved data
 * (SuperRailBuilderX KaizPatch path); the compound is saved under "Features" as in 1.12
 */
public class LegacyStructureData extends SavedData {
    public final String mapName;
    private CompoundTag tagCompound = new CompoundTag();

    public LegacyStructureData(String name) {
        this.mapName = name;
    }

    static LegacyStructureData load(String name, CompoundTag nbt) {
        LegacyStructureData d = new LegacyStructureData(name);
        d.tagCompound = nbt.getCompound("Features");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag nbt) {
        nbt.put("Features", this.tagCompound);
        return nbt;
    }

    public CompoundTag getTagCompound() {
        return this.tagCompound;
    }

    public CompoundTag func_143041_a() {
        return this.tagCompound;
    }
}
