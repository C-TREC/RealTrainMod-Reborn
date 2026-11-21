package tw.com.c_trec.rtmr.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** client-only lookups for common Forge glue (loaded on the client only) */
@OnlyIn(Dist.CLIENT)
public final class ClientAccess {
    private ClientAccess() {
    }

    public static Object minecraft() {
        return net.minecraft.client.Minecraft.getInstance();
    }
}
