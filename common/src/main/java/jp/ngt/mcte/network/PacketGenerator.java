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

package jp.ngt.mcte.network;

import io.netty.buffer.ByteBuf;
import jp.apple.appleextended.log.AppleLogger;
import jp.ngt.ngtlib.block.BlockUtil;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketGenerator implements IMessage, IMessageHandler<PacketGenerator, IMessage> {
    private int x;
    private int y;
    private int z;
    private String blockName;
    private byte metadata;

    public PacketGenerator() {
    }

    /**
     * ブロックの情報を1つずつ送る
     */
    public PacketGenerator(int par1, int par2, int par3, String par4, byte par5) {
        this.x = par1;
        this.y = par2;
        this.z = par3;
        this.blockName = par4;
        this.metadata = par5;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.x);
        buffer.writeInt(this.y);
        buffer.writeInt(this.z);
        ByteBufUtils.writeUTF8String(buffer, this.blockName);
        buffer.writeByte(this.metadata);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.x = buffer.readInt();
        this.y = buffer.readInt();
        this.z = buffer.readInt();
        this.blockName = ByteBufUtils.readUTF8String(buffer);
        this.metadata = buffer.readByte();
    }

    @Override
    public IMessage onMessage(PacketGenerator message, MessageContext ctx) {
        // port: on the server thread (1.12: network thread)
        ctx.getServerHandler().player.server.execute(() -> handle(message, ctx));
        return null;
    }

    private static void handle(PacketGenerator message, MessageContext ctx) {
        accept(message, ctx.getServerHandler().player);
    }

    /**
     * 1.12 set any block at any loaded position for any client.
     * port (security, user decision 2026-11-14): only while the sender holds the MCTE generator (GuiGenerator is
     * opened by using it and sends every block at once). Public for the server self-test.
     */
    public static boolean accept(PacketGenerator message, Player player) {
        if (!player.getMainHandItem().is(jp.ngt.mcte.MCTE.generator) && !player.getOffhandItem().is(jp.ngt.mcte.MCTE.generator)) {
            tw.com.c_trec.rtmr.network.PacketGuard.refuse("MCTE generator block (not holding the generator)", player, message.blockName);
            return false;
        }
        handleAccepted(message, player);
        return true;
    }

    private static void handleAccepted(PacketGenerator message, Player player) {
        Level world = player.level();
        // port: 1.12 Block.getBlockFromName + getStateFromMeta through the BlockSet name resolution (LegacyBlocks)
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("Block", message.blockName);
        tag.putByte("Meta", message.metadata);
        jp.ngt.ngtlib.block.BlockSet set = jp.ngt.ngtlib.block.BlockSet.readFromNBT(tag);
        boolean found = set != jp.ngt.ngtlib.block.BlockSet.AIR || message.blockName.endsWith("air");
        if (found && world.isLoaded(new BlockPos(message.x, message.y, message.z))) {
            //ここからカラカラ
            AppleLogger.logBlockChange(
                    player,
                    new BlockPos(message.x, message.y, message.z),
                    set.toBlockState(),
                    "MCTE_GEN"
            );
            //終わりンゴンゴンゴ
            world.setBlock(new BlockPos(message.x, message.y, message.z), set.toBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
}