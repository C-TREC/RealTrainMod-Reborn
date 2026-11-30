/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.renderer.model;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.ArrayList;
import java.util.List;

/**
 * Blockのポリゴン化用
 * <p>
 * port: 1.12 extended BufferBuilder and unpacked each quad of BLOCK format vertex data (addVertexData) into a face,
 * then moved it by the block position (putPosition). The 1.20 block renderer writes positions that already include
 * the block position (pose translated per block), so this collects every 4 vertices (position, block atlas uv) into
 * a face with the same rounding.
 */
@Environment(EnvType.CLIENT)
public class DummyVertexBuffer implements VertexConsumer {
    private final List<FaceWithIndex> faces = new ArrayList<>();
    private float x, y, z, u, v;
    private int vertexIndex;
    private FaceWithIndex face;

    public DummyVertexBuffer(int bufferSizeIn) {
    }

    private static float round(float par1) {
        if (par1 < 0.0001F && par1 > -0.0001F) {
            return 0.0F;
        }
        return par1;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        this.x = (float) x;
        this.y = (float) y;
        this.z = (float) z;
        return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        this.u = u;
        this.v = v;
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        return this;
    }

    @Override
    public void endVertex() {
        if (this.vertexIndex == 0) {
            this.face = new FaceWithIndex(4, 0);
            this.faces.add(this.face);
        }
        this.face.vertices[this.vertexIndex] = Vertex.create(round(this.x), round(this.y), round(this.z), VecAccuracy.MEDIUM);
        this.face.textureCoordinates[this.vertexIndex] = TextureCoordinate.create(round(this.u), round(this.v), VecAccuracy.MEDIUM);
        this.vertexIndex = (this.vertexIndex + 1) & 3;
    }

    @Override
    public void defaultColor(int r, int g, int b, int a) {
    }

    @Override
    public void unsetDefaultColor() {
    }

    public List<FaceWithIndex> getFaces() {
        return this.faces;
    }
}
