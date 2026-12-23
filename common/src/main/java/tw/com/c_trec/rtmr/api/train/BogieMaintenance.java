package tw.com.c_trec.rtmr.api.train;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/**
 * Add-on extension point: detaching / attaching the bogies of a car and holding its body up (TrainMaintenance's lifting
 * track and jacks). RTM never calls these by itself; without add-ons no bogie is ever detached, no body lifted, and RTM
 * behaves as it does without this API. Every method that changes something is server side only (it returns false /
 * does nothing on the client); the state is synced to the clients and saved with the car.
 *
 * <h2>Model</h2>
 * Every car always has exactly two bogie entities, slot 0 and slot 1 ({@code EntityBogie#getBogieId}, positions
 * {@code TrainConfig#getBogiePos}). A bogie is drawn with the bogie model of its car's model set for its slot.
 * <ul>
 * <li><b>Detached</b> ({@link #detach}): the car stops moving the bogie. The bogie entity stays where it is, keeps its
 * entity, car and slot, can be pushed slowly along the rail by players (at most 0.04 blocks per tick) or moved by the
 * add-on ({@link #moveAlongRail}, {@link #moveDetachedBogie}). It does not couple to / bump into other bogies.</li>
 * <li><b>Attached</b> ({@link #attach}): a detached bogie goes into a detached slot of any car and is snapped to the
 * slot position. If it came from another car / slot, the two bogie entities swap owners: the slot's previous (detached)
 * bogie entity now belongs to the slot the attached bogie came from, still detached where it is. So every car keeps two
 * bogie entities. RTM does not check compatibility: the add-on decides (e.g. same model family, same bogie model).</li>
 * <li><b>Bogie data</b> ({@link #setBogieData}): add-on data per slot, moved along with the bogie entity when bogies swap
 * owners, saved and synced like {@link tw.com.c_trec.rtmr.entity.train.ext.TrainAddonData}.</li>
 * <li><b>Lift</b> ({@link #setLift}): the body is drawn, collides, carries its riders / seats and measures its
 * pantographs this far above its normal position; its logical position (getY, the rail) and the attached bogies stay
 * where they are. 0 = normal, at most {@code EntityTrainBase.MAX_LIFT}. The add-on animates it by setting it every tick
 * (the client interpolates between ticks).</li>
 * <li><b>Immobilized</b> ({@link #isImmobilized}): while any car of a formation has a detached bogie or a lift offset
 * above 0, the formation's speed is held at 0 (no traction, no coasting).</li>
 * </ul>
 * A detached bogie is not saved as an entity (bogies never are): its car saves the slot's state and last position and
 * spawns it there again when the car is loaded (and again if the bogie's chunk unloaded while the car stayed loaded).
 */
public final class BogieMaintenance {
    private BogieMaintenance() {
    }

    /** largest speed (blocks per tick) at which a car still counts as stopped for {@link #detach} */
    public static final float STOPPED_SPEED = 1.0E-4F;

    /** the car of a bogie (null when unknown on this side) */
    public static EntityTrainBase getCar(EntityBogie bogie) {
        return bogie.getTrain();
    }

    /** the slot (0 / 1) of a bogie in its car */
    public static int getSlot(EntityBogie bogie) {
        return bogie.getBogieId();
    }

    /** the bogie entity of the car's slot (server: spawned when missing and its chunk is loaded; may be null) */
    public static EntityBogie getBogie(EntityTrainBase car, int slot) {
        return car.getBogie(checkSlot(slot));
    }

    /** the bogie of the car's slot is detached (both sides) */
    public static boolean isDetached(EntityTrainBase car, int slot) {
        return car.isBogieDetached(checkSlot(slot));
    }

    /** the bogie is detached from its car (both sides) */
    public static boolean isDetached(EntityBogie bogie) {
        return bogie.isDetached();
    }

    /**
     * Where the bogie of the slot belongs: the slot position of the car's model config, from the car's logical position
     * and rotation (rail height; the lift offset is not included). For the add-on's alignment check (e.g. ±0.5 blocks).
     */
    public static Vec3 getSlotPosition(EntityTrainBase car, int slot) {
        float[][] pos = car.getResourceState().getResourceSet().getConfig().getBogiePos();
        jp.ngt.ngtlib.math.Vec3 v = PooledVec3.create(pos[checkSlot(slot)][0], pos[slot][1], pos[slot][2]);
        v = v.rotateAroundX(car.getXRot());
        v = v.rotateAroundY(car.getYRot());
        return new Vec3(car.getX() + v.getX(), car.getY() + v.getY(), car.getZ() + v.getZ());
    }

    /**
     * Server: detaches the bogie of the slot from the car's body. The car must be stopped ({@link #STOPPED_SPEED}).
     *
     * @return true when the slot is detached now (also when it already was); false on the client, while moving, or
     * when the bogie entity does not exist (its chunk is not loaded)
     */
    public static boolean detach(EntityTrainBase car, int slot) {
        checkSlot(slot);
        if (car.level().isClientSide || car.isRemoved()) {
            return false;
        }
        if (car.isBogieDetached(slot)) {
            return true;
        }
        if (Math.abs(car.getSpeed()) > STOPPED_SPEED) {
            return false;
        }
        EntityBogie bogie = car.getBogie(slot);
        if (bogie == null || bogie.isRemoved()) {
            return false;
        }
        bogie.setDetached(true);
        car.setBogieDetachedState(slot, bogie, true);
        return true;
    }

    /**
     * Server: attaches a detached bogie to a detached slot of a car and snaps it to the slot position. The bogie may
     * come from another car or slot: then the bogie entities swap owners (see the class comment), including their
     * {@link #setBogieData bogie data}. The add-on checks compatibility and alignment before.
     *
     * @return false on the client, when the slot is not detached, the bogie is not detached, or the slot's current
     * bogie entity does not exist (its chunk is not loaded)
     */
    public static boolean attach(EntityTrainBase car, int slot, EntityBogie bogie) {
        checkSlot(slot);
        if (car.level().isClientSide || car.isRemoved() || bogie == null || bogie.isRemoved()) {
            return false;
        }
        if (!car.isBogieDetached(slot) || !bogie.isDetached()) {
            return false;
        }
        EntityTrainBase owner = bogie.getTrain();
        int ownerSlot = bogie.getBogieId();
        if (owner == null || owner.isRemoved() || ownerSlot < 0 || ownerSlot > 1) {
            return false;
        }
        EntityBogie current = car.getBogie(slot);
        if (current == null || current.isRemoved()) {
            return false;
        }
        if (current != bogie) {
            // swap owners: the slot's previous bogie goes to where the attached one came from (still detached there)
            CompoundTag dataHere = car.getBogieAddonData(slot);
            CompoundTag dataThere = owner.getBogieAddonData(ownerSlot);
            owner.bogieController.setBogieRef(ownerSlot, current);
            owner.setBogieEntityId(ownerSlot, current.getId());
            current.rebind(owner, ownerSlot);
            current.setFront(owner.getTrainDirection() == ownerSlot);
            owner.setBogieDetachedState(ownerSlot, current, true);
            owner.setBogieAddonData(ownerSlot, dataHere);

            car.bogieController.setBogieRef(slot, bogie);
            car.setBogieEntityId(slot, bogie.getId());
            bogie.rebind(car, slot);
            car.setBogieAddonData(slot, dataThere);
        }
        bogie.setFront(car.getTrainDirection() == slot);
        Vec3 p = getSlotPosition(car, slot);
        float yaw = NGTMath.wrapAngle(slot == 0 ? car.getYRot() : car.getYRot() + 180.0F);
        bogie.placeAt(p.x, p.y, p.z, yaw, slot == 0 ? car.getXRot() : -car.getXRot());
        bogie.setDetached(false);
        car.setBogieDetachedState(slot, bogie, false);
        return true;
    }

    /**
     * Server: moves a detached bogie along the rail under it ({@code distance} blocks, positive = the rail's own
     * direction there); it follows the rail onto the next one.
     *
     * @return false when the bogie is not detached or there is no rail under it / at the target
     */
    public static boolean moveAlongRail(EntityBogie bogie, double distance) {
        if (bogie.level().isClientSide || !bogie.isDetached()) {
            return false;
        }
        return bogie.moveAlongRail(distance);
    }

    /** Server: places a detached bogie anywhere (no rail needed). @return false when it is not detached */
    public static boolean moveDetachedBogie(EntityBogie bogie, double x, double y, double z, float yaw) {
        if (bogie.level().isClientSide || !bogie.isDetached()) {
            return false;
        }
        bogie.placeAt(x, y, z, yaw, bogie.getXRot());
        return true;
    }

    // ---- lift ----

    /** the lift offset of the car's body (blocks, 0 = normal; both sides) */
    public static float getLift(EntityTrainBase car) {
        return car.getLiftOffset();
    }

    /** Server: holds the car's body this far above its normal position (clamped to [0, EntityTrainBase.MAX_LIFT]) */
    public static void setLift(EntityTrainBase car, float lift) {
        if (!car.level().isClientSide) {
            car.setLiftOffset(lift);
        }
    }

    // ---- immobilized ----

    /** the car has a detached bogie or a lifted body */
    public static boolean isImmobilized(EntityTrainBase car) {
        return car.isMaintenanceImmobilized();
    }

    /**
     * nobody can get on the car (its driver seat by a bogie click, its seats, a motorman): the car has a detached bogie
     * or a lifted body. Riders already on board stay. Both sides.
     */
    public static boolean isMountBlocked(EntityTrainBase car) {
        return car.isMaintenanceImmobilized();
    }

    /** some car of the formation has a detached bogie or a lifted body: RTM holds the formation's speed at 0 */
    public static boolean isImmobilized(Formation formation) {
        for (FormationEntry entry : formation.entries) {
            if (entry != null && entry.train != null && entry.train.isMaintenanceImmobilized()) {
                return true;
            }
        }
        return false;
    }

    // ---- bogie data ----

    /** a copy of the add-on's data of the car's bogie slot (empty when there is none; both sides) */
    public static CompoundTag getBogieData(EntityTrainBase car, int slot, String namespace) {
        checkNamespace(namespace);
        CompoundTag all = car.getBogieAddonData(checkSlot(slot));
        return all.contains(namespace, 10) ? all.getCompound(namespace).copy() : new CompoundTag();
    }

    /** Server: replaces the add-on's data of the car's bogie slot (null or empty removes it) */
    public static void setBogieData(EntityTrainBase car, int slot, String namespace, CompoundTag tag) {
        checkNamespace(namespace);
        if (car.level().isClientSide) {
            return;
        }
        CompoundTag all = car.getBogieAddonData(checkSlot(slot));
        if (tag == null || tag.isEmpty()) {
            all.remove(namespace);
        } else {
            all.put(namespace, tag.copy());
        }
        car.setBogieAddonData(slot, all);
    }

    private static int checkSlot(int slot) {
        if (slot != 0 && slot != 1) {
            throw new IllegalArgumentException("bogie slot must be 0 or 1: " + slot);
        }
        return slot;
    }

    private static void checkNamespace(String namespace) {
        if (namespace == null || namespace.isEmpty()) {
            throw new IllegalArgumentException("bogie data namespace must be the add-on's mod id");
        }
    }
}
