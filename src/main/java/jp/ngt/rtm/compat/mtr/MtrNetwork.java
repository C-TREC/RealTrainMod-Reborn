package jp.ngt.rtm.compat.mtr;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * port addition (MTR rail compat): immutable snapshot of the MTR train rails of one dimension, made on MTR's
 * simulation thread at the end of {@code Data#sync} (or by the polling fallback) and published to the server thread
 * through a volatile reference ({@link MtrRailCompat#publish}). The server thread never reads MTR's own collections.
 * The spatial grid is built lazily on the first query (server thread only).
 */
public final class MtrNetwork {
    /** grid cell size (blocks) */
    private static final int CELL = 8;
    /** rails are registered in every cell within this distance of their centre line */
    static final double GRID_MARGIN = 2.0D;

    public final String dimension;
    public final long version;
    public final long createdMillis;
    private final MtrRail[] rails;
    private final Map<String, MtrRail> byId;
    private final Long2ObjectOpenHashMap<MtrRail[]> nodes;
    private Long2ObjectOpenHashMap<MtrRail[]> grid;

    public MtrNetwork(String dimension, long version, List<MtrRail> rails) {
        this.dimension = dimension;
        this.version = version;
        this.createdMillis = System.currentTimeMillis();
        this.rails = rails.toArray(new MtrRail[0]);
        this.byId = new HashMap<>(this.rails.length * 2);
        Long2ObjectOpenHashMap<List<MtrRail>> nodeLists = new Long2ObjectOpenHashMap<>();
        for (MtrRail rail : this.rails) {
            this.byId.put(rail.id, rail);
            nodeLists.computeIfAbsent(rail.nodeA, k -> new ArrayList<>(3)).add(rail);
            if (rail.nodeB != rail.nodeA) {
                nodeLists.computeIfAbsent(rail.nodeB, k -> new ArrayList<>(3)).add(rail);
            }
        }
        this.nodes = new Long2ObjectOpenHashMap<>(nodeLists.size());
        for (Long2ObjectOpenHashMap.Entry<List<MtrRail>> e : nodeLists.long2ObjectEntrySet()) {
            this.nodes.put(e.getLongKey(), e.getValue().toArray(new MtrRail[0]));
        }
    }

    public int size() {
        return this.rails.length;
    }

    public MtrRail get(String id) {
        return this.byId.get(id);
    }

    public MtrRail[] all() {
        return this.rails;
    }

    private static final MtrRail[] NONE = new MtrRail[0];

    /** the rails that end at the node block */
    public MtrRail[] atNode(long node) {
        MtrRail[] list = this.nodes.get(node);
        return list != null ? list : NONE;
    }

    private static long cell(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private void buildGrid() {
        Long2ObjectOpenHashMap<List<MtrRail>> cells = new Long2ObjectOpenHashMap<>();
        double[] p = new double[2];
        for (MtrRail rail : this.rails) {
            java.util.HashSet<Long> mine = new java.util.HashSet<>();
            double step = 2.0D;
            int n = Math.max(1, (int) Math.ceil(rail.length / step));
            for (int i = 0; i <= n; ++i) {
                rail.geometry.pointXZ(rail.length * i / n, p);
                int cx0 = (int) Math.floor((p[0] - GRID_MARGIN - step) / CELL);
                int cx1 = (int) Math.floor((p[0] + GRID_MARGIN + step) / CELL);
                int cz0 = (int) Math.floor((p[1] - GRID_MARGIN - step) / CELL);
                int cz1 = (int) Math.floor((p[1] + GRID_MARGIN + step) / CELL);
                for (int cx = cx0; cx <= cx1; ++cx) {
                    for (int cz = cz0; cz <= cz1; ++cz) {
                        long key = cell(cx, cz);
                        if (mine.add(key)) {
                            cells.computeIfAbsent(key, k -> new ArrayList<>(2)).add(rail);
                        }
                    }
                }
            }
        }
        Long2ObjectOpenHashMap<MtrRail[]> built = new Long2ObjectOpenHashMap<>(cells.size());
        for (Long2ObjectOpenHashMap.Entry<List<MtrRail>> e : cells.long2ObjectEntrySet()) {
            built.put(e.getLongKey(), e.getValue().toArray(new MtrRail[0]));
        }
        this.grid = built;
    }

    /** rails whose centre line may pass within {@link #GRID_MARGIN} of (x, z) (server thread) */
    public MtrRail[] candidates(double x, double z) {
        if (this.grid == null) {
            this.buildGrid();
        }
        MtrRail[] list = this.grid.get(cell((int) Math.floor(x / CELL), (int) Math.floor(z / CELL)));
        return list != null ? list : NONE;
    }

    public List<MtrRail> railsList() {
        return Collections.unmodifiableList(java.util.Arrays.asList(this.rails));
    }
}
