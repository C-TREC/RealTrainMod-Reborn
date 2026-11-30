package tw.com.c_trec.rtmr.platform.forge;

import com.mojang.authlib.GameProfile;
import tw.com.c_trec.rtmr.platform.RtmPlatform;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Forge side of {@link RtmPlatform} (Fabric: tw.com.c_trec.rtmr.platform.fabric.RtmPlatformImpl, same results).
 */
public final class RtmPlatformImpl {
    /** RtmPlatform#registerDynamicPathNodeType, read by tw.com.c_trec.rtmr.forge.mixin.WalkNodeEvaluatorMixin */
    public static final Map<Block, RtmPlatform.DynamicPathNodeType> PATH_NODE_TYPES = new ConcurrentHashMap<>();

    private RtmPlatformImpl() {
    }

    /** Forge's "[Minecraft]" fake player has Fabric FakePlayer.get's profile (41C82C87-..., "[Minecraft]") */
    public static ServerPlayer fakePlayer(ServerLevel level) {
        return FakePlayerFactory.getMinecraft(level);
    }

    public static ServerPlayer fakePlayer(ServerLevel level, GameProfile profile) {
        return FakePlayerFactory.get(level, profile);
    }

    /** Forge's own packet-dropping handler of its fake players (FakePlayer$FakePlayerNetHandler, package-private) */
    public static ServerGamePacketListenerImpl fakeConnection(ServerPlayer player) {
        try {
            Class<?> c = Class.forName("net.minecraftforge.common.util.FakePlayer$FakePlayerNetHandler");
            var ctor = c.getDeclaredConstructor(net.minecraft.server.MinecraftServer.class, ServerPlayer.class);
            ctor.setAccessible(true);
            return (ServerGamePacketListenerImpl) ctor.newInstance(player.getServer(), player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Forge fake player connection", e);
        }
    }

    /**
     * FabricEntityTypeBuilder.create(MISC, factory) equivalent: tracking range (blocks + 15) / 16 chunks, update interval,
     * velocity updates (null: vanilla's choice), summonable unless disabled; saveable, not fire immune, spawnable far from
     * players (MISC), vanilla feature flags.
     */
    public static <T extends Entity> EntityType<T> entityType(EntityType.EntityFactory<T> factory, EntityDimensions dimensions,
            int trackRangeBlocks, int updateInterval, Boolean forceVelocityUpdates, boolean summonable) {
        int range = (trackRangeBlocks + 15) / 16;
        // vanilla's trackDeltas() is true for every type it does not list (all RTM types)
        boolean velocity = forceVelocityUpdates == null || forceVelocityUpdates;
        return new EntityType<>(factory, MobCategory.MISC, true, summonable, false, true, com.google.common.collect.ImmutableSet.of(),
                dimensions, range, updateInterval, net.minecraft.world.flag.FeatureFlags.VANILLA_SET,
                t -> velocity, t -> range, t -> updateInterval, null);
    }

    public static Object gameInstance() {
        if (FMLEnvironment.dist.isClient()) {
            return tw.com.c_trec.rtmr.forge.ClientAccess.minecraft();
        }
        return ServerLifecycleHooks.getCurrentServer();
    }

    public static List<Path> modOriginPaths() {
        List<Path> list = new ArrayList<>();
        ModList.get().getModContainerById("rtm").ifPresent(mc -> list.add(mc.getModInfo().getOwningFile().getFile().getFilePath()));
        return list;
    }

    /** Forge locks vanilla's Registry#register on the registries it wraps: those go through the ForgeRegistry */
    @SuppressWarnings("unchecked")
    public static <T> void register(net.minecraft.core.Registry<T> registry, net.minecraft.resources.ResourceLocation id, T entry) {
        net.minecraftforge.registries.ForgeRegistry<T> fr = net.minecraftforge.registries.RegistryManager.ACTIVE.getRegistry(registry.key().location());
        if (fr != null) {
            fr.register(id, entry);
        } else {
            net.minecraft.core.Registry.register(registry, id, entry);
        }
    }

    /** Fabric PlayerLookup.tracking: the players in the entity's ChunkMap.TrackedEntity#seenBy */
    public static Collection<ServerPlayer> trackingPlayers(Entity entity) {
        List<ServerPlayer> list = new ArrayList<>();
        if (!(entity.level() instanceof ServerLevel level)) return list;
        Object tracked = ((tw.com.c_trec.rtmr.mixin.ChunkMapAccessor) level.getChunkSource().chunkMap).rtm$getEntityMap().get(entity.getId());
        if (tracked != null) {
            for (ServerPlayerConnection c : ((tw.com.c_trec.rtmr.mixin.TrackedEntityAccessor) tracked).rtm$getSeenBy()) {
                list.add(c.getPlayer());
            }
        }
        return list;
    }

    public static void registerDynamicPathNodeType(Block block, RtmPlatform.DynamicPathNodeType provider) {
        PATH_NODE_TYPES.put(block, provider);
    }

    public static net.minecraft.nbt.CompoundTag loaderEntityData(Entity entity) {
        return entity.getPersistentData(); // Forge saves / loads it as "ForgeData" itself
    }

    public static net.minecraft.nbt.CompoundTag loaderBlockEntityData(net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        return blockEntity.getPersistentData(); // Forge saves / loads it as "ForgeData" itself (BlockEntity#load / saveAdditional)
    }
}
