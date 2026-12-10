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

import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMEntity;
import com.anatawa12.fixRtm.ThreadUtil;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketVehicleMovement implements IMessage, IMessageHandler<PacketVehicleMovement, IMessage> {
    private static final double SAMPLING = 256.0D;
    private static final double DIV_32 = 1.0D / SAMPLING;

    public int entityId;
    /**
     * 0:Other, 1:Train, 2:Vehicle
     */
    public byte type;
    public int vehicleX, vehicleY, vehicleZ;
    public float vehicleYaw, vehiclePitch, vehicleRoll, vehicleSpeed;
    public long serverTick;

    /** port: "removed" marker; 1.12 sent -1 and treated every y < 0 as removed, but 1.20 entities can be below y = 0 */
    public static final int DEAD_Y = Integer.MIN_VALUE;

    public PacketVehicleMovement() {
    }

    public PacketVehicleMovement(Entity par1, boolean onDead) {
        this.entityId = par1.getId();
        this.type = 0;
        this.vehicleX = NGTMath.floor(par1.getX() * SAMPLING);
        this.vehicleY = NGTMath.floor(par1.getY() * SAMPLING);
        this.vehicleZ = NGTMath.floor(par1.getZ() * SAMPLING);
        this.vehicleYaw = par1.getYRot();
        this.vehiclePitch = par1.getXRot();
        this.serverTick = par1.tickCount;
        if (par1 instanceof EntityVehicleBase) {
            this.type = 2;
            this.vehicleRoll = ((EntityVehicleBase) par1).getRoll();
            this.vehicleSpeed = ((EntityVehicleBase) par1).getSpeed();
        } else {
            this.vehicleRoll = ((EntityBogie) par1).rotationRoll;
        }

        if (onDead) {
            this.vehicleY = DEAD_Y; // port: was -1 (y < 0 is a valid height in 1.20)
        }
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.entityId);
        buffer.writeByte(this.type);
        buffer.writeInt(this.vehicleX);
        buffer.writeInt(this.vehicleY);
        buffer.writeInt(this.vehicleZ);
        buffer.writeFloat(this.vehicleYaw);
        buffer.writeFloat(this.vehiclePitch);
        buffer.writeFloat(this.vehicleRoll);
        buffer.writeFloat(this.vehicleSpeed);
        buffer.writeLong(this.serverTick);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.entityId = buffer.readInt();
        this.type = buffer.readByte();
        this.vehicleX = buffer.readInt();
        this.vehicleY = buffer.readInt();
        this.vehicleZ = buffer.readInt();
        this.vehicleYaw = buffer.readFloat();
        this.vehiclePitch = buffer.readFloat();
        this.vehicleRoll = buffer.readFloat();
        this.vehicleSpeed = buffer.readFloat();
        this.serverTick = buffer.readLong();
    }

    @Override
    public IMessage onMessage(PacketVehicleMovement message, MessageContext ctx) {
        // port: 1.12 handled this on the network thread; 1.20 client entity storage is not thread safe
        ThreadUtil.runOnClientThread(() -> apply(message));
        return null;
    }

    /** client thread: one movement update (also each entry of tw.com.c_trec.rtmr.network.PacketVehicleMovementBatch) */
    public static void apply(PacketVehicleMovement message) {
        Level world = NGTUtil.getClientWorld();
        if (world == null) {
            return;
        }

        if (message.vehicleY == DEAD_Y) {
            deleteEntity(world, message.entityId);
            return;
        }

        Entity entity = world.getEntity(message.entityId);
        if (entity != null && !entity.isRemoved()) {
            double x = (double) message.vehicleX * DIV_32;
            double y = (double) message.vehicleY * DIV_32;
            double z = (double) message.vehicleZ * DIV_32;
            entity.syncPacketPositionCodec(x, y, z); // 1.12 serverPosX/Y/Z = EntityTracker.getPositionLong
            if (entity instanceof EntityVehicleBase) {
                ((EntityVehicleBase) entity).setPositionAndRotationDirect(x, y, z, message.vehicleYaw, message.vehiclePitch,
                        RTMEntity.FREQ_VEHICLE, false, message.serverTick);
                ((EntityVehicleBase) entity).setRollAndSpeed(message.vehicleSpeed, message.vehicleRoll);
            } else {
                entity.lerpTo(x, y, z, message.vehicleYaw, message.vehiclePitch,
                        RTMEntity.FREQ_VEHICLE, false); // 1.12 setPositionAndRotationDirect
                ((EntityBogie) entity).setRoll(message.vehicleRoll);
            }
        } else {
            NGTLog.trace("[PVM] Entity is null or dead %d", message.entityId); // port: 1.12 debug (INFO); a packet can still race the spawn/despawn
        }
    }

    private static void deleteEntity(Level world, int id) {
        Entity entity = world.getEntity(id);
        // (1.12 also searched world.weatherEffects for the WeatherEffectDummy, which the port does not use)

        if (entity != null) {

            entity.discard(); // 1.12 setDead (RTM entities: discard -> setDead)
        }
    }
}