package tw.com.c_trec.rtmr.platform.client.forge;

import tw.com.c_trec.rtmr.platform.client.ClientChunkEvents;
import tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents;
import tw.com.c_trec.rtmr.platform.client.ClientReceiveMessageEvents;
import tw.com.c_trec.rtmr.platform.client.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Fires the common jp.ngt.rtm.platform.client hooks on Forge (Fabric: FabricClientPlatformEvents, from the Fabric API
 * events). From the closest Forge events (PORTING.md "Forge 47"):
 * <ul>
 * <li>ClientChunkEvents: ChunkEvent.Load / Unload of client LevelChunks (ClientChunkCache replaceWithPacketData / drop)</li>
 * <li>ClientPlayConnectionEvents: ClientPlayerNetworkEvent.LoggingIn (end of handleLogin) / LoggingOut (Minecraft#clearLevel,
 * Fabric: ClientPacketListener#onDisconnect)</li>
 * <li>ClientReceiveMessageEvents.GAME: ClientChatReceivedEvent.System (ChatListener#handleSystemMessage, overlay too)</li>
 * <li>ScreenEvents.AFTER_INIT: ScreenEvent.Init.Post; afterRender(screen): ScreenEvent.Render.Post of that screen, cleared
 * on the screen's next init (Fabric drops a screen's events before each init as well)</li>
 * <li>core shaders: RegisterShadersEvent (every resource reload, as CoreShaderRegistrationCallback)</li>
 * </ul>
 * WorldRenderEvents and ClientEntityEvents come from mixins at Fabric's points (jp.ngt.rtm.forge.mixin).
 */
@OnlyIn(Dist.CLIENT)
public final class ForgeClientPlatformEvents {
    private static boolean registered;
    static final Map<Screen, List<ScreenEvents.AfterRender>> AFTER_RENDER = new WeakHashMap<>();

    private ForgeClientPlatformEvents() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        // /rtmrender (RenderDiag): a client command, handled on the client and never sent to the server
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.RegisterClientCommandsEvent e) ->
                e.getDispatcher().register(tw.com.c_trec.rtmr.render.RenderDiag.command()));
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ClientLevel level && e.getChunk() instanceof LevelChunk chunk) {
                for (ClientChunkEvents.Load l : ClientChunkEvents.CHUNK_LOAD.listeners()) {
                    l.onChunkLoad(level, chunk);
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ClientLevel level && e.getChunk() instanceof LevelChunk chunk) {
                for (ClientChunkEvents.Unload l : ClientChunkEvents.CHUNK_UNLOAD.listeners()) {
                    l.onChunkUnload(level, chunk);
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            ClientPacketListener handler = Minecraft.getInstance().getConnection();
            for (ClientPlayConnectionEvents.Join l : ClientPlayConnectionEvents.JOIN.listeners()) {
                l.onPlayReady(handler, null, Minecraft.getInstance());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            ClientPacketListener handler = e.getConnection() != null && e.getConnection().getPacketListener() instanceof ClientPacketListener h ? h
                    : Minecraft.getInstance().getConnection();
            for (ClientPlayConnectionEvents.Disconnect l : ClientPlayConnectionEvents.DISCONNECT.listeners()) {
                l.onPlayDisconnect(handler, Minecraft.getInstance());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ClientChatReceivedEvent.System e) -> {
            for (ClientReceiveMessageEvents.Game l : ClientReceiveMessageEvents.GAME.listeners()) {
                l.onReceiveGameMessage(e.getMessage(), e.isOverlay());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Init.Pre e) -> {
            synchronized (AFTER_RENDER) {
                AFTER_RENDER.remove(e.getScreen());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            for (ScreenEvents.AfterInit l : ScreenEvents.AFTER_INIT.listeners()) {
                l.afterInit(mc, e.getScreen(), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Render.Post e) -> {
            List<ScreenEvents.AfterRender> list;
            synchronized (AFTER_RENDER) {
                List<ScreenEvents.AfterRender> l = AFTER_RENDER.get(e.getScreen());
                if (l == null) return;
                list = new ArrayList<>(l);
            }
            for (ScreenEvents.AfterRender l : list) {
                l.afterRender(e.getScreen(), e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), e.getPartialTick());
            }
        });
        FMLJavaModLoadingContext.get().getModEventBus().addListener((RegisterShadersEvent e) -> {
            synchronized (RtmClientPlatformImpl.CORE_SHADERS) {
                for (RtmClientPlatformImpl.CoreShader s : RtmClientPlatformImpl.CORE_SHADERS) {
                    try {
                        e.registerShader(new ShaderInstance(e.getResourceProvider(), s.id(), s.format()), s.loadCallback());
                    } catch (IOException ex) {
                        throw new RuntimeException("RTM core shader " + s.id(), ex);
                    }
                }
            }
        });
    }
}
