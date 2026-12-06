package tw.com.c_trec.rtmr.render.retained;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * port (perf, retained renderer): one type of block entity drawn through a {@link RetainedCache}. It says what the
 * drawing of one of them reads ({@link #signature}) and where its cache state lives.
 */
@Environment(EnvType.CLIENT)
public interface RetainedKind<T extends BlockEntity> {
    /** short name for statistics ("wire", "sign", ...) */
    String name();

    /**
     * what the drawing of {@code obj} reads, hashed (model, colour, placement, connections, ...): a different value runs
     * the call again at once. 0 = this call cannot be recorded (it follows something that moves every frame).
     * The light at its block is not part of it (it is part of the record). Called at most once per frame and object.
     */
    long signature(T obj, float partialTicks);

    /** the cache state kept on {@code obj}, or null */
    RetainedCache.Holder holder(T obj);

    /** keeps {@code h} on {@code obj} */
    void holder(T obj, RetainedCache.Holder h);
}
