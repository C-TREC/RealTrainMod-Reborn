package tw.com.c_trec.rtmr.rail;

import jp.ngt.ngtlib.renderer.IRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;

/**
 * The snow of one rail as geometry of its roadbed list. It lies beside the snow of the ground: texture and light are
 * taken as the terrain takes them.
 */
@Environment(EnvType.CLIENT)
public abstract class RoadbedSnowLayer {
    /** the height of a rail position above the bottom of its block */
    static final float RAIL_HEIGHT = 0.0625F;
    /** how bright the game draws the sides of blocks that look along x and along z, of 255 */
    static final int SHADE_X = 153;
    static final int SHADE_Z = 204;

    protected final ClientLevel level;
    protected final RoadbedSnowState state;
    private final SnowTexture texture;
    /** the edges of {@link #texture} */
    protected final float u0, u1, v0, v1;
    private final int lightFlag;
    /** where snow thins out, null when it does not on this rail */
    protected final SnowPatches patches;

    /** {@code terrainLight}: drawn by RTM's own shader, which has to be told to read the light as the terrain's does */
    RoadbedSnowLayer(ClientLevel level, RoadbedSnowState state, boolean terrainLight) {
        this.level = level;
        this.state = state;
        this.texture = SnowTexture.get();
        this.u0 = this.texture.u0();
        this.u1 = this.texture.u1();
        this.v0 = this.texture.v0();
        this.v1 = this.texture.v1();
        this.lightFlag = terrainLight ? LegacyGL.TERRAIN_LIGHT : 0;
        this.patches = state.fade.isEmpty() ? null : new SnowPatches(level, this, state.fade, RoadbedSnow.fadeDistance());
    }

    /** for each of the rail's own blocks, as its roadbed is drawn */
    public abstract void draw(IRenderer renderer, int x, int y, int z);

    /** after the last block */
    public void finish(IRenderer renderer) {
    }

    /** the texture at a part of a block, 0 to 1 */
    float u(float part) {
        return this.texture.u(part);
    }

    float v(float part) {
        return this.texture.v(part);
    }

    protected int light(BlockPos pos) {
        return this.terrainLight(LevelRenderer.getLightColor(this.level, pos));
    }

    /** the light, to be read as the terrain's */
    int terrainLight(int light) {
        return light | this.lightFlag;
    }

    /**
     * The strip below the edge from a to b (left to right as seen from outside), shaded as the ballast's side at its
     * foot and white at the edge: beside snow on the ground only the uppermost part shows, which would be a dark line
     * around the track.
     */
    protected void side(IRenderer renderer, int shade, float depth, float ax, float ay, float az, float bx, float by, float bz) {
        this.side(renderer, shade, depth, depth, ax, ay, az, bx, by, bz);
    }

    /** the same with a depth of its own below each end */
    void side(IRenderer renderer, int shade, float depthA, float depthB, float ax, float ay, float az, float bx, float by, float bz) {
        renderer.setColor(255, 255, 255, 255);
        renderer.addVertexWithUV(ax, ay, az, this.u0, this.v1 - (this.v1 - this.v0) * depthA);
        renderer.setColor(shade, shade, shade, 255);
        renderer.addVertexWithUV(ax, ay - depthA, az, this.u0, this.v1);
        renderer.addVertexWithUV(bx, by - depthB, bz, this.u1, this.v1);
        renderer.setColor(255, 255, 255, 255);
        renderer.addVertexWithUV(bx, by, bz, this.u1, this.v1 - (this.v1 - this.v0) * depthB);
    }
}
