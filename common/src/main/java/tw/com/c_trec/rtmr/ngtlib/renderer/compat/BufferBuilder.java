package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * 1.12 {@code BufferBuilder} subset (begin / pos / tex / color / normal / lightmap / endVertex / setTranslation) feeding a
 * {@link LegacyGL.Mesh}; elements the vertex format does not have are not passed, so the GL "current" values apply as
 * in 1.12 (e.g. glColor for POSITION_TEX).
 */
@Environment(EnvType.CLIENT)
public class BufferBuilder {
    private LegacyGL.Mesh mesh;
    private DefaultVertexFormats.Format format;
    private double x, y, z;
    private double xOffset, yOffset, zOffset;
    private boolean drawing;

    public void begin(int glMode, Object format) {
        if (this.drawing) {
            throw new IllegalStateException("Already building!");
        }
        this.drawing = true;
        this.format = format instanceof DefaultVertexFormats.Format f ? f : DefaultVertexFormats.POSITION_TEX_COLOR_NORMAL;
        this.mesh = LegacyGL.beginImmediate(glMode); // ended by draw(): drawn now
    }

    public BufferBuilder pos(double x, double y, double z) {
        this.x = x + this.xOffset;
        this.y = y + this.yOffset;
        this.z = z + this.zOffset;
        return this;
    }

    /** 1.12: added to every following pos() until changed (kept across draws, like the shared 1.12 buffer) */
    public void setTranslation(double x, double y, double z) {
        this.xOffset = x;
        this.yOffset = y;
        this.zOffset = z;
    }

    public BufferBuilder tex(double u, double v) {
        if (this.format.tex()) this.mesh.tex((float) u, (float) v);
        return this;
    }

    public BufferBuilder color(float r, float g, float b, float a) {
        return this.color((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F), (int) (a * 255.0F));
    }

    public BufferBuilder color(int r, int g, int b, int a) {
        if (this.format.color()) this.mesh.color(r & 255, g & 255, b & 255, a & 255);
        return this;
    }

    public BufferBuilder normal(float x, float y, float z) {
        if (this.format.normal()) this.mesh.normal(x, y, z);
        return this;
    }

    /** 1.12 lightmap(sky, block) */
    public BufferBuilder lightmap(int sky, int block) {
        if (this.format.lightmap()) this.mesh.brightness(sky << 16 | block);
        return this;
    }

    public void endVertex() {
        this.mesh.vertex(this.x, this.y, this.z);
    }

    void finishDrawing() {
        if (!this.drawing) {
            throw new IllegalStateException("Not building!");
        }
        this.drawing = false;
        LegacyGL.Mesh m = this.mesh;
        this.mesh = null;
        m.end();
    }
}
