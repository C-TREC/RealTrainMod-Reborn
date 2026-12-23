/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.network

import com.anatawa12.fixRtm.ThreadUtil
import io.netty.buffer.ByteBuf
import jp.ngt.ngtlib.io.NGTLog
import jp.ngt.ngtlib.util.PermissionManager
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils
import tw.com.c_trec.rtmr.compat.net.IMessage
import tw.com.c_trec.rtmr.compat.net.IMessageHandler
import tw.com.c_trec.rtmr.compat.net.MessageContext
import tw.com.c_trec.rtmr.network.PacketGuard
import jp.ngt.rtm.modelpack.DataFormProvider
import jp.ngt.rtm.modelpack.cfg.DataFormConfig
import jp.ngt.rtm.modelpack.cfg.DataFormValidator
import jp.ngt.rtm.modelpack.state.DataEntry
import jp.ngt.rtm.modelpack.state.DataMap
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.block.entity.BlockEntity

/**
 * KaizPatchX `PacketDataForm` (client -> server, values of the DataForm GUI).
 * Wire format as KaizPatchX: 3 ints (selector position), unsigned short count, then per value key (UTF-8) + entry NBT.
 *
 * the handler runs on the server thread (the port's handlers are called on the network thread); entities are addressed
 * with [PacketSelectResource.ENTITY_Y] instead of KaizPatchX's y < 0 (y < 0 is a valid block height on 1.20.4).
 */
class PacketDataForm() : IMessage, IMessageHandler<PacketDataForm, IMessage> {
    private var pos = IntArray(POSITION_COMPONENTS)
    private var values: Map<String, DataEntry<*>> = emptyMap()

    constructor(provider: DataFormProvider, values: Map<String, DataEntry<*>>) : this() {
        val providerPos = provider.selectorPos
        require(providerPos.size >= POSITION_COMPONENTS) { "Data form provider position is invalid" }
        pos = providerPos.copyOf(POSITION_COMPONENTS)
        this.values = LinkedHashMap(values)
    }

    override fun toBytes(buffer: ByteBuf) {
        pos.forEach { buffer.writeInt(it) }
        buffer.writeShort(values.size)
        values.forEach { (key, value) ->
            ByteBufUtils.writeUTF8String(buffer, key)
            val tag = CompoundTag()
            value.writeToNBT(tag)
            ByteBufUtils.writeTag(buffer, tag)
        }
    }

    override fun fromBytes(buffer: ByteBuf) {
        pos = IntArray(POSITION_COMPONENTS) { buffer.readInt() }
        val size = buffer.readUnsignedShort()
        if (size > DataFormConfig.MAX_FIELDS) {
            throw IllegalArgumentException("Too many data form values: $size")
        }

        val decoded = LinkedHashMap<String, DataEntry<*>>(size)
        repeat(size) {
            val key = ByteBufUtils.readUTF8String(buffer)
            val tag = ByteBufUtils.readTag(buffer)
                ?: throw IllegalArgumentException("Missing data form value")
            if (key.length > DataFormConfig.MAX_KEY_LENGTH) {
                throw IllegalArgumentException("Data form key is too long")
            }
            val value: DataEntry<*> = DataEntry.getEntry(tag.getString("Type"), "", FORM_VALUE_FLAGS)
                ?: throw IllegalArgumentException("Unknown data form value type")
            value.readFromNBT(tag)
            if (decoded.put(key, value) != null) {
                throw IllegalArgumentException("Duplicate data form key: $key")
            }
        }
        values = decoded
    }

    override fun onMessage(message: PacketDataForm, ctx: MessageContext): IMessage? {
        val player = ctx.getServerHandler().player
        ThreadUtil.runOnServerThread { message.apply(player) }
        return null
    }

    private fun apply(player: Player) {
        val provider = resolveProvider(player) ?: return
        if (!isWithinReach(player, provider)) {
            return
        }
        if (!PermissionManager.INSTANCE.hasPermission(player, provider.dataFormPermission)) {
            return
        }

        val validation = DataFormValidator.validate(provider.dataFormConfig, values)
        if (!validation.isValid) {
            NGTLog.debug("[RTM] Rejected data form update: ${validation.error}")
            return
        }

        val dataMap = provider.resourceState.dataMap
        validation.values.forEach { value ->
            dataMap.setEntry(value.key, value.entry, FORM_VALUE_FLAGS)
        }
        // KaizPatchX's DataMap marks a tile entity dirty when a synced entry is set on the server (persisted with the
        // chunk); the port's (1.12) DataMap only sends the PacketNotice, so the form does it here.
        (provider as? BlockEntity)?.setChanged()
    }

    /**
     * a block is looked up only within reach of the player (PacketGuard), so a forged position never loads or generates
     * a far chunk; the form's own 8-block check follows.
     */
    private fun resolveProvider(player: Player): DataFormProvider? {
        val target: Any? = if (pos[1] != PacketSelectResource.ENTITY_Y) {
            val blockPos = BlockPos(pos[0], pos[1], pos[2])
            if (PacketGuard.inReach(player, blockPos)) PacketGuard.tileAt(player.level(), blockPos) else null
        } else {
            player.level().getEntity(pos[0])
        }
        return target as? DataFormProvider
    }

    private fun isWithinReach(player: Player, provider: DataFormProvider): Boolean =
        when (provider) {
            is Entity -> !provider.isRemoved && player.distanceToSqr(provider) <= MAX_DISTANCE_SQ
            is BlockEntity -> provider.level === player.level() && player.distanceToSqr(
                provider.blockPos.x + 0.5,
                provider.blockPos.y + 0.5,
                provider.blockPos.z + 0.5
            ) <= MAX_DISTANCE_SQ

            else -> false
        }

    companion object {
        private const val POSITION_COMPONENTS = 3
        private const val MAX_DISTANCE_SQ = 64.0

        /** KaizPatchX: DataMap.SYNC_FLAG or DataMap.SAVE_FLAG (the port's flags are bytes) */
        private const val FORM_VALUE_FLAGS = DataMap.SYNC_FLAG.toInt() or DataMap.SAVE_FLAG.toInt()
    }
}
