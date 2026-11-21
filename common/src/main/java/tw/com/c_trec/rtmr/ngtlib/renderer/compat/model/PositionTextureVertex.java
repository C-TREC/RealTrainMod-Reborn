package tw.com.c_trec.rtmr.ngtlib.renderer.compat.model;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.phys.Vec3;

/** 1.12 {@code net.minecraft.client.model.PositionTextureVertex} */
@Environment(EnvType.CLIENT)
public class PositionTextureVertex {
    public Vec3 vector3D;
    public float texturePositionX;
    public float texturePositionY;

    public PositionTextureVertex(float x, float y, float z, float texU, float texV) {
        this(new Vec3(x, y, z), texU, texV);
    }

    public PositionTextureVertex setTexturePosition(float texU, float texV) {
        return new PositionTextureVertex(this, texU, texV);
    }

    public PositionTextureVertex(PositionTextureVertex textureVertex, float texU, float texV) {
        this.vector3D = textureVertex.vector3D;
        this.texturePositionX = texU;
        this.texturePositionY = texV;
    }

    public PositionTextureVertex(Vec3 vector, float texU, float texV) {
        this.vector3D = vector;
        this.texturePositionX = texU;
        this.texturePositionY = texV;
    }
}
