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

import tw.com.c_trec.rtmr.network.PacketGuard;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.network.PacketCustom;
import jp.ngt.rtm.block.tileentity.TileEntityStation;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code PacketStationData} (client -> server): the station GUI's
 * name and width / height / depth as the station's NBT, applied with TileEntityStation#setData. Registered after the
 * 1.12 RTM packets (AppleExtended sent the station name with the generic PacketNBT).
 */
public class PacketStationData extends PacketCustom implements IMessageHandler<PacketStationData, IMessage> {
    private CompoundTag nbt;

    public PacketStationData() {
    }

    public PacketStationData(TileEntityStation par1) {
        super(par1);
        this.nbt = par1.writeToNBT(new CompoundTag());
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        super.toBytes(buffer);
        ByteBufUtils.writeTag(buffer, this.nbt);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        super.fromBytes(buffer);
        this.nbt = ByteBufUtils.readTag(buffer);
    }

    @Override
    public IMessage onMessage(PacketStationData message, MessageContext ctx) {
        net.minecraft.world.entity.player.Player player = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> doMessage(message, player));
        return null;
    }

    /**
     * port (security, user decision 2026-11-14): the station screen is opened by right-clicking the block; only a
     * station within reach (K / 1.12 accepted any loaded coordinate). Public for the server self-test.
     */
    public static boolean doMessage(PacketStationData message, net.minecraft.world.entity.player.Player player) {
        net.minecraft.core.BlockPos pos = message.getTargetPos();
        if (message.nbt == null || !PacketGuard.inReach(player, pos) || !(player.level().getBlockEntity(pos) instanceof TileEntityStation tile)) {
            PacketGuard.refuse("station data (not a station within reach)", player, pos);
            return false;
        }
        tile.setData(message.nbt);
        return true;
    }
}
