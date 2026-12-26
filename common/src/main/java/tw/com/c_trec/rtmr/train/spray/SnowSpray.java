package tw.com.c_trec.rtmr.train.spray;

import dev.architectury.event.events.client.ClientTickEvent;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import tw.com.c_trec.rtmr.rail.RoadbedSnow;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Snow whirled up by trains, part of the snow on roadbeds ({@link RoadbedSnow}, the same option): where the roadbed below
 * a bogie is white, the faster the car really moves on this client the more of it goes up. A picture of this client only.
 */
@Environment(EnvType.CLIENT)
public final class SnowSpray {
    /** a car that is farther from its last place was not moved along the rails */
    private static final double FARTHEST_MOVE = 16.0D;
    /** the client moves cars unevenly from tick to tick */
    private static final double STEADY = 0.35D;
    private static final int FARTHEST = 128, ALL_UP_TO = 40;
    private static final double SHARE_FARTHEST = 0.2D;
    /** cars closer than this whirl up snow out of the picture too, and beyond only within the widest picture */
    private static final double NEAR = 48.0D;
    private static final double PICTURE = Math.cos(Math.toRadians(75.0D));
    private static final int MOST = 3000;
    /** puffs that live this long on average fill the budget and no more */
    private static final int LIFETIME = 34;
    private static final int RAILS_BELOW = 3;
    /** the outer wheels of a bogie are this far from its middle */
    private static final double WHEELS = 1.1D;
    /** what the first car finds lying on the track is more than what is left for the others */
    private static final double FIRST = 1.6D, FIRST_IN_STORM = 2.6D, OTHERS_IN_STORM = 1.3D;
    /** how many puffs these places give for each one on a side of a bogie */
    private static final double DRAUGHT = 1.6D, TRAIL = 3.0D, FLAKES = 0.6D;
    private static final double BESIDE_COUPLER = 1.0D;

    private static final RandomSource RANDOM = RandomSource.create();
    private static ClientLevel level;
    private static Int2ObjectMap<Car> cars = new Int2ObjectOpenHashMap<>();
    private static final Long2ObjectMap<List<CarBody>> BODIES = new Long2ObjectOpenHashMap<>();
    static SnowCloud cloud;

    /** {@code step}: blocks per tick, positive towards the first bogie */
    private record Car(EntityTrainBase train, CarBody body, Vec3 before, double step) {
        double speed() {
            return Math.abs(this.step);
        }

        /** the end that goes first, as a side of the car */
        double front() {
            return Math.signum(this.step);
        }
    }

    /** a car that whirls up snow, with the puffs of this tick when nothing limits them: on each side of a bogie over snow, under the car and behind the train */
    private record Source(Car car, SprayStrength strength, List<EntityBogie> snowy, double onSide, double underCar, double behindTrain) {
        double wanted() {
            return 2.0D * this.snowy.size() * this.onSide * (1.0D + FLAKES) + this.underCar + this.behindTrain;
        }
    }

    private SnowSpray() {
    }

    public static void init() {
        ClientTickEvent.CLIENT_POST.register(SnowSpray::tick);
    }

    private static void tick(Minecraft mc) {
        ClientLevel current = RoadbedSnow.isEnabled() ? mc.level : null;
        if (current != level) follow(current);
        if (level == null || mc.isPaused()) return;
        look();
        // the game forgets its particles when resources are loaded again
        if (cloud != null && (!cloud.isAlive() || ++cloud.unticked > 2)) cloud = null;
        if (cars.isEmpty()) return;
        if (cloud != null) cloud.stayOutOfCars();
        whirl(mc);
    }

    private static void follow(ClientLevel next) {
        level = next;
        cars.clear();
        BODIES.clear();
        if (cloud != null) cloud.remove();
        cloud = null;
    }

    // ---- the cars ----

    private static void look() {
        Int2ObjectMap<Car> now = new Int2ObjectOpenHashMap<>();
        BODIES.clear();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof EntityTrainBase train)) continue;
            CarBody body = CarBody.of(train);
            if (body == null) continue;
            Car last = cars.get(train.getId());
            Vec3 before = last == null || last.body.middle().distanceToSqr(body.middle()) > FARTHEST_MOVE * FARTHEST_MOVE ? body.middle() : last.body.middle();
            double moved = body.middle().subtract(before).dot(body.ahead());
            Car car = new Car(train, body, before, last == null ? moved : Mth.lerp(STEADY, last.step, moved));
            now.put(train.getId(), car);
            list(body);
        }
        cars = now;
    }

    /** by all chunks the car is in or close to */
    private static void list(CarBody body) {
        double x = Math.abs(body.ahead().x) * body.half() + 2.0D * CarBody.ASIDE, z = Math.abs(body.ahead().z) * body.half() + 2.0D * CarBody.ASIDE;
        for (int cx = Mth.floor(body.middle().x - x) >> 4; cx <= Mth.floor(body.middle().x + x) >> 4; ++cx) {
            for (int cz = Mth.floor(body.middle().z - z) >> 4; cz <= Mth.floor(body.middle().z + z) >> 4; ++cz) {
                BODIES.computeIfAbsent(ChunkPos.asLong(cx, cz), key -> new ArrayList<>()).add(body);
            }
        }
    }

    static List<CarBody> bodiesNear(double x, double z) {
        return BODIES.isEmpty() ? List.of() : BODIES.getOrDefault(ChunkPos.asLong(Mth.floor(x) >> 4, Mth.floor(z) >> 4), List.of());
    }

    /** when the eye is in a car: that one and those near it, as they are drawn and seen from the eye */
    static List<CarBody> carsAround(Vec3 eye, float partialTick) {
        List<CarBody> near = new ArrayList<>();
        boolean isInside = false;
        for (Car car : cars.values()) {
            if (car.body.middle().distanceToSqr(eye) > NEAR * NEAR) continue;
            CarBody seen = car.body.movedTo(car.before.lerp(car.body.middle(), partialTick).subtract(eye));
            near.add(seen);
            isInside |= seen.contains(seen.place(0.0D, 0.0D, 0.0D));
        }
        return isInside ? near : List.of();
    }

    private static boolean isCarAt(CarBody self, Vec3 onRails) {
        for (CarBody body : bodiesNear(onRails.x, onRails.z)) {
            if (body != self && body.covers(onRails)) return true;
        }
        return false;
    }

    private static boolean isSnowy(EntityBogie bogie) {
        if (bogie.isDetached()) return false;
        TileEntityLargeRailBase rail = TileEntityLargeRailBase.getRailFromCoordinates(level, bogie.getX(), bogie.getY() + 0.5D, bogie.getZ(), Mth.floor(bogie.getY()) - RAILS_BELOW);
        TileEntityLargeRailCore core = rail == null ? null : rail.getRailCore();
        return core != null && core.roadbedSnow != null && core.roadbedSnow.isSnowy(rail.getBlockPos().asLong());
    }

    // ---- the snow ----

    /** how many puffs there may be, by the game's own setting for particles */
    static int budget(Minecraft mc) {
        return switch (mc.options.particles().get()) {
            case ALL -> MOST;
            case DECREASED -> MOST * 2 / 5;
            case MINIMAL -> MOST / 10;
        };
    }

    private static void whirl(Minecraft mc) {
        List<Source> sources = new ArrayList<>();
        double wanted = 0.0D;
        int budget = budget(mc);
        for (Car car : cars.values()) {
            Source source = source(car, share(mc.gameRenderer.getMainCamera(), car.body.middle()) * budget / MOST);
            if (source == null) continue;
            sources.add(source);
            wanted += source.wanted();
        }
        if (sources.isEmpty()) return;
        if (cloud == null) {
            cloud = new SnowCloud(level);
            mc.particleEngine.add(cloud);
        }
        double left = Math.min(1.0D, (double) budget / LIFETIME / wanted);
        for (Source source : sources) {
            if (cloud.size() < budget) whirl(source, left);
        }
    }

    /** 1 near the camera, 0 where nothing is to be seen */
    private static double share(Camera camera, Vec3 at) {
        Vec3 away = at.subtract(camera.getPosition());
        double distance = away.length();
        if (distance > FARTHEST) return 0.0D;
        Vector3f look = camera.getLookVector();
        if (distance > NEAR && away.x * look.x + away.y * look.y + away.z * look.z < distance * PICTURE) return 0.0D;
        return Mth.clampedMap(distance, ALL_UP_TO, FARTHEST, 1.0D, SHARE_FARTHEST);
    }

    /** null when the car leaves the snow where it is */
    private static Source source(Car car, double share) {
        if (share <= 0.0D) return null;
        SprayStrength strength = SprayStrength.of(car.speed() * SprayStrength.KMH);
        if (strength.isNone()) return null;
        List<EntityBogie> snowy = Stream.of(car.train.getBogie(0), car.train.getBogie(1)).filter(SnowSpray::isSnowy).toList();
        if (snowy.isEmpty()) return null;
        double end = (car.body.half() + BESIDE_COUPLER) * car.front();
        boolean isFirst = !isCarAt(car.body, car.body.at(end, 0.0D, 0.0D)), isLast = !isCarAt(car.body, car.body.at(-end, 0.0D, 0.0D));
        boolean isStorm = level.isThundering();
        double more = isFirst ? isStorm ? FIRST_IN_STORM : FIRST : isStorm ? OTHERS_IN_STORM : 1.0D;
        double puffs = strength.puffs() * share;
        return new Source(car, strength, snowy, puffs * more, puffs * more * DRAUGHT, isLast ? puffs * TRAIL : 0.0D);
    }

    private static void whirl(Source source, double left) {
        for (EntityBogie bogie : source.snowy) {
            double along = source.car.body.place(bogie.getX(), bogie.getY(), bogie.getZ()).along();
            for (int side = -1; side <= 1; side += 2) {
                for (int n = some(source.onSide * left); n > 0; --n) atWheels(source, along, side);
                for (int n = some(source.onSide * left * FLAKES); n > 0; --n) flake(source, along, side);
            }
        }
        for (int n = some(source.underCar * left); n > 0; --n) underCar(source);
        for (int n = some(source.behindTrain * left); n > 0; --n) behindTrain(source);
    }

    private static int some(double count) {
        return Mth.floor(count + RANDOM.nextDouble());
    }

    private static double between(double from, double to) {
        return from + (to - from) * RANDOM.nextDouble();
    }

    /** thrown out to the side by the wheels */
    private static void atWheels(Source source, double along, int side) {
        SprayStrength strength = source.strength;
        double high = RANDOM.nextDouble();
        SnowPuff.Look look = new SnowPuff.Look(between(0.15D, 0.3D), strength.size() * between(0.7D, 1.2D), strength.alpha(), lifetime(16.0D + 24.0D * strength.share()), strength.lift(), 0.0022D, 0.005D * strength.share(), false);
        add(source, along + between(-WHEELS, WHEELS), side * between(0.6D, 1.3D), between(-0.05D, 0.15D),
                strength.carried() * between(0.5D, 1.2D), side * strength.outward() * between(0.4D, 1.6D), rise(strength) * (0.2D + 0.8D * high * high), look);
    }

    /** the draught between the bogies takes what lies along the track with it */
    private static void underCar(Source source) {
        SprayStrength strength = source.strength;
        int side = RANDOM.nextBoolean() ? 1 : -1;
        double half = source.car.body.half();
        SnowPuff.Look look = new SnowPuff.Look(between(0.2D, 0.35D), strength.size() * between(0.6D, 1.0D), 0.85F * strength.alpha(), lifetime(14.0D + 20.0D * strength.share()), strength.lift(), 0.0022D, 0.006D * strength.share(), false);
        add(source, between(-half, half), side * between(0.9D, 1.5D), between(-0.05D, 0.2D),
                strength.carried() * between(0.6D, 1.4D), side * strength.outward() * between(0.2D, 1.1D), rise(strength) * between(0.1D, 0.6D), look);
    }

    /** the air closing behind the last car pulls the snow up and after it */
    private static void behindTrain(Source source) {
        SprayStrength strength = source.strength;
        double high = RANDOM.nextDouble();
        SnowPuff.Look look = new SnowPuff.Look(between(0.3D, 0.5D), strength.size() * between(1.0D, 1.6D), strength.alpha(), lifetime(28.0D + 50.0D * strength.share()), strength.lift(), 0.0018D, 0.012D * strength.share(), false);
        add(source, -source.car.front() * source.car.body.half(), between(-1.3D, 1.3D), between(-0.05D, 0.35D * strength.height() * high),
                strength.carried() * between(0.6D, 1.7D), strength.outward() * between(-0.8D, 0.8D), rise(strength) * between(0.1D, 1.1D), look);
    }

    private static void flake(Source source, double along, int side) {
        SprayStrength strength = source.strength;
        double size = between(0.02D, 0.05D);
        SnowPuff.Look look = new SnowPuff.Look(size, size, 0.9F, lifetime(10.0D + 16.0D * strength.share()), 0.0D, 0.011D, 0.01D * strength.share(), true);
        add(source, along + between(-WHEELS, WHEELS), side * between(0.8D, 1.4D), between(0.0D, 0.2D),
                strength.carried() * between(0.6D, 1.8D), side * strength.outward() * between(0.5D, 2.5D), (0.03D + 0.17D * strength.share()) * between(0.2D, 1.3D), look);
    }

    /** the speed upwards that brings most of a grown puff to the height of the cloud */
    private static double rise(SprayStrength strength) {
        return 0.12D * Math.max(0.1D, strength.height() - 1.2D * strength.size()) + 0.01D;
    }

    private static int lifetime(double ticks) {
        return (int) (ticks * between(0.7D, 1.3D));
    }

    /** the place and speed as the car sees them, {@code carried}: along the track, as a part of its speed */
    private static void add(Source source, double along, double aside, double above, double carried, double outward, double upward, SnowPuff.Look look) {
        CarBody body = source.car.body;
        // all along the way of this tick; new snow is seen from the next tick on, when the car is drawn on its way from here
        double late = source.car.step * RANDOM.nextDouble();
        Vec3 speed = body.ahead().scale(source.car.step * carried).add(body.right().scale(outward)).add(0.0D, upward, 0.0D);
        cloud.add(new SnowPuff(body.at(along - late, aside, above), speed, look, RANDOM.nextInt() >>> 1));
    }
}
