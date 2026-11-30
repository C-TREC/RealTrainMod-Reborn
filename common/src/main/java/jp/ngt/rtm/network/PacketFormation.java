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
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.FormationManager;
import net.minecraft.nbt.CompoundTag;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketFormation implements IMessage, IMessageHandler<PacketFormation, IMessage> {
    private long formationId;
    private CompoundTag data;

    public PacketFormation() {
    }

    public PacketFormation(Formation par2) {
        this.formationId = par2.id;
        this.data = new CompoundTag();
        par2.writeToNBT(this.data, true);
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeLong(this.formationId);
        ByteBufUtils.writeTag(buffer, this.data);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.formationId = buffer.readLong();
        this.data = ByteBufUtils.readTag(buffer);
    }

    @Override
    public IMessage onMessage(PacketFormation message, MessageContext ctx) {
        ThreadUtil.runOnMainThread(ctx.side, () -> doMessage(message));
        return null;
    }

    private void doMessage(PacketFormation message) {
        Formation formation = Formation.readFromNBT(message.data, true);
        FormationManager.getInstance().setFormation(message.formationId, formation);
    }
}