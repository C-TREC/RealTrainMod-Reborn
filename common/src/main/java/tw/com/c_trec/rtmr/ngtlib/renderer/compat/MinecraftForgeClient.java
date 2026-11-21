package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Forge 1.12 {@code MinecraftForgeClient#getRenderPass()}: the entity render pass (0 opaque, 1 translucent, -1 outside
 * entity rendering). 1.12 rendered entities once per pass; the port's legacy entity renderers run both passes in one
 * 1.20 render call and set the pass here.
 */
@Environment(EnvType.CLIENT)
public final class MinecraftForgeClient {
    private static int renderPass = -1;

    private MinecraftForgeClient() {
    }

    public static int getRenderPass() {
        return renderPass;
    }

    public static void setRenderPass(int pass) {
        renderPass = pass;
    }
}
