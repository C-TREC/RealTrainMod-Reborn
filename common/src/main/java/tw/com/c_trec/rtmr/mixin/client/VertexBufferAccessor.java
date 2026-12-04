package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.VertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** port (perf, ReplayBake): the GL buffer of a VertexBuffer's vertices, read back when a replayed record is baked */
@Mixin(VertexBuffer.class)
public interface VertexBufferAccessor {
    @Accessor("vertexBufferId")
    int rtm$getVertexBufferId();
}
