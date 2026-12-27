package tw.com.c_trec.rtmr.train.weather;

import dev.architectury.event.events.client.ClientTickEvent;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.train.CarsByChunk;
import tw.com.c_trec.rtmr.train.standing.CarPose;

import java.util.ArrayList;
import java.util.List;

/**
 * The cars that keep rain and snow out, where they are drawn in a frame. Nothing is done while nobody asks, so weather need
 * not be looked at: without it nobody does. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class TrainShelter {
    /** rain and snow are drawn up to 64 blocks away by the mods that draw them farthest, and a car is long */
    private static final double FARTHEST = 96.0D;
    /** in ticks: how long cars are looked for after the last question */
    private static final int KEPT_LOOKING = 20;

    /** a car with its roof, {@code pose} as in one frame */
    record Car(CarPose pose, CarRoof roof) {
        boolean isOver(double x, double y, double z) {
            Vec3 place = this.pose.toLocal(x, y, z);
            return this.roof.isOver(place.x, place.y, place.z);
        }
    }

    private static final List<EntityTrainBase> TRAINS = new ArrayList<>();
    private static final CarsByChunk<Car> CARS = new CarsByChunk<>();
    private static ClientLevel level;
    private static int ticks, asked = -KEPT_LOOKING - 1;
    /** the tick and the part of it that {@link #CARS} are of */
    private static int placedIn = -1;
    private static float placedAt;

    private TrainShelter() {
    }

    public static void init() {
        ClientTickEvent.CLIENT_POST.register(TrainShelter::tick);
    }

    private static void tick(Minecraft mc) {
        ++ticks;
        TRAINS.clear();
        level = mc.level;
        if (level == null) CARS.clear();
        if (level == null || ticks - asked > KEPT_LOOKING) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof EntityTrainBase train && train.position().distanceToSqr(eye) < FARTHEST * FARTHEST) TRAINS.add(train);
        }
    }

    /** the cars as they are drawn at this part of the tick */
    static CarsByChunk<Car> cars(float partialTick) {
        asked = ticks;
        if (placedIn == ticks && placedAt == partialTick) return CARS;
        placedIn = ticks;
        placedAt = partialTick;
        CARS.clear();
        // the trains of a level that was left are still listed until the next tick
        if (Minecraft.getInstance().level != level) return CARS;
        for (EntityTrainBase train : TRAINS) {
            CarRoof roof = CarRoof.of(train);
            if (roof != null) place(new Car(CarPose.of(train, partialTick), roof));
        }
        return CARS;
    }

    private static void place(Car car) {
        CarPose pose = car.pose;
        double width = car.roof.wider().halfWidth(), length = car.roof.wider().halfLength(), height = Math.max(0.0D, car.roof.top());
        CARS.add(car, pose.ox, pose.oz, Math.abs(pose.m00) * width + Math.abs(pose.m01) * height + Math.abs(pose.m02) * length,
                Math.abs(pose.m20) * width + Math.abs(pose.m21) * height + Math.abs(pose.m22) * length);
    }

    /** a car is over the place at this part of the tick, or around it */
    static boolean isDry(double x, double y, double z, float partialTick) {
        for (Car car : cars(partialTick).near(x, z)) {
            if (car.isOver(x, y, z)) return true;
        }
        return false;
    }

    /** as {@link #isDry(double, double, double, float)}, where the cars are after the last tick */
    public static boolean isDry(double x, double y, double z) {
        return isDry(x, y, z, 1.0F);
    }
}
