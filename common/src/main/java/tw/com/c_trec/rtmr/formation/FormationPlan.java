package tw.com.c_trec.rtmr.formation;

import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationEntry;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.item.ItemTrain;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A formation as the formation tool keeps it, car 1 first. Each car is a
 * train model (any kind: electric, diesel, freight, tank), whether it faces the other way, and its resource state (the
 * DataMap with the train states - destination, lights, pantograph - the custom buttons and the pack's own values).
 */
public final class FormationPlan {
    /** the tag of the tool stack */
    public static final String TAG = "RTMR_Formation";
    /** the most NBT bytes a plan sent from a client may have */
    public static final int MAX_BYTES = 1 << 20;
    /**
     * states a placed car never takes from its plan: the driving / signalling ones (the formation sets its own). The
     * chunk loader radius is kept (set in the tool's data panels).
     */
    private static final TrainState.TrainStateType[] RESET_STATES = {
            TrainState.TrainStateType.Notch, TrainState.TrainStateType.Signal, TrainState.TrainStateType.Door,
            TrainState.TrainStateType.Role, TrainState.TrainStateType.Direction};

    public static final class Car {
        public String model;
        public boolean reversed;
        /** {@code ResourceState#writeToNBT} of the car (never null; may be empty for a car only chosen by model) */
        public CompoundTag state;

        public Car(String model, boolean reversed, CompoundTag state) {
            this.model = model;
            this.reversed = reversed;
            this.state = state == null ? new CompoundTag() : state;
        }

        public Car copy() {
            return new Car(this.model, this.reversed, this.state.copy());
        }

        CompoundTag write() {
            CompoundTag nbt = new CompoundTag();
            nbt.putString("Model", this.model);
            nbt.putBoolean("Reversed", this.reversed);
            nbt.put("State", this.state);
            return nbt;
        }

        static Car read(CompoundTag nbt) {
            return new Car(nbt.getString("Model"), nbt.getBoolean("Reversed"), nbt.getCompound("State").copy());
        }
    }

    public final List<Car> cars = new ArrayList<>();

    public FormationPlan copy() {
        FormationPlan p = new FormationPlan();
        for (Car c : this.cars) p.cars.add(c.copy());
        return p;
    }

    public CompoundTag write() {
        CompoundTag nbt = new CompoundTag();
        ListTag list = new ListTag();
        for (Car c : this.cars) list.add(c.write());
        nbt.put("Cars", list);
        return nbt;
    }

    public static FormationPlan read(CompoundTag nbt) {
        FormationPlan p = new FormationPlan();
        if (nbt != null) {
            ListTag list = nbt.getList("Cars", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); ++i) {
                Car c = Car.read(list.getCompound(i));
                if (!c.model.isEmpty()) p.cars.add(c);
            }
        }
        return p;
    }

    public static FormationPlan of(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return read(tag == null ? null : tag.getCompound(TAG));
    }

    public void writeTo(ItemStack stack) {
        if (this.cars.isEmpty()) {
            if (stack.getTag() != null) {
                stack.getTag().remove(TAG);
                if (stack.getTag().isEmpty()) stack.setTag(null);
            }
        } else {
            stack.getOrCreateTag().put(TAG, this.write());
        }
    }

    /** the train model set of {@code name} for reading its config (any train kind), null when no pack has it */
    public static ResourceSet trainSet(String name) {
        return name == null || name.isEmpty() ? null : ModelPackManager.INSTANCE.getResourceSetUnconstructed(RTMResource.TRAIN_EC, name);
    }

    public static TrainConfig config(String name) {
        ResourceSet set = trainSet(name);
        return set == null ? null : (TrainConfig) set.getConfig();
    }

    /** the formation of {@code train}, car 1 first: the control car's end when it is the last car, else entry 0 */
    public static FormationPlan fromTrain(EntityTrainBase train) {
        FormationPlan p = new FormationPlan();
        Formation f = train.getFormation();
        List<FormationEntry> entries = new ArrayList<>();
        if (f != null) {
            for (FormationEntry e : f.entries) if (e != null && e.train != null) entries.add(e);
        }
        if (entries.isEmpty()) {
            p.cars.add(new Car(train.getResourceState().getResourceName(), false, cleanState(train.getResourceState().writeToNBT())));
            return p;
        }
        boolean backwards = entries.size() > 1 && f.getControlCar() != null && f.getControlCar() == entries.get(entries.size() - 1).train;
        for (int i = 0; i < entries.size(); ++i) {
            FormationEntry e = entries.get(backwards ? entries.size() - 1 - i : i);
            boolean reversed = (e.dir != 0) != backwards;
            p.cars.add(new Car(e.train.getResourceState().getResourceName(), reversed, cleanState(e.train.getResourceState().writeToNBT())));
        }
        return p;
    }

    /** the formation of a train item that only has the model and the place of each car, as seen from one of them */
    public static FormationPlan fromPlaces(List<ItemTrain.TrainSet> places) {
        FormationPlan p = new FormationPlan();
        List<ItemTrain.TrainSet> cars = new ArrayList<>(places);
        cars.sort(Comparator.comparingInt(car -> car.index));
        for (int i = 0; i < cars.size(); ++i) {
            ItemTrain.TrainSet car = cars.get(i), ahead = cars.get(Math.max(i - 1, 0)), behind = cars.get(i == 0 ? Math.min(1, cars.size() - 1) : i);
            double yaw = Math.toRadians(car.yaw);
            boolean reversed = (ahead.posX - behind.posX) * Math.sin(yaw) + (ahead.posZ - behind.posZ) * Math.cos(yaw) < 0.0D;
            p.cars.add(new Car(car.modelName, reversed, new CompoundTag()));
        }
        return p;
    }

    /** a resource state NBT without the states a placed car sets itself ({@link #RESET_STATES}) */
    public static CompoundTag cleanState(CompoundTag state) {
        CompoundTag nbt = state.copy();
        ListTag list = nbt.getCompound("DataMap").getList("DataList", Tag.TAG_COMPOUND);
        for (int i = list.size() - 1; i >= 0; --i) {
            String name = list.getCompound(i).getString("Name");
            for (TrainState.TrainStateType t : RESET_STATES) {
                if (t.toString().equals(name)) {
                    list.remove(i);
                    break;
                }
            }
        }
        return nbt;
    }
}
