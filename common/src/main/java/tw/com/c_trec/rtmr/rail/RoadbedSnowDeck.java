package tw.com.c_trec.rtmr.rail;

import jp.ngt.ngtlib.renderer.IRenderer;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

/** The snow of one rail whose model is a deck ({@link RailDeck}): a thin layer on each strip of it, and on what stands beside it. */
@Environment(EnvType.CLIENT)
final class RoadbedSnowDeck extends RoadbedSnowLayer {
    private final SnowStrips strips;

    RoadbedSnowDeck(ClientLevel level, TileEntityLargeRailCore core, RoadbedSnowState state, boolean terrainLight) {
        super(level, state, terrainLight);
        this.strips = SnowStrips.onDeck(this, core, state.deck, state.sides);
    }

    @Override
    public void draw(IRenderer renderer, int x, int y, int z) {
        this.strips.add(new BlockPos(x, y, z));
    }

    @Override
    public void finish(IRenderer renderer) {
        this.strips.draw(renderer);
    }
}
