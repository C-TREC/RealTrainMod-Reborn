/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.event;

import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.VersionChecker;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * 1.12 NGTEventHandlerClient (TextureStitchEvent.Post) and the client half of NGTEventHandler
 * (ClientConnectedToServerEvent).
 */
@Environment(EnvType.CLIENT)
public final class NGTEventHandlerClient {
    public static final NGTEventHandlerClient INSTANCE = new NGTEventHandlerClient();

    private boolean registered;

    private NGTEventHandlerClient() {
    }

    /** 1.12 MinecraftForge.EVENT_BUS.register(NGTEventHandlerClient.INSTANCE) (ClientProxy#preInit) */
    public void register() {
        if (this.registered) {
            return;
        }
        this.registered = true;
        // onChangeTexture (TextureStitchEvent.Post: every texture (re)load): the GL lists are rebuilt on next use
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return new ResourceLocation("ngtlib", "gl_lists");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                GLHelper.initGLList();
            }
        });
        // NGTEventHandler#onClientConnected (ClientConnectedToServerEvent)
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            //イベント内でパケ送信しないように
            TickProcessQueue.getInstance(EnvType.CLIENT).add(world -> {
                VersionChecker.showUpdateMessage(handler);
                showUsage();
                return true;
            });
        });
    }

    /** 1.12 CommandUsage#showUsage (called from the connect event) */
    public static void showUsage() {
        Component component = Component.literal(ChatFormatting.RED + NGTUtil.translate("message.usage"));
        Minecraft.getInstance().gui.getChat().addMessage(component);
    }
}
