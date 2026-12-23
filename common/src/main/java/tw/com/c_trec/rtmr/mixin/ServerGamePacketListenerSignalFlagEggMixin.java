package tw.com.c_trec.rtmr.mixin;

import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.item.flag.SignalFlagEgg;

/**
 * signal flag easter egg: hand swaps, sneaks and swings of the player. The handlers start on the network thread and
 * hand themselves to the server thread; counted there only (once each).
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerSignalFlagEggMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handlePlayerAction", at = @At("HEAD"))
    private void rtmr$eggSwap(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (this.player.getServer() != null && this.player.getServer().isSameThread() && !this.player.isSpectator()
                && packet.getAction() == ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND) {
            SignalFlagEgg.onSwap(this.player);
        }
    }

    @Inject(method = "handlePlayerCommand", at = @At("HEAD"))
    private void rtmr$eggSneak(ServerboundPlayerCommandPacket packet, CallbackInfo ci) {
        if (this.player.getServer() != null && this.player.getServer().isSameThread()
                && packet.getAction() == ServerboundPlayerCommandPacket.Action.PRESS_SHIFT_KEY) {
            SignalFlagEgg.onSneak(this.player);
        }
    }

    @Inject(method = "handleAnimate", at = @At("HEAD"))
    private void rtmr$eggSwing(ServerboundSwingPacket packet, CallbackInfo ci) {
        if (this.player.getServer() != null && this.player.getServer().isSameThread()) {
            SignalFlagEgg.onSwing(this.player);
        }
    }
}
