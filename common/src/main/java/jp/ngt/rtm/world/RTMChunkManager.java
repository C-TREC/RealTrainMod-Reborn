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

package jp.ngt.rtm.world;

import com.anatawa12.fixRtm.rtm.world.RTMChunkManagerKt;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager.Ticket;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager.Type;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import jp.ngt.ngtlib.io.NGTLog;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/**
 * 1.12 RTMChunkManager: Forge LoadingCallback + OrderedLoadingCallback (registered in RTMCore with
 * {@link ForgeChunkManager#setForcedChunkLoadingCallback}; the tickets are saved with the level and handed back on load
 * by {@link tw.com.c_trec.rtmr.compat.world.RTMChunkTicketData}). The 1.12 PlayerOrderedLoadingCallback returned no tickets
 * (RTM has no player tickets) and is left out. The EnteringChunk handler is kept as {@link #entityEnteredChunk} but
 * nothing calls it: the RTM chunk loaders re-force on chunk change in their own update.
 */
public final class RTMChunkManager implements ForgeChunkManager.LoadingCallback {
    public static final RTMChunkManager INSTANCE = new RTMChunkManager();

    private RTMChunkManager() {
    }

    @Override
    public List<Ticket> ticketsLoaded(List<Ticket> tickets, Level world, int maxTicketCount) {
        Set<Ticket> set = new HashSet<>();
        for (Ticket ticket : tickets) {
            if (ticket.getEntity() instanceof IChunkLoader) {
                set.add(ticket);
                continue;
            }

            CompoundTag nbt = ticket.getModData();

            if (nbt.contains("TYPE")) {
                set.add(ticket);
                continue;
            }
        }
        return new LinkedList<>(set);
    }

    @Override
    public void ticketsLoaded(List<Ticket> tickets, Level world) {
        for (Ticket ticket : tickets) {
            IChunkLoader loader = null;
            if (ticket.getEntity() instanceof IChunkLoader) {
                Entity entity = ticket.getEntity();
                loader = (IChunkLoader) entity;
                NGTLog.debug("[RTM] Chunk loader found at " + entity.getX() + ", " + entity.getY() + ", " + entity.getZ());
            } else if (ticket.getModData().contains("TYPE")) {
                BlockEntity tile = getTileEntity(world, ticket);
                if (tile instanceof IChunkLoader) {
                    loader = (IChunkLoader) tile;
                    NGTLog.debug("[RTM] Chunk loader found at " + tile.getBlockPos().toString());
                }
            }

            if (loader != null) {
                loader.setChunkTicket(ticket);
                loader.forceChunkLoading();
            }
        }
    }

    /**
     * 1.12 EntityEvent.EnteringChunk handler
     */
    public void entityEnteredChunk(Entity entity, int newChunkX, int newChunkZ) {
        if (entity instanceof IChunkLoader) {
            IChunkLoader loader = (IChunkLoader) entity;
            if (loader.isChunkLoaderEnable()) {
                loader.forceChunkLoading(newChunkX, newChunkZ);
            }
        }
    }

    public void getChunksAround(Set<ChunkPos> set, int xChunk, int zChunk, int radius) {
        RTMChunkManagerKt.getChunksAround(set, xChunk, zChunk, radius);
    }

    public Ticket getNewTicket(Level world, Type type) {
        return ForgeChunkManager.requestTicket(world, type);
    }

    public static void writeData(Ticket ticket, BlockEntity tile) {
        CompoundTag nbt = ticket.getModData();
        nbt.putString("TYPE", "TileEntity");
        nbt.putInt("BlockX", tile.getBlockPos().getX());
        nbt.putInt("BlockY", tile.getBlockPos().getY());
        nbt.putInt("BlockZ", tile.getBlockPos().getZ());
    }

    public static BlockEntity getTileEntity(Level world, Ticket ticket) {
        CompoundTag nbt = ticket.getModData();
        int x = nbt.getInt("BlockX");
        int y = nbt.getInt("BlockY");
        int z = nbt.getInt("BlockZ");
        return BlockUtil.getTileEntity(world, x, y, z);
    }
}
