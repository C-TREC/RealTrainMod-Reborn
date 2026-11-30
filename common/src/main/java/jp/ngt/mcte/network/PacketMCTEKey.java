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
import jp.ngt.mcte.MCTEKeyHandlerServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketMCTEKey implements IMessage, IMessageHandler<PacketMCTEKey, IMessage> {
    private String playerName;
    private byte keyId;

    public PacketMCTEKey() {
    }

    public PacketMCTEKey(Player par1Entity, byte par2Key) {
        this.playerName = jp.ngt.mcte.editor.EditorManager.getName(par1Entity);
        this.keyId = par2Key;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.playerName);
        buffer.writeByte(this.keyId);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.playerName = ByteBufUtils.readUTF8String(buffer);
        this.keyId = buffer.readByte();
    }

    @Override
    public IMessage onMessage(PacketMCTEKey message, MessageContext ctx) {
        // port: on the server thread (1.12: network thread; the key opens GUIs and edits the world)
        ctx.getServerHandler().player.server.execute(() -> {
            // port (security, user decision 2026-11-14): 1.12 looked the player up by the name in the packet, so a
            // client could press MCTE keys for another player (or for null, which PermissionManager treats as OP)
            Player player = ctx.getServerHandler().player;
            if (!jp.ngt.mcte.editor.EditorManager.getName(player).equals(message.playerName)) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("MCTE key for another player", player, message.playerName);
                return;
            }
            MCTEKeyHandlerServer.INSTANCE.onKeyDown(player, message.keyId);
        });
        return null;
    }
}