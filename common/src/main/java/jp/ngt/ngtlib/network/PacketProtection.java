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

package jp.ngt.ngtlib.network;

import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketProtection implements IMessage, IMessageHandler<PacketProtection, IMessage> {
    private String name;
    private CompoundTag data;

    public PacketProtection() {
    }

    public PacketProtection(String par1, CompoundTag par2) {
        this.name = par1;
        this.data = par2;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.name);
        ByteBufUtils.writeTag(buffer, this.data);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.name = ByteBufUtils.readUTF8String(buffer);
        this.data = ByteBufUtils.readTag(buffer);
    }

    @Override
    public IMessage onMessage(PacketProtection message, MessageContext ctx) {
        // port: run on the client thread. The login-time packets (ProtectionManager#sendDataToClient on join) reach
        //  the network thread before the client thread has processed the login packet that creates the client world,
        //  so the 1.12 world check below would drop them; queued, they run after the world exists.
        com.anatawa12.fixRtm.ThreadUtil.runOnClientThread(() -> {
            Level world = NGTUtil.getClientWorld();
            if (world == null) {
                return;
            }

            jp.ngt.ngtlib.protection.ProtectionManager.INSTANCE.receivePacket(message.name, message.data);
        });
        return null;
    }
}