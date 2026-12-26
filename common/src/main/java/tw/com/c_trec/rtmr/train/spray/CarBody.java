package tw.com.c_trec.rtmr.train.spray;

import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import net.minecraft.world.phys.Vec3;

/**
 * Where the body of a car is, for snow that must stay out of it. {@code middle}: on the rails under the middle of the car,
 * {@code ahead}: towards its first bogie, {@code half}: from the middle to the couplers, {@code floor}: above the rails
 */
record CarBody(Vec3 middle, Vec3 ahead, Vec3 right, Vec3 up, double half, double floor) {
    /** from the middle to the outside of the walls, for the widest usual cars */
    static final double ASIDE = 1.5D;
    static final double HEIGHT = 3.0D;
    private static final double SHORTEST = 0.1D;

    /** a place as the car sees it */
    record Place(double along, double aside, double above) {
    }

    /** null while the client does not know the whole car */
    static CarBody of(EntityTrainBase train) {
        EntityBogie first = train.getBogie(0), second = train.getBogie(1);
        ModelSetVehicleBase<TrainConfig> model = train.getResourceState().getResourceSet();
        if (first == null || second == null || model == null) return null;
        Vec3 axis = first.position().subtract(second.position());
        if (axis.horizontalDistance() < SHORTEST) return null;
        Vec3 ahead = axis.normalize(), right = ahead.cross(new Vec3(0.0D, 1.0D, 0.0D)).normalize();
        return new CarBody(train.position(), ahead, right, right.cross(ahead), model.getConfig().trainDistance, train.getVehicleYOffset());
    }

    CarBody movedTo(Vec3 place) {
        return new CarBody(place, this.ahead, this.right, this.up, this.half, this.floor);
    }

    Vec3 at(double along, double aside, double above) {
        return new Vec3(this.middle.x + this.ahead.x * along + this.right.x * aside + this.up.x * above,
                this.middle.y + this.ahead.y * along + this.right.y * aside + this.up.y * above,
                this.middle.z + this.ahead.z * along + this.right.z * aside + this.up.z * above);
    }

    Place place(double x, double y, double z) {
        double dx = x - this.middle.x, dy = y - this.middle.y, dz = z - this.middle.z;
        return new Place(dx * this.ahead.x + dy * this.ahead.y + dz * this.ahead.z, dx * this.right.x + dy * this.right.y + dz * this.right.z,
                dx * this.up.x + dy * this.up.y + dz * this.up.z);
    }

    boolean contains(Place place) {
        return Math.abs(place.along) < this.half && Math.abs(place.aside) < ASIDE && place.above > this.floor && place.above < this.floor + HEIGHT;
    }

    /** a car stands at the place on the rails */
    boolean covers(Vec3 onRails) {
        Place place = this.place(onRails.x, onRails.y, onRails.z);
        return Math.abs(place.along) < this.half && Math.abs(place.aside) < ASIDE && Math.abs(place.above) < this.floor;
    }
}
