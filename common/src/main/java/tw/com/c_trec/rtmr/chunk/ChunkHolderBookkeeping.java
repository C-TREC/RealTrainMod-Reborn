package tw.com.c_trec.rtmr.chunk;

import net.minecraft.server.level.ChunkMap;

/** what {@link ChunkBookkeeping} keeps on a ChunkHolder (implemented by a mixin) */
public interface ChunkHolderBookkeeping {
    /** its place in the chunk map: set when it is put there, higher = later */
    long rtmr$seq();

    void rtmr$setSeq(long seq);

    /** the key it has among the save candidates, -1 = not one */
    long rtmr$saveKey();

    void rtmr$setSaveKey(long key);

    /** the chunk map it belongs to (null until it is put there) */
    ChunkMap rtmr$map();

    void rtmr$setMap(ChunkMap map);
}
