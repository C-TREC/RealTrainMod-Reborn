package tw.com.c_trec.rtmr.entity.train.ext;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/**
 * port addition (internal state of {@link tw.com.c_trec.rtmr.api.train.BogieMaintenance}): which bogie slots of a car
 * are detached and where their bogies were last seen (server side, saved with the car as NBT "RTMR_Maintenance"). A car
 * only gets one once an add-on detaches one of its bogies; without add-ons no car has one and nothing is saved.
 */
public final class CarMaintenanceState {
    /**
     * true once any car in this JVM had a detached bogie or a lift offset: the per tick checks of RTM
     * (EntityTrainBase#updateSpeed) are skipped entirely while it is false
     */
    public static volatile boolean used;

    private final boolean[] detached = new boolean[2];
    /** per slot: x, y, z, yaw, pitch of the detached bogie */
    private final double[][] pos = new double[2][5];

    public boolean isDetached(int slot) {
        return this.detached[slot];
    }

    public boolean anyDetached() {
        return this.detached[0] || this.detached[1];
    }

    /** null when the slot is attached */
    public double[] getPos(int slot) {
        return this.detached[slot] ? this.pos[slot].clone() : null;
    }

    public void setDetached(int slot, double x, double y, double z, float yaw, float pitch) {
        this.detached[slot] = true;
        this.setPos(slot, x, y, z, yaw, pitch);
        used = true;
    }

    public void setPos(int slot, double x, double y, double z, float yaw, float pitch) {
        double[] p = this.pos[slot];
        p[0] = x;
        p[1] = y;
        p[2] = z;
        p[3] = yaw;
        p[4] = pitch;
    }

    public void setAttached(int slot) {
        this.detached[slot] = false;
    }

    public CompoundTag save() {
        CompoundTag nbt = new CompoundTag();
        ListTag slots = new ListTag();
        for (int i = 0; i < 2; ++i) {
            CompoundTag slot = new CompoundTag();
            slot.putBoolean("Detached", this.detached[i]);
            if (this.detached[i]) {
                double[] p = this.pos[i];
                slot.putDouble("X", p[0]);
                slot.putDouble("Y", p[1]);
                slot.putDouble("Z", p[2]);
                slot.putFloat("Yaw", (float) p[3]);
                slot.putFloat("Pitch", (float) p[4]);
            }
            slots.add(slot);
        }
        nbt.put("Slots", slots);
        return nbt;
    }

    public static CarMaintenanceState load(CompoundTag nbt) {
        CarMaintenanceState state = new CarMaintenanceState();
        ListTag slots = nbt.getList("Slots", 10);
        for (int i = 0; i < 2 && i < slots.size(); ++i) {
            CompoundTag slot = slots.getCompound(i);
            if (slot.getBoolean("Detached")) {
                state.setDetached(i, slot.getDouble("X"), slot.getDouble("Y"), slot.getDouble("Z"), slot.getFloat("Yaw"), slot.getFloat("Pitch"));
            }
        }
        return state;
    }
}
