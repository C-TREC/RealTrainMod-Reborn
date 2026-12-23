package tw.com.c_trec.rtmr.compat.net;

import io.netty.buffer.Unpooled;
import net.fabricmc.api.EnvType;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.lang.reflect.Constructor;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Forge 1.12 {@code SimpleNetworkWrapper} on one play channel per wrapper (Architectury NetworkManager; on Fabric the
 * same Fabric API play channel as the 1.20.4 port).
 * Payload = 1 discriminator byte + the message's toBytes. Handlers run on the network thread, as in Forge,
 * and a non-null reply goes back to the sender. Pack scripts call {@code RTMCore.NETWORK_WRAPPER.sendToAll(...)},
 * so the public method names/signatures must stay.
 */
public class SimpleNetworkWrapper {
    static volatile MinecraftServer server;
    private static boolean lifecycleHooked;

    final ResourceLocation channel;
    // Forge FMLIndexedMessageToMessageCodec: discriminator -> message type for decoding (both sides), message type ->
    // discriminator for encoding (the last registration wins, e.g. PacketNotice registered as 0 (client) and 1 (server)
    // is always sent as 1). Handlers are looked up per side by message class, like Forge's per-side channel handlers.
    private final Supplier<? extends IMessage>[] factories = newFactoryArray();
    private final Map<Class<?>, Integer> discriminators = new HashMap<>();
    final Map<Class<?>, IMessageHandler<?, ?>> toServer = new HashMap<>();
    final Map<Class<?>, IMessageHandler<?, ?>> toClient = new HashMap<>();

    @SuppressWarnings("unchecked")
    private static Supplier<? extends IMessage>[] newFactoryArray() {
        return (Supplier<? extends IMessage>[]) new Supplier<?>[256];
    }

    public SimpleNetworkWrapper(String channelName) {
        this.channel = new ResourceLocation(channelName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_"), "main");
        synchronized (SimpleNetworkWrapper.class) {
            if (!lifecycleHooked) {
                lifecycleHooked = true;
                LifecycleEvent.SERVER_BEFORE_START.register(s -> server = s);
                LifecycleEvent.SERVER_STOPPED.register(s -> server = null);
            }
        }
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, this.channel, (buf, context) -> {
            ServerPlayer player = (ServerPlayer) context.getPlayer();
            this.handle(this.toServer, buf, new MessageContext(player, player.connection), reply -> this.sendTo(reply, player));
        });
        if (Platform.getEnv() == EnvType.CLIENT) {
            ClientNetworkBridge.register(this);
        }
    }

    public <REQ extends IMessage, REPLY extends IMessage> void registerMessage(
            Class<? extends IMessageHandler<REQ, REPLY>> handlerClass, Class<REQ> messageType, int discriminator, EnvType side) {
        this.registerMessage(instantiate(handlerClass), messageType, discriminator, side);
    }

    public <REQ extends IMessage, REPLY extends IMessage> void registerMessage(
            IMessageHandler<REQ, REPLY> handler, Class<REQ> messageType, int discriminator, EnvType side) {
        Constructor<REQ> ctor = constructor(messageType);
        this.factories[discriminator & 0xFF] = () -> {
            try {
                return ctor.newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot create " + messageType.getName(), e);
            }
        };
        (side == EnvType.SERVER ? this.toServer : this.toClient).put(messageType, handler);
        this.discriminators.put(messageType, discriminator & 0xFF);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    void handle(Map<Class<?>, IMessageHandler<?, ?>> handlers, FriendlyByteBuf buf, MessageContext ctx, Consumer<IMessage> replyTo) {
        Supplier<? extends IMessage> factory = this.factories[buf.readUnsignedByte()];
        if (factory == null) return;
        IMessage msg = factory.get();
        IMessageHandler handler = handlers.get(msg.getClass());
        if (handler == null) return;
        msg.fromBytes(buf);
        IMessage reply = handler.onMessage(msg, ctx);
        if (reply != null) {
            replyTo.accept(reply);
        }
    }

    FriendlyByteBuf encode(IMessage message) {
        Integer d = this.discriminators.get(message.getClass());
        if (d == null) {
            throw new IllegalArgumentException("unregistered message " + message.getClass().getName() + " on " + this.channel);
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeByte(d);
        message.toBytes(buf);
        return buf;
    }

    // ---- sending (Forge names)

    public void sendTo(IMessage message, ServerPlayer player) {
        NetworkManager.sendToPlayer(player, this.channel, this.encode(message));
    }

    /** 1.12 call sites passed EntityPlayerMP typed as EntityPlayer in places */
    public void sendTo(IMessage message, Player player) {
        if (player instanceof ServerPlayer sp) {
            this.sendTo(message, sp);
        }
    }

    public void sendToAll(IMessage message) {
        MinecraftServer s = server;
        if (s == null) return;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            this.sendTo(message, p);
        }
    }

    /**
     * only the players whose client tracks (has spawned) the entity. Used for vehicle movement, which
     * 1.12 sent to all players: clients without the entity only logged "[PVM] Entity is null or dead" for every packet.
     */
    public void sendToTracking(IMessage message, net.minecraft.world.entity.Entity entity) {
        if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel)) return;
        for (ServerPlayer p : tw.com.c_trec.rtmr.platform.RtmPlatform.trackingPlayers(entity)) {
            this.sendTo(message, p);
        }
    }

    public void sendToAllAround(IMessage message, TargetPoint point) {
        MinecraftServer s = server;
        if (s == null) return;
        double r2 = point.range * point.range;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (p.level().dimension() == point.dimension && p.distanceToSqr(point.x, point.y, point.z) < r2) {
                this.sendTo(message, p);
            }
        }
    }

    public void sendToDimension(IMessage message, ResourceKey<Level> dimension) {
        MinecraftServer s = server;
        if (s == null) return;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (p.level().dimension() == dimension) {
                this.sendTo(message, p);
            }
        }
    }

    /**
     * Client side only: the client is in the game and the server has announced that it receives this
     * channel (both happen right after the join; {@link #sendToServer} drops or cannot send a message before that)
     */
    public boolean canSendToServer() {
        return ClientNetworkBridge.canSendToServer(this);
    }

    /** client side only, like Forge */
    public void sendToServer(IMessage message) {
        ClientNetworkBridge.sendToServer(this, message);
    }

    private static <T> T instantiate(Class<T> cls) {
        try {
            return constructor(cls).newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot create handler " + cls.getName(), e);
        }
    }

    private static <T> Constructor<T> constructor(Class<T> cls) {
        try {
            Constructor<T> c = cls.getDeclaredConstructor();
            c.setAccessible(true);
            return c;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(cls.getName() + " needs a no-arg constructor", e);
        }
    }
}
