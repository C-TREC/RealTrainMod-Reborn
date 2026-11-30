package tw.com.c_trec.rtmr.ngtlib.world;

import jp.ngt.ngtlib.world.NGTWorld;

/**
 * port: a {@code Level} that stands for an {@link NGTWorld} (the 1.12 NGTWorld was a World itself). The block entities
 * created in an NGTWorld on the client get one as their level (FakeWorldClientLevel), so their renderers read the
 * blocks and the light of the fake world, as in 1.12.
 */
public interface FakeWorldLevel {
    NGTWorld getFakeWorld();

    /** 1.12 NGTWorld#isBlockLoaded: a position inside the stored structure */
    default boolean isFakeBlockLoaded(int x, int y, int z) {
        return this.getFakeWorld().blockObject.isValidPos(x, y, z);
    }
}
