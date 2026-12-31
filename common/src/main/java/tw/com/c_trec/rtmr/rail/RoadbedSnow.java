package tw.com.c_trec.rtmr.rail;

import dev.architectury.event.events.client.ClientTickEvent;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityTurnTableCore;
import jp.ngt.rtm.rail.util.RailMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat;
import tw.com.c_trec.rtmr.platform.client.ClientChunkEvents;

import java.util.Iterator;
import java.util.Objects;

/**
 * Snow on the roadbed of rails under open sky while the ground around carries snow (rtm.cfg Render/snowOnRoadbed): a
 * picture of this client only, part of the compiled roadbed list. The rails drawn with the option on are looked at again
 * when the ground near them changes, and their list is compiled again only when other blocks have snow than the list shows.
 */
@Environment(EnvType.CLIENT)
public final class RoadbedSnow {
    /** changes of the ground are collected this long: snowfall changes one block at a time */
    private static final int BATCH_TICKS = 20;
    /** rails looked at per tick after a change */
    private static final int CORES_PER_TICK = 8;
    /** every rail is looked at once in this time, for what no block change tells (light, plants) */
    private static final int POLL_TICKS = 200;
    /** a roadbed is compiled again once the ground near it was quiet for this long, */
    private static final int QUIET_TICKS = 40;
    /** and in snowfall, when it never is, after this time */
    private static final int LONGEST_WAIT_TICKS = 200;
    /** what is compiled again for snow, over all rails: about a millisecond a tick */
    private static final int BLOCKS_PER_TICK = 100;
    /** a block on which snow thins out takes as long as this many others, on a deck longer */
    private static final int FADE_COST = 4;
    private static final int DECK_FADE_COST = 10;
    /** a rail drawn this many ticks ago is still on the screen */
    private static final int DRAWN_TICKS = 20;

    private static boolean enabled;
    /** counts the switches of the option and of shader packs; a core compiled before the last one compiles its roadbed again */
    private static int generation;
    /** over how many blocks snow thins out where the roadbed beside it is bare, 0 = not at all */
    private static int fadeDistance;
    private static boolean withoutSnow;
    private static int compiles;

    private static ClientLevel level;
    /** the cores whose roadbed was compiled in {@link #level} with the option on, the one looked at longest ago first */
    private static final ReferenceLinkedOpenHashSet<TileEntityLargeRailCore> CORES = new ReferenceLinkedOpenHashSet<>();
    private static final ReferenceLinkedOpenHashSet<TileEntityLargeRailCore> TO_CHECK = new ReferenceLinkedOpenHashSet<>();
    /** the cores whose compiled snow is wrong, the one found first is compiled first */
    private static final ReferenceLinkedOpenHashSet<TileEntityLargeRailCore> OUTDATED = new ReferenceLinkedOpenHashSet<>();
    private static final LongOpenHashSet CHANGED_CHUNKS = new LongOpenHashSet();
    private static int ticks;
    private static int nextCompile;
    private static boolean shaderPack;

    private RoadbedSnow() {
    }

    public static void init() {
        ClientChunkEvents.CHUNK_LOAD.register(RoadbedSnow::chunkLoaded);
        ClientTickEvent.CLIENT_POST.register(RoadbedSnow::tick);
    }

    // ---- the option ----

    public static void configure(boolean on, int distance) {
        boolean same = enabled == on && (fadeDistance == distance || !on);
        enabled = on;
        fadeDistance = distance;
        if (same) return;
        ++generation;
        follow(null);
    }

    public static boolean isEnabled() {
        return enabled;
    }

    static int fadeDistance() {
        return fadeDistance;
    }

    /** RTM's own shader draws, which has to be told to read the light as the terrain's does */
    static boolean isTerrainLight() {
        return !shaderPack;
    }

    static boolean isDrawnWithoutSnow() {
        return withoutSnow;
    }

    /** the rails that are followed */
    static Iterable<TileEntityLargeRailCore> cores() {
        return CORES;
    }

    /** each time {@code core} is drawn: its roadbed is compiled again when the option was switched since */
    public static void beforeDraw(TileEntityLargeRailCore core) {
        if (core.roadbedSnowGeneration != generation) {
            core.roadbedSnowGeneration = generation;
            core.shouldRerenderBlock = true;
        }
        if (enabled && core.roadbedSnow != null) core.roadbedSnow.drawnAt = ticks;
    }

    /** {@code draw} draws the core with a bare roadbed, for a picture that outlasts the snow */
    public static void drawWithoutSnow(TileEntityLargeRailCore core, Runnable draw) {
        if (!enabled) {
            draw.run();
            return;
        }
        withoutSnow = true;
        if (hasSnow(core)) core.shouldRerenderBlock = true;
        try {
            draw.run();
        } finally {
            withoutSnow = false;
            // the list is bare now, whatever the state says
            if (hasSnow(core)) core.shouldRerenderBlock = true;
        }
    }

    private static boolean hasSnow(TileEntityLargeRailCore core) {
        return core.roadbedSnow != null && core.roadbedSnow.hasSnow();
    }

    // ---- while the roadbed is compiled ----

    /** the snow to compile into the roadbed of {@code core}, or null when it has none */
    public static RoadbedSnowLayer layer(TileEntityLargeRailCore core) {
        if (!enabled) {
            core.roadbedSnow = null;
            return null;
        }
        ClientLevel current = Minecraft.getInstance().level;
        // miniatures and moving machines have levels of their own, without ground around
        if (current == null || core.getLevel() != current) return null;
        if (current != level) follow(current);
        RoadbedSnowState state = core.roadbedSnow;
        if (state == null) core.roadbedSnow = state = new RoadbedSnowState();
        state.compile = ++compiles;
        learn(core, state);
        state.snowy = state.known.snowy();
        state.fade = SnowFade.of(current, core, state.known, state.fade, fadeDistance);
        state.compiledDeck = state.deck;
        state.compiledProfile = state.profile;
        state.compiledSides = state.sides;
        state.others.clear();
        CORES.add(core);
        OUTDATED.remove(core);
        StormSnow.roadbedCompiled(core);
        if (withoutSnow || !state.hasSnow()) return null;
        return state.deck == null ? new RoadbedSnowSheet(current, core, state, !shaderPack) : new RoadbedSnowDeck(current, core, state, !shaderPack);
    }

    /** the bed and the blocks of the core as they are now */
    private static void learn(TileEntityLargeRailCore core, RoadbedSnowState state) {
        RoadbedSnowState.Bed bedBefore = state.bed;
        state.bed = look(core, state);
        readBlocks(core, state);
        update(core, state, bedBefore);
    }

    /** the blocks with snow as they are now; the rails near them are looked at again when these or the bed are new */
    private static void update(TileEntityLargeRailCore core, RoadbedSnowState state, RoadbedSnowState.Bed bedBefore) {
        SnowCover.Found before = state.known;
        state.known = switch (state.bed) {
            case UNKNOWN -> before;
            case CARRIES_NONE, NO_ROADBED -> SnowCover.Found.none();
            case CARRIES_SNOW -> SnowCover.blocks(level, core, before, fadeDistance);
        };
        if (fadeDistance == 0 || state.bed == bedBefore && before.equals(state.known)) return;
        for (TileEntityLargeRailCore other : CORES) {
            if (other != core && isThere(other) && isNear(state, other.roadbedSnow)) TO_CHECK.add(other);
        }
    }

    private static boolean isNear(RoadbedSnowState a, RoadbedSnowState b) {
        return a.minX - fadeDistance <= b.maxX && b.minX - fadeDistance <= a.maxX && a.minZ - fadeDistance <= b.maxZ && b.minZ - fadeDistance <= a.maxZ;
    }

    /** the blocks of a rail beside the one that is looked at. It can be one that was never drawn: from now on its changes are followed too */
    static SnowCover.Found known(TileEntityLargeRailCore core) {
        if (!CORES.contains(core)) {
            if (core.roadbedSnow == null) core.roadbedSnow = new RoadbedSnowState();
            learn(core, core.roadbedSnow);
            CORES.add(core);
        }
        return core.roadbedSnow.known;
    }

    /** whether a rail that one looked at meets carries snow; it is not looked at further, which would lead on from rail to rail */
    static RoadbedSnowState.Bed bed(TileEntityLargeRailCore core) {
        if (core.roadbedSnow == null) core.roadbedSnow = new RoadbedSnowState();
        return CORES.contains(core) ? core.roadbedSnow.bed : look(core, core.roadbedSnow);
    }

    /** whether the rail carries snow as its models are now; the shape of its bed goes to the state */
    private static RoadbedSnowState.Bed look(TileEntityLargeRailCore core, RoadbedSnowState state) {
        ResourceStateRail prop = core.getResourceState();
        // the blocks of a turntable are its whole disc, a bed in the model is only under the track that turns on it
        if (core instanceof TileEntityTurnTableCore && !RoadbedSnowSheet.hasBallast(prop)) return RoadbedSnowState.Bed.NO_ROADBED;
        if (SnowCover.isSnow(prop.getBlockState())) return RoadbedSnowState.Bed.NO_ROADBED;
        if (!RoadbedSnowSheet.fits(prop)) return RoadbedSnowState.Bed.CARRIES_NONE;
        RailBed.Answer model = RailBed.of(core);
        if (model == null) return RoadbedSnowState.Bed.UNKNOWN;
        state.deck = model.deck();
        state.profile = model.profile();
        // what is beside the disc of a turntable turns, and the snow does not
        state.sides = core instanceof TileEntityTurnTableCore ? RailSides.NONE : model.sides();
        state.rails = model.rails();
        boolean carries = switch (model.kind()) {
            case CLOSED, DECK -> true;
            case OPEN -> RoadbedSnowSheet.hasBallast(prop);
            case PAVED, ROOFED -> false;
        };
        return carries ? RoadbedSnowState.Bed.CARRIES_SNOW : RoadbedSnowState.Bed.CARRIES_NONE;
    }

    private static void readBlocks(TileEntityLargeRailCore core, RoadbedSnowState state) {
        state.blocks = 0;
        state.minX = state.maxX = core.getBlockPos().getX();
        state.minZ = state.maxZ = core.getBlockPos().getZ();
        for (RailMap map : core.getAllRailMaps()) {
            for (int[] p : map.getExistingRailBlockList(core.getResourceState(), false)) {
                ++state.blocks;
                state.minX = Math.min(state.minX, p[0]);
                state.maxX = Math.max(state.maxX, p[0]);
                state.minZ = Math.min(state.minZ, p[2]);
                state.maxZ = Math.max(state.maxZ, p[2]);
            }
        }
    }

    // ---- changes of the ground ----

    /** a block of the client's level changed */
    public static void blockChanged(BlockPos pos, BlockState oldState, BlockState newState) {
        if (SnowCover.isSnow(oldState) != SnowCover.isSnow(newState) || coversGround(oldState) != coversGround(newState) || isRail(oldState) != isRail(newState)) {
            changed(ChunkPos.asLong(pos));
        }
    }

    /** what the height map of falling snow counts */
    private static boolean coversGround(BlockState state) {
        return state.blocksMotion() || !state.getFluidState().isEmpty();
    }

    /** ground under a rail is not counted as bare */
    private static boolean isRail(BlockState state) {
        return state.getBlock() instanceof BlockLargeRailBase;
    }

    private static void chunkLoaded(ClientLevel world, LevelChunk chunk) {
        if (enabled) changed(chunk.getPos().toLong());
    }

    private static void changed(long chunk) {
        SnowCover.forget(chunk);
        CHANGED_CHUNKS.add(chunk);
    }

    private static void follow(ClientLevel next) {
        level = next;
        if (next != null) shaderPack = IrisCompat.isShaderPackInUse();
        CORES.clear();
        TO_CHECK.clear();
        OUTDATED.clear();
        CHANGED_CHUNKS.clear();
        SnowCover.forgetAll();
    }

    private static void tick(Minecraft mc) {
        if (!enabled) return;
        if (IrisCompat.isShaderPackInUse() != shaderPack) {
            shaderPack = !shaderPack;
            ++generation;
        }
        if (mc.level != level) follow(mc.level);
        if (level == null) return;
        if (++ticks % BATCH_TICKS == 0) collect();
        if (ticks % POLL_TICKS == 0) SnowCover.forgetAll();
        poll();
        for (int n = Math.min(CORES_PER_TICK, TO_CHECK.size()); n > 0; --n) {
            TileEntityLargeRailCore core = TO_CHECK.removeFirst();
            if (isThere(core)) check(core);
        }
        if (ticks >= nextCompile) compileNext();
    }

    /** the next of all rails, spread evenly over {@link #POLL_TICKS} */
    private static void poll() {
        int tick = ticks % POLL_TICKS;
        for (int n = CORES.size() * (tick + 1) / POLL_TICKS - CORES.size() * tick / POLL_TICKS; n > 0 && !CORES.isEmpty(); --n) {
            TileEntityLargeRailCore core = CORES.removeFirst();
            if (!isThere(core)) continue;
            CORES.add(core);
            // changes still being collected are looked at together
            if (!isNearChange(core.roadbedSnow)) check(core);
        }
    }

    /** the rails near the changes, and those whose models were not there */
    private static void collect() {
        for (TileEntityLargeRailCore core : CORES) {
            if (!isThere(core)) continue;
            boolean nearChange = isNearChange(core.roadbedSnow);
            if (nearChange) core.roadbedSnow.changedAt = ticks;
            if (nearChange || core.roadbedSnow.bed == RoadbedSnowState.Bed.UNKNOWN) TO_CHECK.add(core);
        }
        CHANGED_CHUNKS.clear();
    }

    private static boolean isNearChange(RoadbedSnowState state) {
        if (CHANGED_CHUNKS.isEmpty()) return false;
        for (int x = (state.minX >> 4) - SnowCover.REACH_CHUNKS; x <= (state.maxX >> 4) + SnowCover.REACH_CHUNKS; ++x) {
            for (int z = (state.minZ >> 4) - SnowCover.REACH_CHUNKS; z <= (state.maxZ >> 4) + SnowCover.REACH_CHUNKS; ++z) {
                if (CHANGED_CHUNKS.contains(ChunkPos.asLong(x, z))) return true;
            }
        }
        return false;
    }

    private static boolean isThere(TileEntityLargeRailCore core) {
        return !core.isRemoved() && core.getLevel() == level && core.roadbedSnow != null;
    }

    /** the compiled list stays when it shows what would be compiled now */
    private static void check(TileEntityLargeRailCore core) {
        RoadbedSnowState state = core.roadbedSnow;
        if (!core.isLoaded()) return;
        RoadbedSnowState.Bed bedBefore = state.bed;
        if (state.bed == RoadbedSnowState.Bed.UNKNOWN) state.bed = look(core, state);
        update(core, state, bedBefore);
        // out of the picture a compile can stay due for long, while rails in the picture go by what is known of this one
        if (core.shouldRerenderBlock) return;
        SnowFade fade = SnowFade.of(level, core, state.known, state.fade, fadeDistance);
        boolean sameBed = !state.hasSnow() || Objects.equals(state.deck, state.compiledDeck) && Objects.equals(state.sides, state.compiledSides)
                && (fade.isEmpty() || state.profile == state.compiledProfile)
                && state.others.entrySet().stream().allMatch(other -> other.getKey().isRemoved() || bed(other.getKey()) == other.getValue());
        state.cost = state.blocks + Math.round(fade.blocks().size() * ((state.deck == null ? FADE_COST : DECK_FADE_COST) + FADE_COST * besideShare(core, state)));
        if (state.known.snowy().equals(state.snowy) && fade.equals(state.fade) && sameBed) OUTDATED.remove(core);
        else if (OUTDATED.add(core)) state.outdatedAt = ticks;
    }

    /** how much ground the model has beside the blocks of the rail, as a part of theirs */
    private static float besideShare(TileEntityLargeRailCore core, RoadbedSnowState state) {
        if (state.sides == null) return 0.0F;
        int width = core.getResourceState().getResourceSet().getConfig().ballastWidth;
        return state.sides.widthBeside(width / 2.0F) / width;
    }

    /**
     * Flags one roadbed for compiling, and none until its share of {@link #BLOCKS_PER_TICK} is used up. Rails out of the
     * picture keep their old snow: flagged, they would all be compiled in the frame that shows them.
     */
    private static void compileNext() {
        for (Iterator<TileEntityLargeRailCore> it = OUTDATED.iterator(); it.hasNext(); ) {
            TileEntityLargeRailCore core = it.next();
            if (!isThere(core)) {
                it.remove();
                continue;
            }
            RoadbedSnowState state = core.roadbedSnow;
            boolean due = ticks - state.changedAt >= QUIET_TICKS || ticks - state.outdatedAt >= LONGEST_WAIT_TICKS;
            if (!due || ticks - state.drawnAt > DRAWN_TICKS) continue;
            it.remove();
            core.shouldRerenderBlock = true;
            nextCompile = ticks + 1 + state.cost / BLOCKS_PER_TICK;
            return;
        }
    }
}
