/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.network;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketSyncItem implements IMessage, IMessageHandler<PacketSyncItem, IMessage> {
    private String playerName;
    private ItemStack item;
    public int slotNumber;

    public PacketSyncItem() {
    }

    public PacketSyncItem(Player par1, ItemStack par2, int par3) {
        this.playerName = par1.getName().getString();
        this.item = par2;
        this.slotNumber = par3;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.playerName);
        ByteBufUtils.writeItemStack(buffer, this.item);
        buffer.writeInt(this.slotNumber);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.playerName = ByteBufUtils.readUTF8String(buffer);
        this.item = ByteBufUtils.readItemStack(buffer);
        this.slotNumber = buffer.readInt();
    }

    @Override
    public IMessage onMessage(PacketSyncItem message, MessageContext ctx) {
        Player sender = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> doMessage(message, sender));
        return null;
    }

    private static boolean loggedRejection;

    /**
     * 1.12 looked the player up by name (World#getPlayerEntityByName in the sender's world) and set the slot of
     * whatever container that player had open.
     * port (security, user decision 2026-11-12): only the sender's own container is changed. The only sender,
     * GuiSalesperson#changeSlot, names its own player and a slot of its ContainerNPC (the sender is always in its own
     * world, so the 1.12 name lookup found exactly the sender there); a packet naming another player, a sender without
     * an open ContainerNPC or a slot outside it is ignored (logged once at debug) instead of rewriting someone else's
     * inventory or throwing on the server thread.
     */
    public static boolean doMessage(PacketSyncItem message, Player sender) {
        net.minecraft.world.inventory.AbstractContainerMenu menu = sender.containerMenu;
        if (!sender.getName().getString().equals(message.playerName)
                || !(menu instanceof jp.ngt.rtm.gui.ContainerNPC)
                || message.slotNumber < 0 || message.slotNumber >= menu.slots.size()) {
            if (!loggedRejection) {
                loggedRejection = true;
                jp.ngt.ngtlib.io.NGTLog.debug("[RTM] Ignored PacketSyncItem from %s (player %s, slot %d, menu %s)",
                        sender.getName().getString(), message.playerName, message.slotNumber, menu.getClass().getSimpleName());
            }
            return false;
        }
        menu.getSlot(message.slotNumber).set(message.item);
        menu.broadcastChanges();
        return true;
    }
}
