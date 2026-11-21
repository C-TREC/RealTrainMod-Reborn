package tw.com.c_trec.rtmr.ngtlib.renderer.compat.model;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.BufferBuilder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.DefaultVertexFormats;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Tessellator;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.phys.Vec3;

/**
 * 1.12 {@code net.minecraft.client.model.TexturedQuad}: one face of a {@link ModelBox}, drawn as GL_QUADS with
 * position, uv and the face normal (OLDMODEL_POSITION_TEX_NORMAL: no colour, no lightmap, so glColor and the current
 * lightmap coordinates apply).
 */
@Environment(EnvType.CLIENT)
public class TexturedQuad {
    public PositionTextureVertex[] vertexPositions;
    public int nVertices;
    private boolean invertNormal;

    public TexturedQuad(PositionTextureVertex[] vertices) {
        this.vertexPositions = vertices;
        this.nVertices = vertices.length;
    }

    public TexturedQuad(PositionTextureVertex[] vertices, int texcoordU1, int texcoordV1, int texcoordU2, int texcoordV2, float textureWidth, float textureHeight) {
        this(vertices);
        float f = 0.0F / textureWidth;
        float f1 = 0.0F / textureHeight;
        vertices[0] = vertices[0].setTexturePosition((float) texcoordU2 / textureWidth - f, (float) texcoordV1 / textureHeight + f1);
        vertices[1] = vertices[1].setTexturePosition((float) texcoordU1 / textureWidth + f, (float) texcoordV1 / textureHeight + f1);
        vertices[2] = vertices[2].setTexturePosition((float) texcoordU1 / textureWidth + f, (float) texcoordV2 / textureHeight - f1);
        vertices[3] = vertices[3].setTexturePosition((float) texcoordU2 / textureWidth - f, (float) texcoordV2 / textureHeight - f1);
    }

    public void flipFace() {
        PositionTextureVertex[] apositiontexturevertex = new PositionTextureVertex[this.vertexPositions.length];
        for (int i = 0; i < this.vertexPositions.length; ++i) {
            apositiontexturevertex[i] = this.vertexPositions[this.vertexPositions.length - i - 1];
        }
        this.vertexPositions = apositiontexturevertex;
    }

    /** 1.12 normal: (v2 - v1) x (v0 - v1), normalized; negated by invertNormal */
    private float[] normal() {
        Vec3 vec3d = this.vertexPositions[0].vector3D.subtract(this.vertexPositions[1].vector3D);
        Vec3 vec3d1 = this.vertexPositions[2].vector3D.subtract(this.vertexPositions[1].vector3D);
        Vec3 vec3d2 = vec3d1.cross(vec3d).normalize();
        float f = (float) vec3d2.x;
        float f1 = (float) vec3d2.y;
        float f2 = (float) vec3d2.z;
        if (this.invertNormal) {
            f = -f;
            f1 = -f1;
            f2 = -f2;
        }
        return new float[]{f, f1, f2};
    }

    /** 1.12 draw: its own Tessellator begin / draw */
    public void draw(BufferBuilder renderer, float scale) {
        float[] n = this.normal();
        renderer.begin(7, DefaultVertexFormats.OLDMODEL_POSITION_TEX_NORMAL);
        for (int i = 0; i < 4; ++i) {
            PositionTextureVertex v = this.vertexPositions[i];
            renderer.pos(v.vector3D.x * (double) scale, v.vector3D.y * (double) scale, v.vector3D.z * (double) scale)
                    .tex(v.texturePositionX, v.texturePositionY).normal(n[0], n[1], n[2]).endVertex();
        }
        Tessellator.getInstance().draw();
    }

    /**
     * port: the same vertices as {@link #draw} appended to one mesh that collects all quads of a ModelRenderer display
     * list (one GPU buffer per list instead of one per quad; same geometry and attributes).
     */
    void addTo(LegacyGL.Mesh mesh, float scale) {
        float[] n = this.normal();
        mesh.normal(n[0], n[1], n[2]);
        for (int i = 0; i < 4; ++i) {
            PositionTextureVertex v = this.vertexPositions[i];
            mesh.tex(v.texturePositionX, v.texturePositionY);
            mesh.vertex(v.vector3D.x * (double) scale, v.vector3D.y * (double) scale, v.vector3D.z * (double) scale);
        }
    }
}
