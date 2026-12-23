package tw.com.c_trec.rtmr.train;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.TileEntityLargeRailSwitchCore;
import jp.ngt.rtm.rail.util.Point;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailPosition;
import jp.ngt.rtm.rail.util.SwitchType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.com.c_trec.rtmr.train.standing.Standing;

import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * the chunks ahead of a train carrying a player are loaded before they come
 * into the player's view, so that a fast train does not run out of the loaded world. 1.20.1 hands a chunk to a player
 * only after it was read, deserialised, lit and made ticking, and for a fast train the chunks entering the view can
 * queue for seconds even while the server is idle.
 * <p>
 * Every {@link #INTERVAL} ticks the rails ahead of each such train are followed as the bogies would follow them (the
 * active route of a turnout), as far as the train runs in {@code RTM.cfg Train/chunkPreloadSeconds} at its present
 * speed. A corridor of 3 chunks along that path beyond the player's view gets a timed ticket of level 33: the chunks
 * are loaded (FULL) but do not tick (no block entities, redstone, random ticks or entities run there), exactly like
 * the border chunks of a player's view; the tickets run out a few seconds after the train passed. Where the rails run
 * into chunks not loaded yet, the last direction is continued for a few chunks; the next pass follows the rails there.
 * Rails are only read in loaded chunks (no chunk is loaded synchronously).
 */
public final class TrainChunkPreload {
    private TrainChunkPreload() {
    }

    /** level 33 (radius 0): loaded, not ticking; refreshed by every pass, gone {@code 100} ticks after the last one */
    static final TicketType<ChunkPos> TICKET = TicketType.create("rtmr_train_preload", Comparator.comparingLong(ChunkPos::toLong), 100);
    static final int INTERVAL = 10;
    /** below this (blocks per tick, about 14 km/h) nothing is loaded ahead */
    private static final double MIN_SPEED = 0.2D;
    private static final double MAX_DISTANCE = 1536.0D;
    private static final int MAX_SEGMENTS = 256;
    /** chunks the last direction is continued past the end of the loaded rails */
    private static final int EXTRAPOLATE_CHUNKS = 4;

    /** per train: x, z, tick of the last pass */
    private static final Map<EntityTrainBase, double[]> LAST = new WeakHashMap<>();
    private static int tick;
    private static boolean failed;
    /** diag: tickets given by the last pass */
    public static volatile int lastTickets;

    public static void onServerTick(MinecraftServer server) {
        if (++tick % INTERVAL != 0 || failed) return;
        int seconds = RTMConfig.trainChunkPreloadSeconds;
        if (seconds <= 0) {
            LAST.clear();
            lastTickets = 0;
            return;
        }
        try {
            int tickets = 0;
            Set<Object> done = Collections.newSetFromMap(new IdentityHashMap<>());
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                EntityTrainBase train = trainOf(player);
                if (train == null || train.isRemoved() || !(train.level() instanceof ServerLevel level)) continue;
                if (!done.add(train.getFormation() != null ? train.getFormation() : train)) continue;
                tickets += preload(level, train, player, seconds, server.getPlayerList().getViewDistance());
            }
            LAST.keySet().removeIf(Entity::isRemoved);
            lastTickets = tickets;
        } catch (RuntimeException e) {
            failed = true;
            RTMCore.LOGGER.error("[RTMR] loading chunks ahead of trains failed; turned off until the server restarts", e);
        }
    }

    private static EntityTrainBase trainOf(ServerPlayer player) {
        if (player.getVehicle() instanceof EntityTrainBase t) return t;
        Standing s = Standing.get(player);
        return s != null ? s.car : null;
    }

    private static int preload(ServerLevel level, EntityTrainBase train, ServerPlayer player, int seconds, int viewDistance) {
        double x = train.getX(), z = train.getZ();
        double[] last = LAST.get(train);
        LAST.put(train, new double[]{x, z, tick});
        if (last == null || last[2] != tick - INTERVAL) return 0;
        double vx = x - last[0], vz = z - last[1];
        double speed = Math.sqrt(vx * vx + vz * vz) / INTERVAL;
        if (speed < MIN_SPEED) return 0;
        double ahead = Math.min(speed * 20.0D * seconds, MAX_DISTANCE);
        // nothing beyond the view to load
        if (ahead <= (viewDistance - 1) * 16.0D) return 0;
        double dx = vx / (speed * INTERVAL), dz = vz / (speed * INTERVAL);

        // the bogie of the player's car that runs in front
        EntityBogie bogie = null;
        double best = -Double.MAX_VALUE;
        for (int i = 0; i < 2; ++i) {
            EntityBogie b = train.getBogie(i);
            if (b == null) continue;
            double d = (b.getX() - x) * dx + (b.getZ() - z) * dz;
            if (d > best) {
                best = d;
                bogie = b;
            }
        }
        if (bogie == null || bogie.getCurrentRailMap() == null) return 0;
        return request(level, bogie.getCurrentRailMap(), bogie.getX(), bogie.getY(), bogie.getZ(), dx, dz, ahead,
                player.chunkPosition(), viewDistance, null);
    }

    /**
     * Follows the rails from (x, y, z) on {@code rm} in the direction (dx, dz) for {@code ahead} blocks and gives the
     * tickets for the corridor outside the view of a player in chunk {@code at}; the chunks of the path go to
     * {@code pathOut} if given. Returns the number of tickets.
     */
    public static int request(ServerLevel level, RailMap rm, double x, double y, double z, double dx, double dz, double ahead,
                              ChunkPos at, int viewDistance, LongOpenHashSet pathOut) {
        LongOpenHashSet path = pathOut != null ? pathOut : new LongOpenHashSet();
        walk(level, rm, x, y, z, dx, dz, ahead, path);

        int near = viewDistance - 1;
        LongOpenHashSet corridor = new LongOpenHashSet();
        for (LongIterator it = path.iterator(); it.hasNext(); ) {
            long c = it.nextLong();
            int cx = ChunkPos.getX(c), cz = ChunkPos.getZ(c);
            for (int ox = -1; ox <= 1; ++ox) {
                for (int oz = -1; oz <= 1; ++oz) {
                    if (Math.max(Math.abs(cx + ox - at.x), Math.abs(cz + oz - at.z)) <= near) continue;
                    corridor.add(ChunkPos.asLong(cx + ox, cz + oz));
                }
            }
        }
        for (LongIterator it = corridor.iterator(); it.hasNext(); ) {
            ChunkPos pos = new ChunkPos(it.nextLong());
            level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
        }
        return corridor.size();
    }

    /** the chunks of the rails ahead of (x, y, z) on {@code rm} in the direction (dx, dz), as far as {@code ahead} blocks */
    static void walk(ServerLevel level, RailMap rm, double x, double y, double z, double dx, double dz, double ahead, LongOpenHashSet out) {
        double dist = 0.0D;
        Set<RailMap> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        RailMap cur = rm;
        for (int seg = 0; seg < MAX_SEGMENTS && cur != null && dist < ahead && seen.add(cur); ++seg) {
            RailPosition s = cur.getStartRP(), e = cur.getEndRP();
            // the bogie's rail: the end in the running direction; the next ones: the end away from where they were entered
            // (a curve may turn more than 90 degrees)
            boolean toEnd = seg == 0
                    ? (e.posX - x) * dx + (e.posZ - z) * dz >= (s.posX - x) * dx + (s.posZ - z) * dz
                    : (e.posX - x) * (e.posX - x) + (e.posZ - z) * (e.posZ - z) >= (s.posX - x) * (s.posX - x) + (s.posZ - z) * (s.posZ - z);
            RailPosition end = toEnd ? e : s;
            int split = Math.max(2, (int) (cur.getLength() / 4.0D));
            int i = Mth.clamp(cur.getNearlestPoint(split, x, z), 0, split);
            int to = toEnd ? split : 0, step = toEnd ? 1 : -1;
            double px = x, pz = z, lx = x, lz = z;
            for (; ; i += step) {
                double[] p = cur.getRailPos(split, i); // {z, x}
                dist += Math.sqrt((p[1] - px) * (p[1] - px) + (p[0] - pz) * (p[0] - pz));
                lx = px;
                lz = pz;
                px = p[1];
                pz = p[0];
                out.add(ChunkPos.asLong(Mth.floor(px) >> 4, Mth.floor(pz) >> 4));
                if (i == to || dist >= ahead) break;
            }
            if (dist >= ahead) return;
            double tx = px - lx, tz = pz - lz, tl = Math.sqrt(tx * tx + tz * tz);
            if (tl > 1.0E-6D) {
                dx = tx / tl;
                dz = tz / tl;
            }
            x = end.posX;
            y = end.posY;
            z = end.posZ;
            double nx = x + dx, nz = z + dz;
            boolean[] unloaded = new boolean[1];
            cur = level.getChunkSource().getChunkNow(Mth.floor(nx) >> 4, Mth.floor(nz) >> 4) == null ? null : railAt(level, nx, y, nz, unloaded, out);
            if (cur == null && (unloaded[0] || level.getChunkSource().getChunkNow(Mth.floor(nx) >> 4, Mth.floor(nz) >> 4) == null)) {
                // rails not loaded yet (or the next rail's core / a turnout's redstone, added to the chunks to load):
                // the same direction for a few chunks; the next pass follows the rails there
                for (int k = 0; k <= EXTRAPOLATE_CHUNKS && dist + k * 16.0D < ahead; ++k) {
                    out.add(ChunkPos.asLong(Mth.floor(nx + dx * 16.0D * k) >> 4, Mth.floor(nz + dz * 16.0D * k) >> 4));
                }
                return;
            }
        }
    }

    /**
     * the rail a bogie at (x, y, z) runs on (the active route of a turnout), rails of loaded chunks only: null with
     * {@code unloaded[0]} set when the rail's core (at its start marker, may be far) or the redstone around a turnout's
     * point is in a chunk not loaded; reading it would make the server thread wait for that chunk. Those chunks are added
     * to {@code out}: loaded before the train gets there, the bogie need not hold for them
     */
    private static RailMap railAt(ServerLevel level, double x, double y, double z, boolean[] unloaded, LongOpenHashSet out) {
        int bx = Mth.floor(x), by = Mth.floor(y), bz = Mth.floor(z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 2; dy >= -3; --dy) {
            BlockEntity be = level.getBlockEntity(pos.set(bx, by + dy, bz));
            if (!(be instanceof TileEntityLargeRailBase rail)) continue;
            int[] sp = rail.getStartPoint();
            if (!loaded(level, sp[0], sp[2])) {
                out.add(ChunkPos.asLong(sp[0] >> 4, sp[2] >> 4));
                unloaded[0] = true;
                return null;
            }
            TileEntityLargeRailCore core = rail.getRailCore();
            if (core == null) continue;
            if (core instanceof TileEntityLargeRailSwitchCore sw) {
                SwitchType type = sw.getSwitch();
                if (type == null || type.getPoints() == null) return null;
                Point nearest = null;
                double d = Double.MAX_VALUE;
                for (Point p : type.getPoints()) {
                    double d0 = (p.rpRoot.posX - x) * (p.rpRoot.posX - x) + (p.rpRoot.posZ - z) * (p.rpRoot.posZ - z);
                    if (d0 <= d) {
                        d = d0;
                        nearest = p;
                    }
                }
                if (nearest == null) return null;
                RailPosition r = nearest.rpRoot; // getBestNeighborSignal around it: up to 2 blocks off
                if (!loaded(level, r.blockX - 2, r.blockZ - 2) || !loaded(level, r.blockX + 2, r.blockZ - 2)
                        || !loaded(level, r.blockX - 2, r.blockZ + 2) || !loaded(level, r.blockX + 2, r.blockZ + 2)) {
                    for (int cx = (r.blockX - 2) >> 4; cx <= (r.blockX + 2) >> 4; ++cx) {
                        for (int cz = (r.blockZ - 2) >> 4; cz <= (r.blockZ + 2) >> 4; ++cz) {
                            out.add(ChunkPos.asLong(cx, cz));
                        }
                    }
                    unloaded[0] = true;
                    return null;
                }
                return nearest.getActiveRailMap(level);
            }
            return core.getRailMap(null);
        }
        return null;
    }

    private static boolean loaded(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
    }
}
