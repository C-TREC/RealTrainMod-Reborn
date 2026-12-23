package tw.com.c_trec.rtmr.network;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import jp.ngt.rtm.entity.npc.EntityNPC;
import jp.ngt.rtm.entity.npc.Menu;
import jp.ngt.rtm.entity.npc.MenuEntry;
import jp.ngt.rtm.entity.npc.Role;
import jp.ngt.rtm.gui.ContainerNPC;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import tw.com.c_trec.rtmr.entity.npc.NpcTrade;

/**
 * Client -> server: the player pressed "buy" / "sell" in the screen of a salesperson / buyer NPC. The server does the
 * trade on the counter of the ContainerNPC the player has open ({@link NpcTrade}), with the menu it has itself.
 * For "buy" the client names the menu entry it showed (index, the entry's item and price) and how many; the server
 * trades only when its own entry there is the same.
 */
public class PacketNpcTrade implements IMessage, IMessageHandler<PacketNpcTrade, IMessage> {
    public static final byte BUY = 0;
    public static final byte SELL = 1;

    private int npcId;
    private byte action;
    private int index;
    private int count;
    private ItemStack item = ItemStack.EMPTY;
    private int price;

    public PacketNpcTrade() {
    }

    /** "sell" everything on the counter */
    public static PacketNpcTrade sell(EntityNPC npc) {
        PacketNpcTrade p = new PacketNpcTrade();
        p.npcId = npc.getId();
        p.action = SELL;
        return p;
    }

    /** "buy" menu entry {@code index} ({@code entry} as the client shows it), {@code count} times (0: the entry as it is) */
    public static PacketNpcTrade buy(EntityNPC npc, int index, MenuEntry entry, int count) {
        PacketNpcTrade p = new PacketNpcTrade();
        p.npcId = npc.getId();
        p.action = BUY;
        p.index = index;
        p.count = count;
        p.item = entry.item;
        p.price = entry.price;
        return p;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.npcId);
        buf.writeByte(this.action);
        if (this.action == BUY) {
            buf.writeInt(this.index);
            buf.writeInt(this.count);
            ByteBufUtils.writeItemStack(buf, this.item);
            buf.writeInt(this.price);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.npcId = buf.readInt();
        this.action = buf.readByte();
        if (this.action == BUY) {
            this.index = buf.readInt();
            this.count = buf.readInt();
            this.item = ByteBufUtils.readItemStack(buf);
            this.price = buf.readInt();
        }
    }

    @Override
    public IMessage onMessage(PacketNpcTrade message, MessageContext ctx) {
        ServerPlayer player = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> accept(message, player));
        return null;
    }

    /**
     * server thread: the trade, only in the NPC screen the sender has open (within its reach) and only of that NPC's
     * kind (a salesperson sells, a buyer buys).
     * @return whether the counter changed
     */
    private static boolean accept(PacketNpcTrade message, ServerPlayer sender) {
        if (!(sender.containerMenu instanceof ContainerNPC container) || container.getNpc().getId() != message.npcId
                || !container.stillValid(sender)) {
            PacketGuard.refuse("NPC trade (no such NPC screen open)", sender, message.npcId);
            return false;
        }
        EntityNPC npc = container.getNpc();
        Menu list = new Menu(npc.getMenu(), npc.getRole());
        boolean done;
        if (message.action == BUY && npc.getRole() == Role.SALESPERSON) {
            MenuEntry base = message.index >= 0 && message.index < list.getList().size() ? list.get(message.index) : null;
            MenuEntry chosen = base != null && base.price == message.price && ItemStack.matches(base.item, message.item)
                    ? NpcTrade.chosen(list, message.index, message.count) : null;
            done = chosen != null && NpcTrade.buy(container, chosen);
        } else if (message.action == SELL && npc.getRole() == Role.BUYER) {
            done = NpcTrade.sell(container, list);
        } else {
            done = false;
        }
        if (done) {
            container.broadcastChanges();
        }
        return done;
    }
}
