package tw.com.c_trec.rtmr.entity.train.ext;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationEntry;
import net.minecraft.nbt.CompoundTag;

/**
 * port addition (extension point for add-ons): per car data owned by an add-on. Every add-on uses its own namespace
 * (its mod id); the value is a {@link CompoundTag} that RTM saves with the car (NBT "AddonData", one entry per namespace)
 * and syncs to the clients (synced entity data of {@link EntityTrainBase}). RTM itself never reads or writes it, so a
 * world without add-ons behaves as before. Write on the server only; the client copy follows.
 */
public final class TrainAddonData {
    private TrainAddonData() {
    }

    /** a copy of the add-on's compound of this car, empty when there is none */
    public static CompoundTag get(EntityTrainBase car, String namespace) {
        checkNamespace(namespace);
        return car.getAddonData(namespace);
    }

    /** server: replaces the add-on's compound of this car (null or empty removes it) */
    public static void set(EntityTrainBase car, String namespace, CompoundTag tag) {
        checkNamespace(namespace);
        car.setAddonData(namespace, tag);
    }

    /** server: {@link #set} on every car of the car's formation (only this car without a formation) */
    public static void setFormation(EntityTrainBase car, String namespace, CompoundTag tag) {
        checkNamespace(namespace);
        Formation formation = car.getFormation();
        if (formation == null) {
            car.setAddonData(namespace, tag);
            return;
        }
        boolean self = false;
        for (FormationEntry entry : formation.entries) {
            if (entry != null && entry.train != null) {
                entry.train.setAddonData(namespace, tag);
                self |= entry.train == car;
            }
        }
        if (!self) {
            car.setAddonData(namespace, tag);
        }
    }

    private static void checkNamespace(String namespace) {
        if (namespace == null || namespace.isEmpty()) {
            throw new IllegalArgumentException("add-on data namespace must be the add-on's mod id");
        }
    }
}
