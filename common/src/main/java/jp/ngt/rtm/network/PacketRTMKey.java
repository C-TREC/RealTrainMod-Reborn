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

import tw.com.c_trec.rtmr.network.PacketGuard;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import jp.ngt.rtm.event.RTMKeyHandlerServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketRTMKey implements IMessage, IMessageHandler<PacketRTMKey, IMessage> {
    private String playerName;
    private byte keyId;
    private String sound;

    public PacketRTMKey() {
    }

    public PacketRTMKey(Player par1Entity, byte par2Key, String par3Sound) {
        this.playerName = par1Entity.getName().getString(); // 1.12 getName(): the player name
        this.keyId = par2Key;
        this.sound = par3Sound;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.playerName);
        buffer.writeByte(this.keyId);
        ByteBufUtils.writeUTF8String(buffer, this.sound);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.playerName = ByteBufUtils.readUTF8String(buffer);
        this.keyId = buffer.readByte();
        this.sound = ByteBufUtils.readUTF8String(buffer);
    }

    @Override
    public IMessage onMessage(PacketRTMKey message, MessageContext ctx) {
        Player sender = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> doMessage(message, sender));
        return null;
    }

    /**
     * 1.12 looked the player up by the name in the packet (world.getPlayerEntityByName), so a client could press keys
     * (horn, chime, ATS, up/down, control panel, fire) for any other player.
     * port (security, user decision 2026-11-14): only for the sender itself (the client always sends its own name);
     * public for the server self-test.
     */
    public static boolean doMessage(PacketRTMKey message, Player sender) {
        if (sender == null || !sender.getName().getString().equals(message.playerName)) {
            if (sender != null) {
                PacketGuard.refuse("RTM key for another player", sender, message.playerName);
            }
            return false;
        }
        if (message.keyId == jp.ngt.rtm.RTMCore.KEY_ControlPanel && sender.getVehicle() == null) {
            return false; // (1.12 threw a NullPointerException)
        }
        RTMKeyHandlerServer.INSTANCE.onKeyDown(sender, message.keyId, message.sound);
        return true;
    }
}
