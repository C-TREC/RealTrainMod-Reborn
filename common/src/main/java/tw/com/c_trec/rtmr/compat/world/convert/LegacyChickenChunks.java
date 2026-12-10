package tw.com.c_trec.rtmr.compat.world.convert;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;
import java.util.UUID;

/**
 * Hook {@value #HOOK} of the built-in ChickenChunks table ({@code data/rtm/rtm_legacy_mappings/chickenchunks.json}):
 * the old chunk / spot loaders (1.7.10 1.3.4, 1.12.2 2.4.2) saved their owner as the player name ({@code owner}
 * string); ChickenChunks 1.20.1 (2.10) reads a UUID ({@code owner}, int array) and the owner's name as a text
 * component ({@code owner_name}, json). The name is looked up in the server's profile cache (usercache.json), else the
 * offline-mode UUID of that name is used. A loader without an owner stays without one (as before).
 */
public final class LegacyChickenChunks {
    public static final String HOOK = "rtm:chickenchunks_owner";

    private LegacyChickenChunks() {
    }

    static void init() {
        LegacyMappings.registerHook(HOOK, ctx -> {
            if (ctx.kind != LegacyMappings.Kind.BLOCK) return true;
            if (ctx.nbt == null) ctx.nbt = new CompoundTag();
            ctx.nbt.remove("owner");
            String owner = ctx.original == null ? "" : ctx.original.getString("owner");
            if (owner.isEmpty()) return true;
            GameProfile profile = profile(ctx.level.getServer(), owner);
            ctx.nbt.putUUID("owner", profile.getId());
            ctx.nbt.putString("owner_name", Component.Serializer.toJson(Component.literal(profile.getName())));
            return true;
        });
    }

    private static GameProfile profile(MinecraftServer server, String owner) {
        try {
            UUID id = UUID.fromString(owner);
            return new GameProfile(id, owner);
        } catch (IllegalArgumentException notUuid) {
            // a player name (the 1.7.10 / 1.12.2 format)
        }
        // online mode: the player's real UUID (profile cache, else Mojang's lookup); offline mode: the UUID the server gives
        // that name (from the name as written; the cache would use the lower-case name there)
        if (server != null && server.usesAuthentication() && server.getProfileCache() != null) {
            Optional<GameProfile> cached = server.getProfileCache().get(owner);
            if (cached.isPresent() && cached.get().getId() != null) return cached.get();
        }
        return new GameProfile(UUIDUtil.createOfflinePlayerUUID(owner), owner);
    }
}
