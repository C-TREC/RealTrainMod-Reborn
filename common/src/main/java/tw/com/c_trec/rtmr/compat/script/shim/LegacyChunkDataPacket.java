package tw.com.c_trec.rtmr.compat.script.shim;

import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 1.12 SPacketChunkData / 1.7.10 S21PacketChunkData built by pack scripts (to resend a chunk after changing its
 * biomes); NetHandlerPlayServer#sendPacket sends it as the 1.20 chunk packet
 */
public final class LegacyChunkDataPacket {
    public final LevelChunk chunk;

    public LegacyChunkDataPacket(LevelChunk chunk, int changedSectionFilter) {
        this.chunk = chunk;
    }

    public LegacyChunkDataPacket(LevelChunk chunk, boolean full, int changedSectionFilter) {
        this.chunk = chunk;
    }

    public ClientboundLevelChunkWithLightPacket toPacket() {
        return new ClientboundLevelChunkWithLightPacket(this.chunk, this.chunk.getLevel().getLightEngine(), null, null);
    }
}
