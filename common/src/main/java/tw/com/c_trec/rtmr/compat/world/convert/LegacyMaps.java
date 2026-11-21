package tw.com.c_trec.rtmr.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Map item data ({@code data/map_<n>.dat}) of 1.7.10 / 1.12.2 worlds. Two problems made every old filled map blank
 * ("Not a string", "Invalid map dimension: null"; Toukou 37 / 37 maps, Taichung MRT 252 / 252):
 * <ol>
 * <li>Vanilla 1.20.4 reads a map file without DataVersion as 1.12.2 (1343) and runs {@code DataFixTypes.SAVED_DATA_MAP_DATA}
 * over the whole file. Its {@code MapIdFix} (data version 1925) wraps its input into {@code {data: input}}: it was
 * written for the map data compound alone (1.14-1.20.2 ran the generic SAVED_DATA fixes over the file and never applied
 * it there). Since 1.20.3 a {@code {data: {...}}} file becomes {@code {data: {data: {...}}}} and the map fields are
 * not found (a vanilla 1.20.3 / 1.20.4 bug for every map file older than 1925). Here the fixers get the
 * data compound for files older than 1925, so the wrap restores the file layout.</li>
 * <li>A numeric {@code dimension} other than -1 / 0 / 1 cannot be read by {@code DimensionType#parseLegacy}. Forge saved
 * the id of any dimension (mod dimensions, DIM100...), and map art tools wrote ids of no dimension at all (Taichung MRT:
 * dimension -128) so that the old game never redrew them. Such ids become the key {@code rtm:legacy/dim<id>} (named
 * like the old DIM folder). No level has that key, so the map keeps its saved image and is never redrawn: what the old
 * game did for a dimension that was not loaded / did not exist.</li>
 * </ol>
 */
public final class LegacyMaps {
    /** vanilla MapIdFix: the first data version whose map files have the "data" wrapper the fixers expect */
    private static final int MAP_ID_FIX_VERSION = 1925;
    private static final Set<Integer> LOGGED = ConcurrentHashMap.newKeySet();

    private LegacyMaps() {
    }

    /** a map file ({@code {data: {...}, DataVersion?}}) before vanilla's map data fixers from {@code version} */
    public static CompoundTag beforeFixers(CompoundTag file, int version) {
        CompoundTag data = file.getCompound("data");
        fixDimension(data);
        // MapIdFix wraps the value into {data: value}: hand it the data compound (DataVersion is rewritten on save)
        return version < MAP_ID_FIX_VERSION ? data : file;
    }

    /** {@code data} = the "data" compound of a map file */
    public static void fixDimension(CompoundTag data) {
        if (!(data.get("dimension") instanceof NumericTag n)) return;
        int dim = n.getAsInt();
        if (dim >= -1 && dim <= 1) return;
        String key = dimensionKey(dim);
        data.putString("dimension", key);
        if (LOGGED.add(dim)) {
            RTMCore.LOGGER.info("[RTM world conversion] map data of old dimension {} -> {} (no such level: the map keeps its image, as in the old game)",
                    dim, key);
        }
    }

    /** the level key name of an old Forge dimension id other than -1 / 0 / 1 */
    public static String dimensionKey(int dim) {
        return RTMCore.MODID + ":legacy/dim" + dim;
    }
}
