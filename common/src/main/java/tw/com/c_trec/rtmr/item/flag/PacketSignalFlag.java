package tw.com.c_trec.rtmr.item.flag;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

import java.nio.charset.StandardCharsets;

/**
 * Client -> server (signal flags), a choice of the flag wheel: unfurl or furl the flag in a hand, or give a hand
 * signal. A signal is an action id from the client's signal_flag_actions (resource packs, add-ons: the server does not
 * know them) and the unfurled state it wants for the red and the green flag; the server only changes flags the player
 * holds. "" ends the signal. The new stacks reach every player as usual.
 */
public class PacketSignalFlag implements IMessage, IMessageHandler<PacketSignalFlag, IMessage> {
    /** flag state of a signal: leave as it is, furled, unfurled */
    public static final byte KEEP = 0, FURL = 1, UNFURL = 2;
    private static final int MAX_ID = 96;

    public boolean offHand;
    public boolean unfurled;
    /** null: unfurl / furl {@link #offHand}; else the signal's action id ("" ends it) */
    public String action;
    public byte red = KEEP, green = KEEP;

    public PacketSignalFlag() {
    }

    public PacketSignalFlag(InteractionHand hand, boolean unfurled) {
        this.offHand = hand == InteractionHand.OFF_HAND;
        this.unfurled = unfurled;
    }

    public PacketSignalFlag(String action, byte red, byte green) {
        this.action = action;
        this.red = red;
        this.green = green;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(this.offHand);
        buf.writeBoolean(this.unfurled);
        buf.writeBoolean(this.action != null);
        if (this.action != null) {
            byte[] b = this.action.getBytes(StandardCharsets.UTF_8);
            buf.writeShort(b.length);
            buf.writeBytes(b);
            buf.writeByte(this.red);
            buf.writeByte(this.green);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.offHand = buf.readBoolean();
        this.unfurled = buf.readBoolean();
        if (buf.readBoolean()) {
            int n = buf.readUnsignedShort();
            if (n > MAX_ID * 4) throw new IllegalArgumentException("signal flag action id too long");
            byte[] b = new byte[n];
            buf.readBytes(b);
            this.action = new String(b, StandardCharsets.UTF_8);
            this.red = buf.readByte();
            this.green = buf.readByte();
        }
    }

    @Override
    public IMessage onMessage(PacketSignalFlag message, MessageContext ctx) {
        ServerPlayer player = ctx.getServerHandler().player;
        if (message.action != null) {
            ThreadUtil.runOnServerThread(() -> signal(player, message.action, message.red, message.green));
        } else {
            ThreadUtil.runOnServerThread(() -> apply(player, message.offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, message.unfurled));
        }
        return null;
    }

    /** server: the flag in {@code hand} unfurled or furled; nothing when that hand holds no flag */
    public static void apply(ServerPlayer player, InteractionHand hand, boolean unfurled) {
        if (player == null) return;
        ItemStack stack = player.getItemInHand(hand);
        if (!ItemSignalFlag.isFlag(stack) || ItemSignalFlag.isUnfurled(stack) == unfurled) return;
        ItemStack changed = stack.copy();
        ItemSignalFlag.setUnfurled(changed, unfurled);
        player.setItemInHand(hand, changed);
    }

    /** an action id: namespace:path in lower case, as resource locations (or "" for none) */
    static boolean validId(String id) {
        return id.isEmpty() || (id.length() <= MAX_ID && net.minecraft.resources.ResourceLocation.tryParse(id) != null);
    }

    /** server: the signal on every flag the player holds, with the unfurled state it asks for */
    public static void signal(ServerPlayer player, String action, byte red, byte green) {
        if (player == null || !validId(action)) return;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof ItemSignalFlag flag)) continue;
            ItemStack changed = stack.copy();
            ItemSignalFlag.setAction(changed, action);
            byte state = flag.color == ItemSignalFlag.Color.RED ? red : green;
            if (state != KEEP) ItemSignalFlag.setUnfurled(changed, state == UNFURL);
            if (!ItemStack.isSameItemSameTags(changed, stack)) player.setItemInHand(hand, changed);
        }
    }
}
