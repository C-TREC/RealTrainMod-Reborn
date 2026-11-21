package tw.com.c_trec.rtmr.ngtlib.command;

import jp.ngt.ngtlib.renderer.media.MediaBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

/**
 * port: the client half of "/ngt clearMedia" (1.12 called the client-only MediaBase directly from the integrated
 * server thread). Only loaded when the command runs on an integrated server.
 */
@Environment(EnvType.CLIENT)
public final class CommandNGTClient {
    private CommandNGTClient() {
    }

    public static void clearMedia() {
        Minecraft.getInstance().execute(MediaBase::clear);
    }
}
