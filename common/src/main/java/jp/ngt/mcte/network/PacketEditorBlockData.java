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
import jp.ngt.mcte.editor.EntityEditor;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

/**
 * Editorのブロックデータのやりとり専用
 */
public class PacketEditorBlockData implements IMessage, IMessageHandler<PacketEditorBlockData, IMessage> {
    public CompoundTag nbtData;

    public PacketEditorBlockData() {
    }

    public PacketEditorBlockData(EntityEditor entity, CompoundTag nbt) {
        this.nbtData = nbt;
        this.nbtData.putInt("EntityId", entity.getId());
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeTag(buffer, this.nbtData);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.nbtData = ByteBufUtils.readTag(buffer);
    }

    /**
     * port (security, user decision 2026-11-14): only into the sender's own editor (1.12 loaded the blocks into any
     * player's editor, ready to be pasted there). Public for the server self-test.
     */
    public boolean onGetPacket(net.minecraft.world.entity.player.Player sender) {
        int id = this.nbtData.getInt("EntityId");
        Entity entity = sender.level().getEntity(id);
        jp.ngt.mcte.editor.Editor own = jp.ngt.mcte.editor.EditorManager.INSTANCE.getEditor(sender);
        if (entity instanceof EntityEditor && own != null && own.getEntity() == entity) {
            ((EntityEditor) entity).importBlocksFromNBT(this.nbtData);
            return true;
        }
        tw.com.c_trec.rtmr.network.PacketGuard.refuse("MCTE block data (not the sender's editor)", sender, entity);
        return false;
    }

    @Override
    public IMessage onMessage(PacketEditorBlockData message, MessageContext ctx) {
        // port: on the server thread (1.12: network thread)
        net.minecraft.world.entity.player.Player sender = ctx.getServerHandler().player;
        ctx.getServerHandler().player.server.execute(() -> message.onGetPacket(sender));
        return null;
    }
}