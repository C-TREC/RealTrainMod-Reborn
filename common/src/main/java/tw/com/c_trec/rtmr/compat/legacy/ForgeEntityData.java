package tw.com.c_trec.rtmr.compat.legacy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/**
 * Forge 1.12 {@code Entity#getEntityData()}: a free-form compound per entity, saved with the entity under
 * {@code "ForgeData"} (Forge Entity#writeToNBT / readFromNBT) and never synced to clients. 1.20 has no such
 * storage; {@code tw.com.c_trec.rtmr.mixin.EntityForgeDataMixin} adds it to every entity with the same NBT key, so data
 * written by 1.12 (e.g. AppleExtended ARSE "arse_sound" on trains) is read back from old saves.
 */
public final class ForgeEntityData {
    private ForgeEntityData() {
    }

    /** implemented by {@link Entity} through EntityForgeDataMixin */
    public interface Holder {
        CompoundTag rtm$getForgeData();
    }

    /** 1.12 {@code entity.getEntityData()} (created on first use, as Forge did) */
    public static CompoundTag get(Entity entity) {
        return ((Holder) entity).rtm$getForgeData();
    }
}
