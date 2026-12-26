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

import tw.com.c_trec.rtmr.ngtlib.renderer.model.PackedGeometry;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.renderer.IRenderer;
import jp.ngt.ngtlib.renderer.NGTRenderHelper;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Environment(EnvType.CLIENT)
public final class GroupObject {
    public String name;
    public byte drawMode;
    public float smoothingAngle;
    public ArrayList<Face> faces = new ArrayList<>(16);

    public GroupObject(String par1, int par2) {
        this.name = par1;
        this.drawMode = (byte) par2;
    }

    public void calcVertexNormals(VecAccuracy accuracy) {
        //頂点を共有している面のリストを格納
        Map<Vertex, List<Face>> faceMap = new HashMap<>(this.faces.size() * 4);

        for (Face face : this.faces) {
            if (face.faceNormal == null) {
                face.calculateFaceNormal(accuracy);
            }

            for (int i = 0; i < face.vertices.length; ++i) {
                if (!((i == 0) || (i == 1) || (i % 3 == 2))) {
                    continue;//重複する頂点はパス
                }

                Vertex vtx = face.vertices[i];
                List<Face> list = faceMap.get(vtx);
                if (list == null) {
                    list = new ArrayList<>();
                    faceMap.put(vtx, list);
                }

                if (!list.contains(face)) {
                    list.add(face);
                }
            }
        }

        float angleCos = NGTMath.cos(this.smoothingAngle);//精度問題なし
        for (Face face : this.faces) {
            face.calcVertexNormals(faceMap, angleCos, accuracy);
        }
    }

    public void render(boolean smoothing) {
        if (!this.faces.isEmpty()) {
            NGTTessellator tessellator = NGTTessellator.instance;
            tessellator.startDrawing(this.drawMode);
            this.render(tessellator, smoothing);
            tessellator.draw();
        }
    }

    public void render(IRenderer tessellator, boolean smoothing) {
        if (!this.faces.isEmpty()) {
            // a packed model (PackedGeometry) issues the same calls from its arrays
            if (this.faces instanceof PackedGeometry.FaceList packed && packed.render(tessellator, smoothing, -1)) {
                return;
            }
            for (Face face : faces) {
                face.addFaceForRender(tessellator, smoothing);
            }
        }
    }

    /**
     * NGTRenderHelper.renderCustomModelEveryParts' face loop (faces of one material, NGTRenderHelper.addFace),
     * from the arrays of a packed model without creating its Face objects.
     */
    public void renderMaterial(IRenderer tessellator, byte matId, boolean smoothing) {
        if (this.faces instanceof PackedGeometry.FaceList packed && packed.render(tessellator, smoothing, matId)) {
            return;
        }
        for (int k = 0; k < this.faces.size(); ++k) {
            Face face = this.faces.get(k);
            if (face.materialId == matId) {
                NGTRenderHelper.addFace(face, tessellator, smoothing);
            }
        }
    }

    /**
     * min / max of every face vertex in order, extending b (null: starts at the first vertex) - the loop of
     * BlockEntityCulling.getModelBounds, from the arrays of a packed model without creating its Face objects.
     */
    public float[] accumulateVertexBounds(float[] b) {
        if (this.faces instanceof PackedGeometry.FaceList packed) {
            float[][] r = packed.accumulateBounds(b);
            if (r != null) {
                return r[0];
            }
        }
        for (Face face : this.faces) {
            for (Vertex v : face.vertices) {
                if (b == null) {
                    b = new float[]{v.getX(), v.getY(), v.getZ(), v.getX(), v.getY(), v.getZ()};
                } else {
                    b[0] = Math.min(b[0], v.getX());
                    b[1] = Math.min(b[1], v.getY());
                    b[2] = Math.min(b[2], v.getZ());
                    b[3] = Math.max(b[3], v.getX());
                    b[4] = Math.max(b[4], v.getY());
                    b[5] = Math.max(b[5], v.getZ());
                }
            }
        }
        return b;
    }

    /** takes the corners of one triangle, in drawing order */
    @FunctionalInterface
    public interface TriangleConsumer {
        void triangle(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz);
    }

    /** every triangle of the group, from the arrays of a packed model without creating its Face objects; any thread */
    public void forEachTriangle(TriangleConsumer consumer) {
        if (this.faces instanceof PackedGeometry.FaceList packed && packed.forEachTriangle(consumer)) {
            return;
        }
        for (Face face : this.faces) {
            Vertex[] v = face.vertices;
            for (int i = 0; i + 2 < v.length; i += 3) {
                consumer.triangle(v[i].getX(), v[i].getY(), v[i].getZ(),
                        v[i + 1].getX(), v[i + 1].getY(), v[i + 1].getZ(),
                        v[i + 2].getX(), v[i + 2].getY(), v[i + 2].getZ());
            }
        }
    }

    /**
     * DeepCopy, アウトラインモデル用
     *
     */
    public GroupObject copy(String name) {
        GroupObject go = new GroupObject(name, this.drawMode);
        for (Face origFace : this.faces) {
            Face face = origFace.copy();
            go.faces.add(face);
        }
        return go;
    }

    protected final class FaceSet {
        public final Face face;
        public final int index;

        public FaceSet(Face p1, int p2) {
            this.face = p1;
            this.index = p2;
        }
    }
}