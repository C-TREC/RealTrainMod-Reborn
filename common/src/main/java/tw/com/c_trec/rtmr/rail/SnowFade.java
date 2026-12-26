package tw.com.c_trec.rtmr.rail;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailPosition;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.LongPredicate;

/**
 * Where snow thins out on one rail. {@code blocks}: its blocks with patches, open ones that are only partly white or near
 * a roadbed that never has snow, and bare ones that something shelters within the distance of snow. {@code sources}: the
 * covered blocks of this and of other rails and the snow beside the roadbed that are near them, {@code partly} those that
 * are not wholly white (as SnowCover.Found), {@code bare} what the rail meets that never has snow, {@code walls} the blocks
 * that keep snow from going straight from a source to a sheltered block. All by BlockPos#asLong. It says all the picture
 * depends on, so two rails that meet show one pattern and a rail with the same fade needs no compile.
 */
@Environment(EnvType.CLIENT)
record SnowFade(LongOpenHashSet blocks, LongOpenHashSet sources, Long2IntOpenHashMap partly, LongOpenHashSet bare, LongOpenHashSet walls) {
    /** height a roadbed can gain per block: snow on a track that crosses above does not reach the one below */
    private static final double STEEPEST = 0.25D;
    /** ends of rails nearer to each other than this are a joint */
    private static final double JOINT = 0.5D;
    /** how far from a joint the blocks of a roadbed can be beside it */
    private static final int JOINT_REACH = 5;

    static SnowFade none() {
        return new SnowFade(new LongOpenHashSet(), new LongOpenHashSet(), new Long2IntOpenHashMap(), new LongOpenHashSet(), new LongOpenHashSet());
    }

    boolean isEmpty() {
        return this.blocks.isEmpty();
    }

    /** the fade on {@code core}, whose blocks are {@code known}; of rails the client cannot see what {@code before} says */
    static SnowFade of(ClientLevel level, TileEntityLargeRailCore core, SnowCover.Found known, SnowFade before, int distance) {
        SnowFade fade = none();
        LongOpenHashSet patchy = new LongOpenHashSet(known.sheltered());
        patchy.addAll(known.partly().keySet());
        if (distance == 0 || patchy.isEmpty()) return fade;
        fade.blocks.addAll(known.partly().keySet());
        fade.partly.putAll(known.partly());
        fade.bare.addAll(known.bare());
        Box box = Box.around(patchy, distance);
        Ways ways = new Ways(level, before.walls, fade.walls, new LongOpenHashSet());
        fade.addSnow(known, known, box, distance, ways);
        for (TileEntityLargeRailCore other : railsAround(level, patchy, distance)) {
            if (other != core) fade.addSnow(RoadbedSnow.known(other), known, box, distance, ways);
        }
        SnowCover.Found unseen = SnowCover.Found.none();
        for (LongIterator it = before.sources.iterator(); it.hasNext(); ) {
            long source = it.nextLong();
            if (!isSeen(level, source)) unseen.snowy().add(source);
        }
        for (LongIterator it = before.partly.keySet().iterator(); it.hasNext(); ) {
            long source = it.nextLong();
            if (!isSeen(level, source)) unseen.partly().put(source, before.partly.get(source));
        }
        fade.addSnow(unseen, known, box, distance, ways);
        return fade;
    }

    /** the snow of {@code from} that reaches the blocks {@code known} of this rail */
    private void addSnow(SnowCover.Found from, SnowCover.Found known, Box box, int distance, Ways ways) {
        for (LongIterator it = from.snowy().iterator(); it.hasNext(); ) {
            long source = it.nextLong();
            if (!box.contains(source)) continue;
            this.addSource(source, known.sheltered(), distance, ways);
            if (isBeside(source, known.partly())) this.sources.add(source);
        }
        for (Long2IntOpenHashMap snow : List.of(from.partly(), from.ground())) {
            for (Long2IntMap.Entry entry : snow.long2IntEntrySet()) {
                long source = entry.getLongKey();
                if (!box.contains(source)) continue;
                if (snow == from.ground() && entry.getIntValue() == SnowCover.ALL_WHITE) this.addSource(source, known.sheltered(), distance, ways);
                else if (this.addReached(source, known.sheltered(), distance, ways)) this.partly.put(source, entry.getIntValue());
            }
        }
    }

    private static boolean isBeside(long source, Long2IntOpenHashMap blocks) {
        for (int i = 0; i < 27 && !blocks.isEmpty(); ++i) {
            if (blocks.containsKey(BlockPos.offset(source, i % 3 - 1, i / 3 % 3 - 1, i / 9 - 1))) return true;
        }
        return false;
    }

    private void addSource(long source, LongOpenHashSet sheltered, int distance, Ways ways) {
        if (this.addReached(source, sheltered, distance, ways)) this.sources.add(source);
    }

    /** adds the blocks that snow on {@code source} reaches; false when there are none */
    private boolean addReached(long source, LongOpenHashSet sheltered, int distance, Ways ways) {
        boolean any = false;
        for (LongIterator it = sheltered.iterator(); it.hasNext(); ) {
            long block = it.nextLong();
            if (!reaches(source, block, distance) || !isOpen(source, block, ways::isWall)) continue;
            this.blocks.add(block);
            any = true;
        }
        return any;
    }

    /** some of the block is less than {@code distance} away from the source */
    static boolean reaches(long source, long block, double distance) {
        int dx = Math.max(0, Math.abs(BlockPos.getX(source) - BlockPos.getX(block)) - 1);
        int dz = Math.max(0, Math.abs(BlockPos.getZ(source) - BlockPos.getZ(block)) - 1);
        double squared = dx * dx + dz * dz;
        return squared < distance * distance && Math.abs(BlockPos.getY(source) - BlockPos.getY(block)) <= 1.0D + STEEPEST * Math.sqrt(squared);
    }

    /** no wall on the straight way between the two; at the height of the higher one, below which the ground of a slope is */
    static boolean isOpen(long source, long block, LongPredicate isWall) {
        int x = BlockPos.getX(source), z = BlockPos.getZ(source), y = Math.max(BlockPos.getY(source), BlockPos.getY(block));
        int dx = BlockPos.getX(block) - x, dz = BlockPos.getZ(block) - z, steps = Math.max(Math.abs(dx), Math.abs(dz));
        for (int i = 1; i < steps; ++i) {
            if (isWall.test(BlockPos.asLong(x + Math.round((float) dx * i / steps), y, z + Math.round((float) dz * i / steps)))) return false;
        }
        return true;
    }

    /** the walls found so far, {@code before} for the chunks the client does not have, and the places without one */
    private record Ways(ClientLevel level, LongOpenHashSet before, LongOpenHashSet walls, LongOpenHashSet free) {
        boolean isWall(long at) {
            if (this.free.contains(at)) return false;
            if (this.walls.contains(at)) return true;
            BlockPos pos = BlockPos.of(at);
            LevelChunk chunk = SnowCover.chunk(this.level, pos.getX() >> 4, pos.getZ() >> 4);
            boolean wall;
            if (chunk == null) wall = this.before.contains(at);
            else {
                BlockState state = chunk.getBlockState(pos);
                wall = !SnowCover.isSnow(state) && state.isCollisionShapeFullBlock(this.level, pos);
            }
            (wall ? this.walls : this.free).add(at);
            return wall;
        }
    }

    private record Box(int minX, int minZ, int maxX, int maxZ) {
        static Box around(LongOpenHashSet blocks, int distance) {
            int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            for (LongIterator it = blocks.iterator(); it.hasNext(); ) {
                long block = it.nextLong();
                minX = Math.min(minX, BlockPos.getX(block));
                minZ = Math.min(minZ, BlockPos.getZ(block));
                maxX = Math.max(maxX, BlockPos.getX(block));
                maxZ = Math.max(maxZ, BlockPos.getZ(block));
            }
            return new Box(minX - distance, minZ - distance, maxX + distance, maxZ + distance);
        }

        boolean contains(long block) {
            int x = BlockPos.getX(block), z = BlockPos.getZ(block);
            return x >= this.minX && x <= this.maxX && z >= this.minZ && z <= this.maxZ;
        }
    }

    /** the rails with a block in a chunk that is within {@code distance} of one of the blocks, as far as the client has them */
    private static List<TileEntityLargeRailCore> railsAround(ClientLevel level, LongOpenHashSet blocks, int distance) {
        LongOpenHashSet chunks = new LongOpenHashSet(), starts = new LongOpenHashSet();
        for (LongIterator it = blocks.iterator(); it.hasNext(); ) {
            long block = it.nextLong();
            int x = BlockPos.getX(block), z = BlockPos.getZ(block);
            for (int cx = x - distance >> 4; cx <= x + distance >> 4; ++cx) {
                for (int cz = z - distance >> 4; cz <= z + distance >> 4; ++cz) chunks.add(ChunkPos.asLong(cx, cz));
            }
        }
        for (LongIterator it = chunks.iterator(); it.hasNext(); ) {
            long key = it.nextLong();
            LevelChunk chunk = SnowCover.chunk(level, ChunkPos.getX(key), ChunkPos.getZ(key));
            if (chunk == null) continue;
            for (BlockEntity tile : chunk.getBlockEntities().values()) {
                if (tile instanceof TileEntityLargeRailBase rail) starts.add(start(rail).asLong());
            }
        }
        List<TileEntityLargeRailCore> rails = new ArrayList<>();
        for (LongIterator it = starts.iterator(); it.hasNext(); ) {
            BlockPos start = BlockPos.of(it.nextLong());
            LevelChunk chunk = SnowCover.chunk(level, start.getX() >> 4, start.getZ() >> 4);
            if (chunk != null && chunk.getBlockEntity(start) instanceof TileEntityLargeRailCore core && core.isLoaded()) rails.add(core);
        }
        return rails;
    }

    // ---- roadbeds that never have snow ----

    /**
     * the blocks at the joints within {@code distance} along the track from which on a roadbed never has snow by its
     * model; {@code before} is the last answer, which stays while a rail on the way is not known
     */
    static LongOpenHashSet bareAhead(ClientLevel level, TileEntityLargeRailCore core, LongOpenHashSet before, int distance) {
        LongOpenHashSet bare = new LongOpenHashSet();
        Set<TileEntityLargeRailCore> passed = new ReferenceOpenHashSet<>();
        passed.add(core);
        for (RailPosition end : core.getRailPositions()) {
            if (!lookAhead(level, end, end, distance, passed, bare)) bare.addAll(before);
        }
        return bare;
    }

    /**
     * further than {@code distance}, since the blocks of a turned roadbed stick out behind the joint: which blocks are near
     * enough is told by themselves, the same for all rails on the way
     */
    private static boolean isWithin(RailPosition start, RailPosition end, int distance) {
        return Mth.lengthSquared(end.posX - start.posX, end.posZ - start.posZ) < Mth.square(distance + JOINT_REACH);
    }

    /** goes on from {@code end}, which is reached from the end {@code start} of the rail in question; false when a rail there is not known */
    private static boolean lookAhead(ClientLevel level, RailPosition start, RailPosition end, int distance, Set<TileEntityLargeRailCore> passed, LongOpenHashSet bare) {
        Set<TileEntityLargeRailCore> rails = new ReferenceOpenHashSet<>();
        BlockPos at = BlockPos.containing(end.posX, end.posY, end.posZ);
        boolean known = true;
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
            LevelChunk chunk = SnowCover.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) known = false;
            else if (chunk.getBlockEntity(pos) instanceof TileEntityLargeRailBase rail) {
                BlockPos first = start(rail);
                LevelChunk its = SnowCover.chunk(level, first.getX() >> 4, first.getZ() >> 4);
                if (its == null) known = false;
                else if (its.getBlockEntity(first) instanceof TileEntityLargeRailCore core && core.isLoaded()) rails.add(core);
            }
        }
        for (TileEntityLargeRailCore rail : rails) {
            if (Arrays.stream(rail.getRailPositions()).noneMatch(other -> isJoint(end, other))) continue;
            switch (RoadbedSnow.bed(rail)) {
                case UNKNOWN -> known = false;
                case CARRIES_NONE -> addBlocksAt(level, rail, at, bare);
                case CARRIES_SNOW -> {
                    if (!passed.add(rail)) continue;
                    for (RailPosition next : rail.getRailPositions()) {
                        if (isWithin(start, next, distance)) known &= lookAhead(level, start, next, distance, passed, bare);
                    }
                }
                case NO_ROADBED -> {
                }
            }
        }
        return known;
    }

    /** two ends of rails at one place that look away from each other */
    private static boolean isJoint(RailPosition a, RailPosition b) {
        int turned = Math.floorMod(a.direction - b.direction, 8);
        return turned >= 3 && turned <= 5 && Math.abs(a.posY - b.posY) < JOINT && Mth.lengthSquared(a.posX - b.posX, a.posZ - b.posZ) < JOINT * JOINT;
    }

    private static void addBlocksAt(ClientLevel level, TileEntityLargeRailCore rail, BlockPos joint, LongOpenHashSet bare) {
        for (RailMap map : rail.getAllRailMaps()) {
            for (int[] p : map.getExistingRailBlockList(rail.getResourceState(), false)) {
                BlockPos pos = new BlockPos(p[0], p[1], p[2]);
                if (Math.max(Math.abs(pos.getX() - joint.getX()), Math.abs(pos.getZ() - joint.getZ())) > JOINT_REACH) continue;
                LevelChunk chunk = SnowCover.chunk(level, p[0] >> 4, p[2] >> 4);
                if (chunk != null && SnowCover.isBlockOf(level, chunk, rail, pos)) bare.add(pos.asLong());
            }
        }
    }

    private static BlockPos start(TileEntityLargeRailBase rail) {
        int[] start = rail.getStartPoint();
        return new BlockPos(start[0], start[1], start[2]);
    }

    /** the client has the rail block (or knows that it is gone) and the core of its rail */
    private static boolean isSeen(ClientLevel level, long block) {
        BlockPos pos = BlockPos.of(block);
        LevelChunk chunk = SnowCover.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return false;
        if (!(chunk.getBlockEntity(pos) instanceof TileEntityLargeRailBase rail)) return true;
        BlockPos start = start(rail);
        return SnowCover.chunk(level, start.getX() >> 4, start.getZ() >> 4) != null;
    }

    /** of x, z from the block, looked at from above */
    static double squaredDistance(long block, double x, double z) {
        double dx = x - Mth.clamp(x, BlockPos.getX(block), BlockPos.getX(block) + 1.0D);
        double dz = z - Mth.clamp(z, BlockPos.getZ(block), BlockPos.getZ(block) + 1.0D);
        return dx * dx + dz * dz;
    }
}
