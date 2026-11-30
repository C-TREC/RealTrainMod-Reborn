/*
 *
 *  * RealTrainMod 1.7.10 / KaizPatchX
 *  *
 *  * Original code (c) NGT-5479 (RealTrainMod), distributed with permission; see LICENSE.txt.
 *  * Modifications (c) 2021 Kaiz_JP and other contributors (KaizPatchX).
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * The KaizPatchX and RealTrainMod:Reborn changes are licensed under the GNU Lesser General Public
 *  * License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.network;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import jp.ngt.rtm.RTMItem;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import jp.ngt.rtm.gui.ContainerRailItemSettings;
import jp.ngt.rtm.item.ItemRail;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code PacketRailItemSettings} (client -> server): applies the rail
 * item settings screen (ballast block from the container, "No Ballast", height) to the rail item in the locked hotbar
 * slot. Registered after the 1.12 RTM packets.
 */
public class PacketRailItemSettings implements IMessage, IMessageHandler<PacketRailItemSettings, IMessage> {
    private float height;
    private boolean noBallast;

    public PacketRailItemSettings() {
    }

    public PacketRailItemSettings(float height, boolean noBallast) {
        this.height = height;
        this.noBallast = noBallast;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeFloat(this.height);
        buffer.writeBoolean(this.noBallast);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.height = buffer.readFloat();
        this.noBallast = buffer.readBoolean();
    }

    @Override
    public IMessage onMessage(PacketRailItemSettings message, MessageContext ctx) {
        ServerPlayer player = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> apply(message, player));
        return null;
    }

    private static void apply(PacketRailItemSettings message, ServerPlayer player) {
        if (!(player.containerMenu instanceof ContainerRailItemSettings container)) {
            return;
        }

        ItemStack rail = container.getRailItem();
        if (rail.isEmpty() || rail.getItem() != RTMItem.itemLargeRail) {
            return;
        }

        ResourceStateRail property = container.createAppliedProperty(message.height, message.noBallast);
        ((ItemRail) RTMItem.itemLargeRail).setModelState(rail, property);
        player.containerMenu.broadcastChanges();
        updateCurrentItem(player);
    }

    /** K S2FPacketSetSlot for the selected hotbar slot of the player's inventory container */
    private static void updateCurrentItem(ServerPlayer player) {
        int slot = 36 + player.getInventory().selected;
        player.connection.send(new ClientboundContainerSetSlotPacket(player.inventoryMenu.containerId,
                player.inventoryMenu.incrementStateId(), slot, player.getInventory().getSelected()));
    }
}
