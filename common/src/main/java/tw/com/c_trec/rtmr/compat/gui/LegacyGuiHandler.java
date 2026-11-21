package tw.com.c_trec.rtmr.compat.gui;

import io.netty.buffer.Unpooled;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.mixin.ServerPlayerAccessor;
import dev.architectury.networking.NetworkManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Forge 1.12 GUI routing: {@code NetworkRegistry.registerGuiHandler} + {@code EntityPlayer#openGui(mod, id, world,
 * x, y, z)} (FMLNetworkHandler#openGui), same ids and same flow:
 * <ul>
 *   <li>server player: the handler's server element (a container) is created; if it is null nothing happens.
 *       Otherwise the next window id is taken, the open container is closed, an "open GUI" message (window id, mod,
 *       GUI id, x, y, z) goes to the client, the container becomes the player's open container and is synced, and
 *       the player is added as its listener.</li>
 *   <li>client player: the handler's client element is shown directly ({@code displayGuiScreen}).</li>
 *   <li>client receiving the message: the client element is created with the window id and shown.</li>
 * </ul>
 */
public final class LegacyGuiHandler {
    public static final ResourceLocation CHANNEL = new ResourceLocation(RTMCore.MODID, "open_gui");
    private static final Map<String, IGuiHandler> HANDLERS = new ConcurrentHashMap<>();
    private static final ThreadLocal<int[]> WINDOW_ID = ThreadLocal.withInitial(() -> new int[1]);

    private LegacyGuiHandler() {
    }

    public static void registerGuiHandler(String modId, IGuiHandler handler) {
        HANDLERS.put(modId, handler);
    }

    static IGuiHandler getHandler(String modId) {
        return HANDLERS.get(modId);
    }

    /** window id for containers constructed now (inside a GUI handler call of openGui), else 0 */
    public static int currentWindowId() {
        return WINDOW_ID.get()[0];
    }

    static <T> T withWindowId(int windowId, Supplier<T> s) {
        int[] holder = WINDOW_ID.get();
        int prev = holder[0];
        holder[0] = windowId;
        try {
            return s.get();
        } finally {
            holder[0] = prev;
        }
    }

    /** Forge {@code EntityPlayer#openGui(mod, modGuiId, world, x, y, z)} */
    public static void openGui(Player player, String modId, int modGuiId, Level world, int x, int y, int z) {
        IGuiHandler handler = HANDLERS.get(modId);
        if (handler == null) {
            RTMCore.LOGGER.warn("[gui] no GUI handler for {}", modId);
            return;
        }
        if (player instanceof ServerPlayer sp) {
            ServerPlayerAccessor acc = (ServerPlayerAccessor) sp;
            int windowId = acc.rtm$getContainerCounter() % 100 + 1;
            Object element = withWindowId(windowId, () -> handler.getServerGuiElement(modGuiId, player, world, x, y, z));
            if (element instanceof AbstractContainerMenu menu) {
                acc.rtm$nextContainerCounter();
                sp.doCloseContainer();
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                buf.writeVarInt(acc.rtm$getContainerCounter());
                buf.writeUtf(modId);
                buf.writeVarInt(modGuiId);
                buf.writeInt(x);
                buf.writeInt(y);
                buf.writeInt(z);
                NetworkManager.sendToPlayer(sp, CHANNEL, buf);
                sp.containerMenu = menu;
                acc.rtm$initMenu(menu);
                if (menu instanceof LegacyContainer lc) {
                    lc.addListener(new PlayerListener(sp));
                }
            }
        } else if (world.isClientSide) {
            LegacyGuiHandlerClient.openLocal(handler, modGuiId, player, world, x, y, z);
        }
    }

    /** 1.12 EntityPlayerMP as an IContainerListener (window properties) */
    private record PlayerListener(ServerPlayer player) implements IContainerListener {
        @Override
        public void sendWindowProperty(AbstractContainerMenu containerIn, int varToUpdate, int newValue) {
            this.player.connection.send(new ClientboundContainerSetDataPacket(containerIn.containerId, varToUpdate, newValue));
        }
    }
}
