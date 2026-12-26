package tw.com.c_trec.rtmr.rail;

import dev.architectury.event.events.client.ClientTickEvent;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityTurnTableCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Rails under snow in a thunderstorm, part of the snow on roadbeds ({@link RoadbedSnow}, the same option): where the
 * roadbed is white and the storm brings snow, it rises over the whole roadbed until the rails are gone, the wheels of
 * trains lay them bare, and as long as the storm goes on they are covered again. A picture of this client only. It has a
 * list of its own per rail core, since a passing train changes it many times while the roadbed stays as it is.
 */
@Environment(EnvType.CLIENT)
public final class StormSnow {
    /** a rail under a moving train is compiled again after this time at the earliest */
    private static final int TRAIN_TICKS = 3;
    /** cells of tracks compiled per tick, over all rails */
    private static final int CELLS_PER_TICK = 900;
    /** how often rails are looked at for more snow on them */
    private static final int SCAN_TICKS = 20;
    /** cells that change soon after each other are compiled together */
    private static final int BATCH_TICKS = 100;
    /** a rail drawn this many ticks ago is still on the screen */
    private static final int DRAWN_TICKS = 20;
    /** the snow a roadbed is found to have within this time after it was first seen was there before */
    private static final int NEW_TICKS = 400;
    /** the outer wheels of a bogie are this far from its middle: the wheelbase of most is 2.1 to 2.3 */
    private static final double WHEELS = 1.1D;
    /** the client moves bogies between the places the server sends, which cuts corners a little */
    private static final double BESIDE_TRACK = 0.3D;
    /** between two bogies the car is looked at along the straight line, beside which a sharp curve runs */
    private static final double BESIDE_CAR = 0.6D;
    /** of tracks that lie closer together than that a train runs on the nearest one, and on those no more than this beside it */
    private static final double SAME_TRACK = 0.03D;
    private static final double CAR_STEP = 1.0D;
    /** how often what stands on the rails is looked at */
    private static final int STANDING_TICKS = 20;
    /** a bogie that is farther from its last place was not moved along the rails */
    private static final double FARTHEST_MOVE = 16.0D;

    /** a storm that is there so soon after the level was not seen beginning: the client is told of the weather a little later */
    private static final int JOIN_TICKS = 100;

    private static ClientLevel level;
    private static int followedSince;
    private static final ReferenceLinkedOpenHashSet<StormSnowState> STATES = new ReferenceLinkedOpenHashSet<>();
    /** the states with a rail in a chunk */
    private static final Long2ObjectOpenHashMap<List<StormSnowState>> BY_CHUNK = new Long2ObjectOpenHashMap<>();
    /** those whose list shows snow where wheels were, and those that are to be compiled for another reason */
    private static final ReferenceLinkedOpenHashSet<StormSnowState> PASSED = new ReferenceLinkedOpenHashSet<>();
    private static final ReferenceLinkedOpenHashSet<StormSnowState> CHANGED = new ReferenceLinkedOpenHashSet<>();
    /** where the bogies were in the last tick, by entity id */
    private static Int2ObjectMap<Vec3> bogies = new Int2ObjectOpenHashMap<>();
    /** counts the ticks of storm: between storms the snow stays as it is */
    static int clock;
    private static int ticks;
    private static int nextCompile;
    private static int compiles;
    private static boolean isStorm;

    private StormSnow() {
    }

    public static void init() {
        ClientTickEvent.CLIENT_POST.register(StormSnow::tick);
    }

    // ---- which rails ----

    /** the roadbed of {@code core} is being compiled: where it has snow now is known */
    static void roadbedCompiled(TileEntityLargeRailCore core) {
        if (core.stormSnow == null) {
            if (!isStorm || !canCarry(core)) return;
            add(core, clock + NEW_TICKS);
        }
        core.stormSnow.isOutdated = true;
        CHANGED.add(core.stormSnow);
    }

    /** the blocks of a turntable are its whole disc, and its rails turn */
    private static boolean canCarry(TileEntityLargeRailCore core) {
        return core.roadbedSnow != null && core.roadbedSnow.bed == RoadbedSnowState.Bed.CARRIES_SNOW && !(core instanceof TileEntityTurnTableCore);
    }

    private static void add(TileEntityLargeRailCore core, int newUntil) {
        core.stormSnow = new StormSnowState(core, newUntil);
        STATES.add(core.stormSnow);
    }

    private static void remove(StormSnowState state) {
        STATES.remove(state);
        PASSED.remove(state);
        CHANGED.remove(state);
        isNew(state);
        unlist(state);
        state.freeList();
        if (state.core.stormSnow == state) state.core.stormSnow = null;
    }

    private static void unlist(StormSnowState state) {
        for (long chunk : state.chunks) {
            List<StormSnowState> there = BY_CHUNK.get(chunk);
            if (there == null) continue;
            there.remove(state);
            if (there.isEmpty()) BY_CHUNK.remove(chunk);
        }
    }

    private static void follow(ClientLevel next) {
        for (StormSnowState state : new ArrayList<>(STATES)) remove(state);
        bogies.clear();
        level = next;
        followedSince = ticks;
        isStorm = false;
    }

    // ---- time ----

    private static void tick(Minecraft mc) {
        ClientLevel current = RoadbedSnow.isEnabled() ? mc.level : null;
        if (current != level) follow(current);
        if (level == null || mc.isPaused()) return;
        boolean storm = level.isThundering();
        if (storm && !isStorm) begin();
        isStorm = storm;
        if (storm) ++clock;
        ++ticks;
        if (STATES.isEmpty()) return;
        if (!BY_CHUNK.isEmpty()) trains();
        if (ticks % SCAN_TICKS == 0) scan();
        if (ticks >= nextCompile) compileNext();
    }

    /** the rails that are there when a storm begins are bare; those first seen in it are taken as buried */
    private static void begin() {
        int newUntil = ticks - followedSince < JOIN_TICKS ? clock + NEW_TICKS : clock;
        for (TileEntityLargeRailCore core : RoadbedSnow.cores()) {
            if (core.stormSnow != null || core.isRemoved() || !canCarry(core)) continue;
            add(core, newUntil);
            CHANGED.add(core.stormSnow);
        }
    }

    private static void scan() {
        for (StormSnowState state : new ArrayList<>(STATES)) {
            boolean isOver = !isStorm && state.isEmpty() && !state.isOutdated && !state.isDue && !PASSED.contains(state) && !CHANGED.contains(state);
            if (state.core.isRemoved() || isOver) remove(state);
            else if (isStorm && clock >= state.nextChange && ticks - state.compiledAt >= BATCH_TICKS || state.hasOtherEnds()) CHANGED.add(state);
        }
    }

    // ---- trains ----

    private static void trains() {
        Int2ObjectMap<Vec3> now = new Int2ObjectOpenHashMap<>();
        for (Entity entity : level.entitiesForRendering()) {
            boolean isLookedAt = (ticks + entity.getId()) % STANDING_TICKS == 0;
            if (entity instanceof EntityBogie bogie) {
                Vec3 at = bogie.position(), before = bogies.get(bogie.getId());
                now.put(bogie.getId(), at);
                if (before == null || before.distanceToSqr(at) > FARTHEST_MOVE * FARTHEST_MOVE) before = at;
                if (isLookedAt || !before.equals(at)) pass(before, at, way(bogie), WHEELS, BESIDE_TRACK);
            } else if (entity instanceof EntityTrainBase train && isLookedAt) {
                standing(train);
            }
        }
        bogies = now;
    }

    /** the snow stays away as long as a car is over the rails */
    private static void standing(EntityTrainBase train) {
        EntityBogie front = train.getBogie(0), rear = train.getBogie(1);
        ModelSetVehicleBase<TrainConfig> model = train.getResourceState().getResourceSet();
        if (front == null || rear == null || model == null) return;
        Vec3 car = front.position().subtract(rear.position());
        double overhang = model.getConfig().trainDistance - car.length() / 2.0D;
        pass(rear.position(), front.position(), car, CAR_STEP / 2.0D, BESIDE_CAR);
        for (double out = CAR_STEP / 2.0D; out < overhang; out += CAR_STEP) {
            shelter(front.position().add(car.normalize().scale(out)), car);
            shelter(rear.position().subtract(car.normalize().scale(out)), car);
        }
    }

    private static Vec3 way(EntityBogie bogie) {
        return new Vec3(NGTMath.sin(bogie.getYRot()), 0.0D, NGTMath.cos(bogie.getYRot()));
    }

    private static void shelter(Vec3 at, Vec3 way) {
        StormSnowState.Wheels wheels = new StormSnowState.Wheels(at, way, CAR_STEP / 2.0D);
        for (StormSnowState state : near(at)) state.shelter(wheels, BESIDE_CAR, clock);
    }

    private static List<StormSnowState> near(Vec3 at) {
        return BY_CHUNK.getOrDefault(ChunkPos.asLong(Mth.floor(at.x) >> 4, Mth.floor(at.z) >> 4), List.of());
    }

    private static void pass(Vec3 from, Vec3 to, Vec3 way, double reach, double aside) {
        int steps = Mth.ceil(from.distanceTo(to) / CAR_STEP);
        for (int i = steps == 0 ? 0 : 1; i <= steps; ++i) {
            Vec3 at = steps == 0 ? to : from.lerp(to, (double) i / steps);
            StormSnowState.Wheels wheels = new StormSnowState.Wheels(at, way, reach);
            List<StormSnowState> near = near(at);
            double nearest = aside;
            for (StormSnowState state : near) nearest = state.beside(wheels, nearest);
            for (StormSnowState state : near) state.pass(wheels, Math.min(aside, nearest + SAME_TRACK), clock, near);
        }
    }

    /** the list of {@code state} shows snow where there is none any more */
    static void isWrong(StormSnowState state) {
        PASSED.add(state);
    }

    // ---- the lists ----

    /** flags the lists to be compiled, rails under trains first, until the share of the tick is used up */
    private static void compileNext() {
        int cells = 0;
        for (ReferenceLinkedOpenHashSet<StormSnowState> waiting : List.of(PASSED, CHANGED)) {
            // reading one rail can add others
            for (StormSnowState state : new ArrayList<>(waiting)) {
                if (cells >= CELLS_PER_TICK) break;
                if (state.core.isRemoved()) {
                    waiting.remove(state);
                    continue;
                }
                // out of the picture it can wait; once read, wheels find the rails there too
                boolean isDrawn = ticks - state.drawnAt <= DRAWN_TICKS;
                if (state.isOutdated && (isDrawn || state.blankets.isEmpty())) {
                    read(state);
                    cells += state.cells();
                }
                if (state.blankets.isEmpty() && state.isEmpty()) {
                    waiting.remove(state);
                    continue;
                }
                if (!isDrawn || waiting == PASSED && ticks - state.compiledAt < TRAIN_TICKS) continue;
                PASSED.remove(state);
                CHANGED.remove(state);
                state.isDue = true;
                state.compiledAt = ticks;
                cells += state.cells();
            }
        }
        nextCompile = ticks + Math.max(1, cells / CELLS_PER_TICK);
    }

    private static void read(StormSnowState state) {
        isNew(state);
        unlist(state);
        state.read(level, clock, isStorm, RoadbedSnow.isTerrainLight());
        for (long chunk : state.chunks) BY_CHUNK.computeIfAbsent(chunk, key -> new ArrayList<>()).add(state);
        isNew(state);
    }

    /** the rails of {@code state} are not what others near it have seen */
    private static void isNew(StormSnowState state) {
        for (StormSnowState other : near(state)) {
            if (other != state && other.hasCrossings()) CHANGED.add(other);
            other.forgetCrossings();
        }
    }

    static Set<StormSnowState> near(StormSnowState state) {
        Set<StormSnowState> near = new ReferenceLinkedOpenHashSet<>();
        for (long chunk : state.chunks) near.addAll(BY_CHUNK.getOrDefault(chunk, List.of()));
        return near;
    }

    /** each time {@code core} is drawn, or could be; true when its list is to be compiled first */
    public static boolean isDue(TileEntityLargeRailCore core) {
        if (core.stormSnow == null) return false;
        core.stormSnow.drawnAt = ticks;
        return core.stormSnow.isDue;
    }

    /** which compile the list of {@code core} is from, 0 when it has none */
    public static int compile(TileEntityLargeRailCore core) {
        return core.stormSnow == null ? 0 : core.stormSnow.compile;
    }

    /** with the block atlas bound; {@code x}, {@code y}, {@code z}: the block of the core as seen from the camera */
    public static void draw(TileEntityLargeRailCore core, double x, double y, double z) {
        StormSnowState state = core.stormSnow;
        if (state == null || RoadbedSnow.isDrawnWithoutSnow()) return;
        if (isDue(core) || !state.isEmpty() && !GLHelper.isValid(state.list)) compile(state);
        if (state.isEmpty()) return;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) x, (float) y, (float) z);
        GLHelper.callList(state.list);
        GL11.glPopMatrix();
    }

    private static void compile(StormSnowState state) {
        state.compiled(++compiles, clock, near(state));
        if (state.isEmpty()) return;
        if (!GLHelper.isValid(state.list)) state.list = GLHelper.generateGLList(state.list);
        GLHelper.startCompile(state.list);
        NGTTessellator.instance.startDrawing(GL11.GL_QUADS);
        state.draw(NGTTessellator.instance, SnowTexture.get(), clock, near(state));
        NGTTessellator.instance.draw();
        GLHelper.endCompile();
    }
}
