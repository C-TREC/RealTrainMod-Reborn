/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): rewritten in Java and ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.network;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import jp.ngt.rtm.item.ItemBlockMarker;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code PacketMarkerItemSettings} (Kotlin; client -> server): sets the
 * marker height (NBT byte "MarkerHeight", 0..15) of the marker item in the selected hotbar slot. Registered after the
 * 1.12 RTM packets.
 */
public class PacketMarkerItemSettings implements IMessage, IMessageHandler<PacketMarkerItemSettings, IMessage> {
    private int hotbarSlot;
    private int height;

    public PacketMarkerItemSettings() {
    }

    public PacketMarkerItemSettings(int hotbarSlot, int height) {
        this.hotbarSlot = hotbarSlot;
        this.height = height;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeByte(this.hotbarSlot);
        buffer.writeByte(this.height);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.hotbarSlot = buffer.readByte();
        this.height = buffer.readByte();
    }

    @Override
    public IMessage onMessage(PacketMarkerItemSettings message, MessageContext ctx) {
        ServerPlayer player = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> apply(message, player));
        return null;
    }

    private static void apply(PacketMarkerItemSettings message, ServerPlayer player) {
        if (message.hotbarSlot < 0 || message.hotbarSlot > 8 || player.getInventory().selected != message.hotbarSlot) {
            return;
        }

        ItemStack itemStack = player.getInventory().getItem(message.hotbarSlot);
        if (itemStack.isEmpty() || !(itemStack.getItem() instanceof ItemBlockMarker)) {
            return;
        }

        ItemBlockMarker.setMarkerHeight(itemStack, message.height);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();

        player.connection.send(new ClientboundContainerSetSlotPacket(player.inventoryMenu.containerId,
                player.inventoryMenu.incrementStateId(), 36 + message.hotbarSlot, itemStack));
    }
}
