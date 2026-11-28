package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * port (perf): one call per NEW_ENTITY vertex for {@link LegacyGL}'s immediate geometry, implemented by BufferBuilder
 * (mixin.client.BufferBuilderLegacyVertexMixin). The element-by-element chain vertex().color().uv().overlayCoords()
 * .uv2().normal().endVertex() looks the format's element up in an ImmutableMap for every element of every vertex
 * (railroad signs, wires: over half of the render thread at some stations); this writes the same bytes at once, the way
 * BufferBuilder's own bulk vertex(...) does, but takes the colors as the 0-255 ints the chain was given (the bulk method
 * takes floats; going int -> float -> int could change a value).
 */
@Environment(EnvType.CLIENT)
public interface LegacyVertexSink {
    /**
     * @return false when the builder is not at the start of a NEW_ENTITY vertex (the caller then uses the element chain)
     */
    boolean rtm$vertexNewEntity(float x, float y, float z, int r, int g, int b, int a, float u, float v, int overlay,
                                int light, float nx, float ny, float nz);
}
