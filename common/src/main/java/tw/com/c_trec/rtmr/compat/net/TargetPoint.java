package tw.com.c_trec.rtmr.compat.net;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Forge 1.12 {@code NetworkRegistry.TargetPoint}; the int dimension id became a level key. */
public final class TargetPoint {
    public final ResourceKey<Level> dimension;
    public final double x, y, z, range;

    public TargetPoint(ResourceKey<Level> dimension, double x, double y, double z, double range) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.range = range;
    }

    public TargetPoint(Level level, double x, double y, double z, double range) {
        this(level.dimension(), x, y, z, range);
    }
}
