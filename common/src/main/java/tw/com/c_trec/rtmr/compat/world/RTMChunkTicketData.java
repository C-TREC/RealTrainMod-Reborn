package tw.com.c_trec.rtmr.compat.world;

import jp.ngt.rtm.RTMCore;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Forge 1.12 ForgeChunkManager#saveWorld / #loadWorld for the RTM tickets, one file per level
 * ({@code data/rtm_chunk_tickets.dat}).
 * <ul>
 * <li>Saved per ticket (as Forge): type, chunk list depth, mod data; an ENTITY ticket also the bound entity's UUID and
 * the chunk it is in. The forced chunk list is not saved (Forge did not either): the loaders force their chunks again
 * in the callback.</li>
 * <li>Load (first tick of the level): an ENTITY ticket loads the entity's chunk (a placeholder ticket, Forge
 * loaded that chunk) and waits until the entity is loaded (1.20 loads entities asynchronously); a NORMAL ticket waits
 * for the first tick of the level. Then, at the start of a level tick (before entities / block entities tick, as Forge
 * ran the callback before the world ticked), the RTM callback gets them: OrderedLoadingCallback picks the tickets to
 * keep, LoadingCallback gives them to their loaders, which force their chunks again.</li>
 * <li>Dropped, as in Forge: an ENTITY ticket whose entity is not in its chunk once that chunk's entities are loaded
 * (or not found within {@link #ENTITY_WAIT_TICKS}); a ticket the ordered callback does not keep; a kept ticket that no
 * loader took (Forge kept those without chunks until the next restart).</li>
 * </ul>
 * Port: the placeholder tickets are added at the first level tick, not when the level loads: a dedicated server
 * prepares the spawn area after the level loads and waits until exactly 441 chunks are ticking
 * (MinecraftServer#prepareLevels); placeholder chunks that tick then push the count past 441 and the server never
 * finishes starting. Forge's own forced chunks are reinstated after that wait as well.
 */
public final class RTMChunkTicketData extends SavedData {
    private static final String NAME = "rtm_chunk_tickets";
    private static final int ENTITY_WAIT_TICKS = 1200;

    /** a saved ticket waiting for its owner */
    private static final class Pending {
        final ForgeChunkManager.Type type;
        final int depth;
        final CompoundTag modData;
        final UUID entity;
        final ChunkPos entityChunk;
        final long placeholderId;
        int age;

        Pending(CompoundTag tag) {
            this.type = "ENTITY".equals(tag.getString("Type")) ? ForgeChunkManager.Type.ENTITY : ForgeChunkManager.Type.NORMAL;
            this.depth = tag.getInt("ChunkListDepth");
            this.modData = tag.getCompound("ModData").copy();
            if (this.type == ForgeChunkManager.Type.ENTITY && tag.hasUUID("Entity")) {
                this.entity = tag.getUUID("Entity");
                this.entityChunk = new ChunkPos(tag.getInt("ChunkX"), tag.getInt("ChunkZ"));
            } else {
                this.entity = null;
                this.entityChunk = null;
            }
            this.placeholderId = ForgeChunkManager.nextId();
        }

        CompoundTag write() {
            return writeTag(this.type, this.depth, this.modData, this.entity, this.entityChunk);
        }
    }

    private final ServerLevel level;
    private final List<Pending> pending = new ArrayList<>();
    private boolean firstTick = true;

    private RTMChunkTicketData(ServerLevel level) {
        this.level = level;
    }

    static void register() {
        LifecycleEvent.SERVER_LEVEL_LOAD.register(level -> {
            RTMChunkTicketData data = get(level);
            if (!data.pending.isEmpty()) {
                RTMCore.LOGGER.info("[RTM] {} saved chunk loader ticket(s) in {}", data.pending.size(), level.dimension().location());
            }
            // the placeholders are added at the first level tick (see the class comment)
        });
        TickEvent.SERVER_LEVEL_PRE.register(level -> {
            ForgeChunkManager.keepLevelAwake(level);
            RTMChunkTicketData data = tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory.get(level.getDataStorage(), factory(level), NAME);
            if (data != null) {
                data.tick();
            }
        });
        LifecycleEvent.SERVER_LEVEL_UNLOAD.register(level -> ForgeChunkManager.onLevelUnload(level));
    }

    private static tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory<RTMChunkTicketData> factory(ServerLevel level) {
        return new tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory<>(() -> new RTMChunkTicketData(level), nbt -> {
            RTMChunkTicketData data = new RTMChunkTicketData(level);
            ListTag list = nbt.getList("Tickets", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); ++i) {
                data.pending.add(new Pending(list.getCompound(i)));
            }
            return data;
        }, null);
    }

    private static RTMChunkTicketData get(ServerLevel level) {
        return tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory.computeIfAbsent(level.getDataStorage(), factory(level), NAME);
    }

    private void tick() {
        if (this.pending.isEmpty()) {
            return;
        }
        if (this.firstTick) {
            for (Pending p : this.pending) {
                if (p.entityChunk != null) {
                    ForgeChunkManager.addPlaceholder(this.level, p.placeholderId, p.entityChunk);
                }
            }
        }
        List<ForgeChunkManager.Ticket> loaded = new ArrayList<>();
        for (Iterator<Pending> it = this.pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.type == ForgeChunkManager.Type.ENTITY) {
                if (p.entity == null) {
                    it.remove();
                    continue;
                }
                Entity entity = this.level.getEntity(p.entity);
                if (entity == null) {
                    ++p.age;
                    if (this.level.areEntitiesLoaded(p.entityChunk.toLong()) || p.age > ENTITY_WAIT_TICKS) {
                        // Forge: "Failed to load persistent chunkloading entity"
                        RTMCore.LOGGER.warn("[RTM] chunk loader entity {} not found in chunk {}, its ticket is dropped", p.entity, p.entityChunk);
                        ForgeChunkManager.removePlaceholder(this.level, p.placeholderId, p.entityChunk);
                        it.remove();
                    }
                    continue;
                }
                ForgeChunkManager.Ticket ticket = this.restore(p);
                ticket.bindEntity(entity);
                loaded.add(ticket);
                it.remove();
            } else if (this.firstTick) {
                loaded.add(this.restore(p));
                it.remove();
            }
        }
        this.firstTick = false;
        if (!loaded.isEmpty()) {
            this.callback(loaded);
        }
        // the loaders forced their own chunks in the callback: the chunks loaded for the search are not needed any more
        for (Pending p : this.restoredFrom) {
            if (p.entityChunk != null) {
                ForgeChunkManager.removePlaceholder(this.level, p.placeholderId, p.entityChunk);
            }
        }
        this.restoredFrom.clear();
    }

    private final List<Pending> restoredFrom = new ArrayList<>();

    private ForgeChunkManager.Ticket restore(Pending p) {
        ForgeChunkManager.Ticket ticket = ForgeChunkManager.requestTicket(this.level, p.type);
        ticket.setChunkListDepth(p.depth);
        ticket.getModData().merge(p.modData);
        this.restoredFrom.add(p);
        return ticket;
    }

    private void callback(List<ForgeChunkManager.Ticket> tickets) {
        ForgeChunkManager.LoadingCallback cb = ForgeChunkManager.getCallback();
        List<ForgeChunkManager.Ticket> kept = cb == null ? List.of() : cb.ticketsLoaded(new ArrayList<>(tickets), this.level, ForgeChunkManager.getMaxChunkDepthFor("rtm"));
        for (ForgeChunkManager.Ticket ticket : tickets) {
            if (!kept.contains(ticket)) {
                ForgeChunkManager.releaseTicket(ticket);
            }
        }
        if (!kept.isEmpty()) {
            cb.ticketsLoaded(new ArrayList<>(kept), this.level);
        }
        int taken = 0;
        for (ForgeChunkManager.Ticket ticket : kept) {
            if (ticket.getChunkList().isEmpty() && ForgeChunkManager.getTickets(this.level).contains(ticket)) {
                // no loader took it (tile entity gone / not a chunk loader any more): do not keep an ownerless ticket
                ForgeChunkManager.releaseTicket(ticket);
            } else {
                ++taken;
            }
        }
        RTMCore.LOGGER.info("[RTM] chunk loader tickets restored in {}: {} loaded, {} given back to their loaders", this.level.dimension().location(), tickets.size(), taken);
    }

    @Override
    public boolean isDirty() {
        // the live tickets change all the time (trains move); always written with the level
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag nbt) {
        ListTag list = new ListTag();
        for (ForgeChunkManager.Ticket ticket : ForgeChunkManager.getTickets(this.level)) {
            if (ticket.ticketType == ForgeChunkManager.Type.ENTITY) {
                Entity entity = ticket.getEntity();
                // only with an entity that is saved too: the others (bogies, 1.12 writeToNBTOptional false) are never found
                //  again, Forge dropped their tickets on load ("Failed to load persistent chunkloading entity")
                if (entity == null || !entity.shouldBeSaved()) {
                    continue;
                }
                list.add(writeTag(ticket.ticketType, ticket.getChunkListDepth(), ticket.getModData(), entity.getUUID(), entity.chunkPosition()));
            } else {
                list.add(writeTag(ticket.ticketType, ticket.getChunkListDepth(), ticket.getModData(), null, null));
            }
        }
        // still waiting for their owner (a save during startup must not lose them)
        for (Pending p : this.pending) {
            list.add(p.write());
        }
        nbt.put("Tickets", list);
        return nbt;
    }

    private static CompoundTag writeTag(ForgeChunkManager.Type type, int depth, CompoundTag modData, UUID entity, ChunkPos chunk) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Type", type.name());
        tag.putInt("ChunkListDepth", depth);
        tag.put("ModData", modData.copy());
        if (entity != null) {
            tag.putUUID("Entity", entity);
            tag.putInt("ChunkX", chunk.x);
            tag.putInt("ChunkZ", chunk.z);
        }
        return tag;
    }
}
