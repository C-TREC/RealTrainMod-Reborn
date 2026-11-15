package jp.ngt.rtm.entity.fluid;

import jp.ngt.ngtlib.io.NGTLog;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

/** client-only calls of EntityFluid */
@Environment(EnvType.CLIENT)
final class EntityFluidClient {
    private EntityFluidClient() {
    }

    /** 1.12 NGTLog.showChatMessage from the (integrated) server thread; port: run on the client thread */
    static void showChatMessage(String msg) {
        Minecraft.getInstance().execute(() -> NGTLog.showChatMessage(msg));
    }
}
