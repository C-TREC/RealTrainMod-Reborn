package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferVertexConsumer;
import com.mojang.blaze3d.vertex.DefaultedVertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyVertexSink;

/**
 * {@link LegacyVertexSink}: BufferBuilder#vertex(14 values)'s fast NEW_ENTITY path with 0-255 int colors. The bytes are
 * the ones the element chain writes: position floats, color bytes (byte) r .. a, uv floats, overlay and lightmap as
 * two shorts each, normal bytes BufferVertexConsumer#normalIntValue, the padding byte left as is; then endVertex.
 */
@Mixin(BufferBuilder.class)
public abstract class BufferBuilderLegacyVertexMixin extends DefaultedVertexConsumer implements LegacyVertexSink {
    @Shadow
    private int nextElementByte;
    @Shadow
    private int elementIndex;
    @Shadow
    private boolean fullFormat;

    @Shadow
    public abstract void putByte(int index, byte b);

    @Shadow
    public abstract void putShort(int index, short s);

    @Shadow
    public abstract void putFloat(int index, float f);

    @Shadow
    public abstract void endVertex();

    @Override
    public boolean rtm$vertexNewEntity(float x, float y, float z, int r, int g, int b, int a, float u, float v,
                                       int overlay, int light, float nx, float ny, float nz) {
        // fullFormat: the format is NEW_ENTITY; elementIndex 0: no element of this vertex written yet
        if (!this.fullFormat || this.elementIndex != 0 || this.defaultColorSet) {
            return false;
        }
        this.putFloat(0, x);
        this.putFloat(4, y);
        this.putFloat(8, z);
        this.putByte(12, (byte) r);
        this.putByte(13, (byte) g);
        this.putByte(14, (byte) b);
        this.putByte(15, (byte) a);
        this.putFloat(16, u);
        this.putFloat(20, v);
        this.putShort(24, (short) (overlay & 0xFFFF));
        this.putShort(26, (short) (overlay >> 16 & 0xFFFF));
        this.putShort(28, (short) (light & 0xFFFF));
        this.putShort(30, (short) (light >> 16 & 0xFFFF));
        this.putByte(32, BufferVertexConsumer.normalIntValue(nx));
        this.putByte(33, BufferVertexConsumer.normalIntValue(ny));
        this.putByte(34, BufferVertexConsumer.normalIntValue(nz));
        this.nextElementByte += 36;
        this.endVertex();
        return true;
    }
}
