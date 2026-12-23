package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.serverpack.ServerPackHud;

/**
 * RTMR server packs: the address of the server being joined is the key of its pack cache, settings and consent. It is
 * taken here, where every join starts, since the server's offer comes before the game knows its current server.
 */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenServerPackMixin {
    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void rtm$serverPackAddress(Screen parent, Minecraft minecraft, ServerAddress address, ServerData data,
                                              boolean quickPlay, CallbackInfo ci) {
        ServerPackHud.connecting(address);
    }
}
