package tw.com.c_trec.rtmr.mixin.client;

import tw.com.c_trec.rtmr.compat.world.convert.ModelPackWaitScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * port: joining a server (server list, direct connect, LAN world list, quick play) waits until this client has loaded and
 * constructed its RTM model packs, as opening a single player world does (WorldOpenFlowsMixin).
 * <p>
 * Why: on join the server sends the names of its model sets once (RTMEventHandler#onServerConnectionFromClient ->
 * ModelPackManager#sendModelSetsToClient -> PacketModelSet -> addModelSetName). The client keeps only the names it finds
 * in its own registered model sets (its SMP map, which the model selection GUIs and every client-side model lookup of a
 * multiplayer client use). 1.12 loaded the packs during game start-up, before the main menu, so the names always
 * found them. Here the packs load in the background after the title screen is up; a client that joined before its
 * pack registration finished dropped every name: empty SMP map = "Can't get list" in every model selection GUI and
 * dummy (invisible) models for everything placed, until it reconnected.
 */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {
    @Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true)
    private static void rtm$waitForModelPacks(Screen parent, Minecraft minecraft, ServerAddress address, ServerData data,
                                              boolean quickPlay, CallbackInfo ci) {
        if (ModelPackWaitScreen.mustWait()) {
            ci.cancel();
            minecraft.setScreen(new ModelPackWaitScreen(() -> ConnectScreen.startConnecting(parent, minecraft, address, data, quickPlay)));
        }
    }
}
