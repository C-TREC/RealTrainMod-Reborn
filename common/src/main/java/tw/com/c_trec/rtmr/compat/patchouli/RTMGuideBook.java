package tw.com.c_trec.rtmr.compat.patchouli;

import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents;
import dev.architectury.platform.Platform;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * the in-game guide book {@code rtm:guide}, an optional Patchouli integration like the
 * JEI / REI plugins. Without Patchouli nothing here touches Patchouli classes: the book data
 * (data/rtm/patchouli_books, assets/rtm/patchouli_books) is never read and the crafting recipe
 * (data/rtm/recipes/guide_book.json) is skipped by its fabric:load_conditions.
 * With Patchouli: the converter / puddling furnace multiblocks are registered ({@link PatchouliHooks}) and every player
 * gets the book once, on the first join of a world (a per-world UUID list, {@link GivenData}; dying, rejoining or
 * throwing the book away does not give another one, it can be crafted: book + iron ingot).
 */
public final class RTMGuideBook {
    public static final ResourceLocation BOOK_ID = new ResourceLocation(RTMCore.MODID, "guide");
    public static final String PATCHOULI = "patchouli";

    private RTMGuideBook() {
    }

    public static boolean patchouliLoaded() {
        return Platform.isModLoaded(PATCHOULI);
    }

    /** main entrypoint (both sides) */
    public static void init() {
        if (!patchouliLoaded()) {
            return;
        }
        try {
            PatchouliHooks.registerMultiblocks();
        } catch (LinkageError | RuntimeException e) {
            // a Patchouli API change must not take RTM down with it: the book pages then lack the previews
            RTMCore.LOGGER.error("[guide] Patchouli multiblocks not registered", e);
        }
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> giveOnce(server, handler.player)));
    }

    /** gives the book if this player has never got one in this world; true if it was given now */
    public static boolean giveOnce(MinecraftServer server, ServerPlayer player) {
        if (!patchouliLoaded() || player.hasDisconnected()) {
            return false;
        }
        GivenData data = GivenData.get(server);
        if (data.contains(player.getUUID())) {
            return false;
        }
        ItemStack book;
        try {
            book = PatchouliHooks.bookStack();
        } catch (LinkageError | RuntimeException e) {
            RTMCore.LOGGER.error("[guide] could not create the guide book", e);
            return false;
        }
        if (book.isEmpty()) {
            return false;
        }
        data.add(player.getUUID());
        if (!player.getInventory().add(book)) {
            player.drop(book, false);
        }
        RTMCore.LOGGER.info("[guide] gave the RTM guide book to {}", player.getGameProfile().getName());
        return true;
    }

    public static boolean wasGiven(MinecraftServer server, UUID uuid) {
        return GivenData.get(server).contains(uuid);
    }

    /** the players that got the book, saved with the overworld (data/rtm_guide_book.dat) */
    public static final class GivenData extends SavedData {
        private static final String NAME = "rtm_guide_book";
        private final Set<UUID> players = new HashSet<>();

        static GivenData get(MinecraftServer server) {
            return tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory.computeIfAbsent(server.overworld().getDataStorage(), new tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory<>(GivenData::new, GivenData::load, null), NAME);
        }

        private static GivenData load(CompoundTag nbt) {
            GivenData data = new GivenData();
            ListTag list = nbt.getList("Players", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); ++i) {
                try {
                    data.players.add(UUID.fromString(list.getString(i)));
                } catch (IllegalArgumentException ignored) {
                    // broken entry
                }
            }
            return data;
        }

        boolean contains(UUID uuid) {
            return this.players.contains(uuid);
        }

        void add(UUID uuid) {
            if (this.players.add(uuid)) {
                this.setDirty();
            }
        }

        @Override
        public CompoundTag save(CompoundTag nbt) {
            ListTag list = new ListTag();
            for (UUID uuid : this.players) {
                list.add(StringTag.valueOf(uuid.toString()));
            }
            nbt.put("Players", list);
            return nbt;
        }
    }
}
