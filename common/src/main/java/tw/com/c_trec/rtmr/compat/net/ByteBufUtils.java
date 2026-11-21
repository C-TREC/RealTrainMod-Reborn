package tw.com.c_trec.rtmr.compat.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/** Forge 1.12 {@code network.ByteBufUtils} subset RTM uses. Wire format only has to match between our own ends. */
public final class ByteBufUtils {
    private ByteBufUtils() {
    }

    private static FriendlyByteBuf wrap(ByteBuf buf) {
        return buf instanceof FriendlyByteBuf f ? f : new FriendlyByteBuf(buf);
    }

    public static void writeUTF8String(ByteBuf to, String string) {
        wrap(to).writeUtf(string, Short.MAX_VALUE);
    }

    public static String readUTF8String(ByteBuf from) {
        return wrap(from).readUtf(Short.MAX_VALUE);
    }

    public static void writeTag(ByteBuf to, CompoundTag tag) {
        wrap(to).writeNbt(tag);
    }

    public static CompoundTag readTag(ByteBuf from) {
        return wrap(from).readNbt();
    }

    public static void writeItemStack(ByteBuf to, ItemStack stack) {
        wrap(to).writeItem(stack);
    }

    public static ItemStack readItemStack(ByteBuf from) {
        return wrap(from).readItem();
    }

    public static void writeVarInt(ByteBuf to, int value, int maxSize) {
        wrap(to).writeVarInt(value);
    }

    public static int readVarInt(ByteBuf from, int maxSize) {
        return wrap(from).readVarInt();
    }
}
