package tw.com.c_trec.rtmr.platform.fabric;

import com.mojang.authlib.GameProfile;
import tw.com.c_trec.rtmr.platform.RtmPlatform;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.fabricmc.fabric.api.registry.LandPathNodeTypesRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Block;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Fabric implementation of {@link RtmPlatform} (the Fabric API calls the 1.20.4 port made directly) */
public final class RtmPlatformImpl {
    private RtmPlatformImpl() {
    }

    public static ServerPlayer fakePlayer(ServerLevel level) {
        return FakePlayer.get(level);
    }

    public static ServerPlayer fakePlayer(ServerLevel level, GameProfile profile) {
        return FakePlayer.get(level, profile);
    }

    public static ServerGamePacketListenerImpl fakeConnection(ServerPlayer player) {
        return new net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler(player);
    }

    public static <T extends Entity> EntityType<T> entityType(EntityType.EntityFactory<T> factory, EntityDimensions dimensions,
            int trackRangeBlocks, int updateInterval, Boolean forceVelocityUpdates, boolean summonable) {
        FabricEntityTypeBuilder<T> b = FabricEntityTypeBuilder.create(MobCategory.MISC, factory)
                .dimensions(dimensions).trackRangeBlocks(trackRangeBlocks).trackedUpdateRate(updateInterval);
        if (forceVelocityUpdates != null) {
            b.forceTrackedVelocityUpdates(forceVelocityUpdates);
        }
        if (!summonable) {
            b.disableSummon();
        }
        return b.build();
    }

    public static Object gameInstance() {
        return FabricLoader.getInstance().getGameInstance();
    }

    public static List<Path> modOriginPaths() {
        List<Path> list = new ArrayList<>();
        FabricLoader.getInstance().getModContainer("rtm").ifPresent(mc -> list.addAll(mc.getOrigin().getPaths()));
        return list;
    }

    public static <T> void register(net.minecraft.core.Registry<T> registry, net.minecraft.resources.ResourceLocation id, T entry) {
        net.minecraft.core.Registry.register(registry, id, entry);
    }

    public static Collection<ServerPlayer> trackingPlayers(Entity entity) {
        return PlayerLookup.tracking(entity);
    }

    public static void registerDynamicPathNodeType(Block block, RtmPlatform.DynamicPathNodeType provider) {
        LandPathNodeTypesRegistry.registerDynamic(block, provider::getPathNodeType);
    }

    public static net.minecraft.nbt.CompoundTag loaderEntityData(Entity entity) {
        return null; // no loader storage: EntityForgeDataMixin keeps 1.12 getEntityData()
    }

    public static net.minecraft.nbt.CompoundTag loaderBlockEntityData(net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        return null; // no loader storage: BlockEntityForgeDataMixin keeps 1.12 getTileData()
    }
}
