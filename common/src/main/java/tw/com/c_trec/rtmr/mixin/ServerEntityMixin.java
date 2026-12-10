package tw.com.c_trec.rtmr.mixin;

import jp.ngt.rtm.entity.vehicle.VehicleTrackerEntry;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import tw.com.c_trec.rtmr.network.VehicleMovementSync;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Consumer;

/**
 * 1.12 fixRTM newEntityTrackerEntry: RTM vehicles and bogies are tracked by VehicleTrackerEntry, which replaces the
 * vanilla position / velocity updates by PacketVehicleMovement (see {@link VehicleTrackerEntry}).
 */
@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {
    @Shadow
    @Final
    private Entity entity;
    @Shadow
    @Final
    private int updateInterval;
    @Shadow
    @Final
    private Consumer<Packet<?>> broadcast;
    @Shadow
    private int tickCount;
    @Shadow
    private List<Entity> lastPassengers;

    @Shadow
    protected abstract void sendDirtyEntityData();

    /** vehicles / bogies: what was last sent ({@link VehicleMovementSync}) */
    @Unique
    private VehicleMovementSync.State rtm$moveState;

    @Unique
    private VehicleMovementSync.State rtm$moveState() {
        if (this.rtm$moveState == null) {
            this.rtm$moveState = new VehicleMovementSync.State();
        }
        return this.rtm$moveState;
    }

    /** a player starts tracking the vehicle: it gets the next movement update even if nothing changed */
    @Inject(method = "addPairing", at = @At("TAIL"))
    private void rtm$vehiclePairing(ServerPlayer player, CallbackInfo ci) {
        if (VehicleTrackerEntry.isVehicle(this.entity)) {
            this.rtm$moveState().forceNext();
        }
    }

    @Inject(method = "sendChanges", at = @At("HEAD"), cancellable = true)
    private void rtm$vehicleTracker(CallbackInfo ci) {
        if (!VehicleTrackerEntry.isVehicle(this.entity)) {
            return;
        }
        ci.cancel();

        List<Entity> list = this.entity.getPassengers();
        if (!list.equals(this.lastPassengers)) {
            this.broadcast.accept(new ClientboundSetPassengersPacket(this.entity));
            // 1.20 ServerEntity: resync dismounted players (no 1.12 counterpart; 1.20 client dismount handling)
            for (Entity e : this.lastPassengers) {
                if (!list.contains(e) && e instanceof ServerPlayer) {
                    ServerPlayer sp = (ServerPlayer) e;
                    sp.connection.teleport(sp.getX(), sp.getY(), sp.getZ(), sp.getYRot(), sp.getXRot());
                }
            }
            this.lastPassengers = list;
        }

        VehicleTrackerEntry.sendMovement(this.entity, this.tickCount, this.updateInterval, this.rtm$moveState());

        this.sendDirtyEntityData();

        ++this.tickCount;
    }
}
