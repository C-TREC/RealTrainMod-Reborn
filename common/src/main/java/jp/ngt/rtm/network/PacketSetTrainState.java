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
import jp.ngt.ngtlib.network.PacketCustom;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketSetTrainState extends PacketCustom implements IMessageHandler<PacketSetTrainState, IMessage> {
    private TrainStateType stateId;
    private byte stateData;

    public PacketSetTrainState() {
    }

    public PacketSetTrainState(EntityVehicleBase train, TrainStateType par2, byte par3) {
        super(train);
        this.stateId = par2;
        this.stateData = par3;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        super.toBytes(buffer);
        buffer.writeInt(this.stateId.id);
        buffer.writeByte(this.stateData);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        super.fromBytes(buffer);
        this.stateId = TrainState.getStateType(buffer.readInt());
        this.stateData = buffer.readByte();
    }

    @Override
    public IMessage onMessage(PacketSetTrainState message, MessageContext ctx) {
        Player entityplayer = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> doMessage(message, entityplayer));
        return null;
    }

    public static void doMessage(PacketSetTrainState message, Player entityplayer) {
        Level world = entityplayer.level();
        Entity entity = message.getEntity(world);
        // only a vehicle the sender can see (scripts / GUI / keys of a client only see vehicles it was sent; 1.12
        // accepted any loaded vehicle id)
        if (entity instanceof EntityVehicleBase && !PacketGuard.canSee(entityplayer, entity)) {
            PacketGuard.refuse("train state (vehicle not visible)", entityplayer, entity);
        } else if (entity instanceof EntityVehicleBase) {
            // answered even when the state does not change (DataMap#applyPlayerChange)
            jp.ngt.rtm.modelpack.state.DataMap.applyPlayerChange(() -> ((EntityVehicleBase) entity).setVehicleState(message.stateId, message.stateData));
        }
    }
}