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

package jp.ngt.mcte.network;

import io.netty.buffer.ByteBuf;
import jp.ngt.mcte.editor.EntityEditor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketResetSlot implements IMessage, IMessageHandler<PacketResetSlot, IMessage> {
    public String playerName;
    public int slotNumber;
    public int xPosition;
    public int yPosition;

    public PacketResetSlot() {
    }

    public PacketResetSlot(EntityEditor par1, Slot par2) {
        this.playerName = jp.ngt.mcte.editor.EditorManager.getName(par1.getPlayer());
        this.slotNumber = par2.index;
        this.xPosition = par2.x;
        this.yPosition = par2.y;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.playerName);
        buffer.writeInt(this.slotNumber);
        buffer.writeInt(this.xPosition);
        buffer.writeInt(this.yPosition);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.playerName = ByteBufUtils.readUTF8String(buffer);
        this.slotNumber = buffer.readInt();
        this.xPosition = buffer.readInt();
        this.yPosition = buffer.readInt();
    }

    @Override
    public IMessage onMessage(PacketResetSlot message, MessageContext ctx) {
        // port (security, user decision 2026-11-14): only the sender's own menu (1.12 used the name in the packet, i.e.
        // any player's), and a slot number inside it (getSlot threw on the network thread otherwise)
        Player player = ctx.getServerHandler().player;
        if (jp.ngt.mcte.editor.EditorManager.getName(player).equals(message.playerName)
                && message.slotNumber >= 0 && message.slotNumber < player.containerMenu.slots.size()) {
            Slot slot = player.containerMenu.getSlot(message.slotNumber);
            if (slot != null) {
                ((tw.com.c_trec.rtmr.mixin.SlotAccessor) slot).rtm$setX(message.xPosition);
                ((tw.com.c_trec.rtmr.mixin.SlotAccessor) slot).rtm$setY(message.yPosition);
                //NGTLog.debug("[RTM](Server) Reset Slot Position : " + message.slotNumber);
            }
        }
        return null;
    }
}