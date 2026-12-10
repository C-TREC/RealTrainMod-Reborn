package tw.com.c_trec.rtmr.platform.client.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import tw.com.c_trec.rtmr.platform.PlatformEvent;
import tw.com.c_trec.rtmr.platform.client.ClientChunkEvents;
import tw.com.c_trec.rtmr.platform.client.ClientEntityEvents;
import tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents;
import tw.com.c_trec.rtmr.platform.client.ClientReceiveMessageEvents;
import tw.com.c_trec.rtmr.platform.client.ScreenEvents;
import tw.com.c_trec.rtmr.platform.client.WorldRenderContext;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;

/**
 * Fires the common jp.ngt.rtm.platform.client hooks from the Fabric API events the 1.20.4 port registered with
 * directly (same events, same points; the RTM listeners run in their registration order).
 */
@Environment(EnvType.CLIENT)
public final class FabricClientPlatformEvents {
    private static boolean registered;

    private FabricClientPlatformEvents() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        // /rtmrender (RenderDiag): a client command, handled on the client and never sent to the server
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) ->
                dispatcher.register(tw.com.c_trec.rtmr.render.RenderDiag.command()));
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.START.register(ctx -> fire(WorldRenderEvents.START, ctx));
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_SETUP.register(ctx -> fire(WorldRenderEvents.AFTER_SETUP, ctx));
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(ctx -> fire(WorldRenderEvents.AFTER_ENTITIES, ctx));
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx -> fire(WorldRenderEvents.AFTER_TRANSLUCENT, ctx));
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.LAST.register(ctx -> fire(WorldRenderEvents.LAST, ctx));
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.END.register(ctx -> fire(WorldRenderEvents.END, ctx));

        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            for (ClientEntityEvents.Load l : ClientEntityEvents.ENTITY_LOAD.listeners()) {
                l.onLoad(entity, world);
            }
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            for (ClientChunkEvents.Load l : ClientChunkEvents.CHUNK_LOAD.listeners()) {
                l.onChunkLoad(world, chunk);
            }
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            for (ClientChunkEvents.Unload l : ClientChunkEvents.CHUNK_UNLOAD.listeners()) {
                l.onChunkUnload(world, chunk);
            }
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            for (ClientPlayConnectionEvents.Join l : ClientPlayConnectionEvents.JOIN.listeners()) {
                l.onPlayReady(handler, sender, client);
            }
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            for (ClientPlayConnectionEvents.Disconnect l : ClientPlayConnectionEvents.DISCONNECT.listeners()) {
                l.onPlayDisconnect(handler, client);
            }
        });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            for (ClientReceiveMessageEvents.Game l : ClientReceiveMessageEvents.GAME.listeners()) {
                l.onReceiveGameMessage(message, overlay);
            }
        });
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            for (ScreenEvents.AfterInit l : ScreenEvents.AFTER_INIT.listeners()) {
                l.afterInit(client, screen, w, h);
            }
        });
        CoreShaderRegistrationCallback.EVENT.register(ctx -> {
            synchronized (RtmClientPlatformImpl.CORE_SHADERS) {
                for (RtmClientPlatformImpl.CoreShader s : RtmClientPlatformImpl.CORE_SHADERS) {
                    ctx.register(s.id(), s.format(), s.loadCallback());
                }
            }
        });
    }

    private static net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext lastFabric;
    private static Context last;

    private static void fire(PlatformEvent<WorldRenderEvents.Listener> event, net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext ctx) {
        if (event.listeners().isEmpty()) {
            return;
        }
        // Fabric reuses one context object per level renderer: one wrapper for it
        if (ctx != lastFabric) {
            lastFabric = ctx;
            last = new Context(ctx);
        }
        for (WorldRenderEvents.Listener l : event.listeners()) {
            l.onRender(last);
        }
    }

    private record Context(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext ctx) implements WorldRenderContext {
        @Override
        public LevelRenderer worldRenderer() {
            return this.ctx.worldRenderer();
        }

        @Override
        public PoseStack matrixStack() {
            return this.ctx.matrixStack();
        }

        @Override
        public float tickDelta() {
            return this.ctx.tickDelta();
        }

        @Override
        public Camera camera() {
            return this.ctx.camera();
        }

        @Override
        public GameRenderer gameRenderer() {
            return this.ctx.gameRenderer();
        }

        @Override
        public Matrix4f projectionMatrix() {
            return this.ctx.projectionMatrix();
        }

        @Override
        public ClientLevel world() {
            return this.ctx.world();
        }

        @Override
        public Frustum frustum() {
            return this.ctx.frustum();
        }

        @Override
        public MultiBufferSource consumers() {
            return this.ctx.consumers();
        }
    }
}
