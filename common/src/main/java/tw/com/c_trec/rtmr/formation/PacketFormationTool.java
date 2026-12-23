package tw.com.c_trec.rtmr.formation;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

/**
 * Client -> server (formation tool): store the formation edited on the screen in the tool in a hand, or read the
 * formation of a train (pick block key on it) into the tool. Only the stack in that hand changes, and only when it is
 * a formation tool; placing checks the permission and the car limit itself.
 */
public class PacketFormationTool implements IMessage, IMessageHandler<PacketFormationTool, IMessage> {
    private static final byte SET = 0, READ_TRAIN = 1;
    /** the hard limit of a stored formation (the placing limit is RTMConfig#formationToolMaxCars) */
    private static final int MAX_STORED_CARS = 128;
    /** the farthest train the pick block key reads (blocks) */
    private static final double MAX_READ_DISTANCE = 64.0D;

    private byte op;
    private boolean offHand;
    private CompoundTag plan;
    private int entityId;

    public PacketFormationTool() {
    }

    public static PacketFormationTool set(InteractionHand hand, FormationPlan plan) {
        PacketFormationTool p = new PacketFormationTool();
        p.op = SET;
        p.offHand = hand == InteractionHand.OFF_HAND;
        p.plan = plan.write();
        return p;
    }

    public static PacketFormationTool readTrain(InteractionHand hand, int entityId) {
        PacketFormationTool p = new PacketFormationTool();
        p.op = READ_TRAIN;
        p.offHand = hand == InteractionHand.OFF_HAND;
        p.entityId = entityId;
        return p;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(this.op);
        buf.writeBoolean(this.offHand);
        if (this.op == SET) {
            new FriendlyByteBuf(buf).writeNbt(this.plan);
        } else {
            buf.writeInt(this.entityId);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.op = buf.readByte();
        this.offHand = buf.readBoolean();
        if (this.op == SET) {
            if (buf.readableBytes() > FormationPlan.MAX_BYTES) throw new IllegalArgumentException("formation too large");
            this.plan = new FriendlyByteBuf(buf).readNbt();
        } else {
            this.entityId = buf.readInt();
        }
    }

    @Override
    public IMessage onMessage(PacketFormationTool message, MessageContext ctx) {
        ServerPlayer player = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> message.apply(player));
        return null;
    }

    private void apply(ServerPlayer player) {
        if (player == null) return;
        InteractionHand hand = this.offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack stack = player.getItemInHand(hand);
        if (!ItemFormationTool.isTool(stack)) return;
        if (this.op == SET) {
            FormationPlan plan = FormationPlan.read(this.plan);
            if (plan.cars.size() > MAX_STORED_CARS) return;
            plan.writeTo(stack);
        } else if (this.op == READ_TRAIN) {
            Entity e = player.level().getEntity(this.entityId);
            if (e instanceof EntityBogie bogie) e = bogie.getTrain();
            if (!(e instanceof EntityTrainBase train) || train.isRemoved()) return;
            if (train.distanceToSqr(player) > MAX_READ_DISTANCE * MAX_READ_DISTANCE) return;
            FormationPlan plan = FormationPlan.fromTrain(train);
            if (plan.cars.size() > MAX_STORED_CARS) plan.cars.subList(MAX_STORED_CARS, plan.cars.size()).clear();
            plan.writeTo(stack);
            NGTLog.sendChatMessage(player, "rtmr.formation.read", plan.cars.size());
        }
    }
}
