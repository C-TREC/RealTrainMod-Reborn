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
import jp.ngt.rtm.electric.TileEntitySignalConverter;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketSignalConverter extends PacketCustom implements IMessageHandler<PacketSignalConverter, IMessage> {
    private int comparatorIndex;
    private int signal1, signal2;

    public PacketSignalConverter() {
    }

    public PacketSignalConverter(TileEntitySignalConverter par1, int par2, int par3, int par4) {
        super(par1);
        this.comparatorIndex = par2;
        this.signal1 = par3;
        this.signal2 = par4;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        super.toBytes(buffer);
        buffer.writeInt(this.comparatorIndex);
        buffer.writeInt(this.signal1);
        buffer.writeInt(this.signal2);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        super.fromBytes(buffer);
        this.comparatorIndex = buffer.readInt();
        this.signal1 = buffer.readInt();
        this.signal2 = buffer.readInt();
    }

    @Override
    public IMessage onMessage(PacketSignalConverter message, MessageContext ctx) {
        net.minecraft.world.entity.player.Player player = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> doMessage(message, player));
        return null;
    }

    /**
     * port (security, user decision 2026-11-14): the converter screen is opened by right-clicking the block; only a
     * signal converter within reach (1.12 cast whatever block entity was at any coordinate, loading its chunk).
     * Public for the server self-test.
     */
    public static boolean doMessage(PacketSignalConverter message, net.minecraft.world.entity.player.Player player) {
        net.minecraft.core.BlockPos pos = message.getTargetPos();
        if (!PacketGuard.inReach(player, pos) || !(player.level().getBlockEntity(pos) instanceof TileEntitySignalConverter tile)) {
            PacketGuard.refuse("signal converter settings (not a converter within reach)", player, pos);
            return false;
        }
        tile.setSignalProp(message.signal1, message.signal2, TileEntitySignalConverter.ComparatorType.getType(message.comparatorIndex));
        return true;
    }
}
