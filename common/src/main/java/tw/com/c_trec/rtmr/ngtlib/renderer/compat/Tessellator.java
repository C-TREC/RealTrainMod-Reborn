package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** 1.12 {@code net.minecraft.client.renderer.Tessellator} on the legacy GL layer (see {@link BufferBuilder}) */
@Environment(EnvType.CLIENT)
public class Tessellator {
    private static final Tessellator INSTANCE = new Tessellator();
    private final BufferBuilder buffer = new BufferBuilder();

    public static Tessellator getInstance() {
        return INSTANCE;
    }

    public BufferBuilder getBuffer() {
        return this.buffer;
    }

    public void draw() {
        this.buffer.finishDrawing();
    }
}
