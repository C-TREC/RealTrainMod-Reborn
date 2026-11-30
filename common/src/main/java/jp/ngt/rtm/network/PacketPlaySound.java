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
import jp.ngt.ngtlib.network.PacketCustom;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMCore;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketPlaySound extends PacketCustom implements IMessageHandler<PacketPlaySound, IMessage> {
    private String sound;
    private float volume;
    private float pitch;

    public PacketPlaySound() {
    }

    public PacketPlaySound(Entity par1, String sound2, float par3, float par4) {
        super(par1);
        this.sound = sound2;
        this.volume = par3;
        this.pitch = par4;
    }

    public PacketPlaySound(BlockEntity par1, String sound2, float par3, float par4) {
        super(par1);
        this.sound = sound2;
        this.volume = par3;
        this.pitch = par4;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        super.toBytes(buffer);
        ByteBufUtils.writeUTF8String(buffer, this.sound);
        buffer.writeFloat(this.volume);
        buffer.writeFloat(this.pitch);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        super.fromBytes(buffer);
        this.sound = ByteBufUtils.readUTF8String(buffer);
        this.volume = buffer.readFloat();
        this.pitch = buffer.readFloat();
    }

    @Override
    public IMessage onMessage(PacketPlaySound message, MessageContext ctx) {
        ThreadUtil.runOnClientThread(() -> doMessage(message));
        return null;
    }

    private void doMessage(PacketPlaySound message) {
        Level world = NGTUtil.getClientWorld();
        if (message.forEntity()) {
            Entity entity = message.getEntity(world);
            if (entity != null) {
                RTMCore.proxy.playSound(entity, message.sound, message.volume, message.pitch);
            }
        } else {
            BlockEntity entity = message.getTileEntity(world);
            if (entity != null) {
                RTMCore.proxy.playSound(entity, message.sound, message.volume, message.pitch);
            }
        }
    }
}