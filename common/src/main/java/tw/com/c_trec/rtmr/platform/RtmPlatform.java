package tw.com.c_trec.rtmr.platform;

import dev.architectury.injectables.annotations.ExpectPlatform;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;

import java.util.Collection;

/**
 * Loader services that neither Minecraft nor the Architectury API provide. Implemented per loader
 * ({@code jp.ngt.rtm.platform.<loader>.RtmPlatformImpl}).
 */
public final class RtmPlatform {
    private RtmPlatform() {
    }

    /**
     * An entity type the way the 1.20.4 port built it (Fabric: FabricEntityTypeBuilder): MISC category,
     * {@code dimensions}, tracking range in blocks (rounded up to chunks), update interval, and
     * {@code forceVelocityUpdates} (null = vanilla's choice).
     */
    @ExpectPlatform
    public static <T extends Entity> net.minecraft.world.entity.EntityType<T> entityType(net.minecraft.world.entity.EntityType.EntityFactory<T> factory,
            net.minecraft.world.entity.EntityDimensions dimensions, int trackRangeBlocks, int updateInterval, Boolean forceVelocityUpdates, boolean summonable) {
        throw new AssertionError();
    }

    /** the game instance: the client (Minecraft) or the dedicated server (Fabric: FabricLoader#getGameInstance) */
    @ExpectPlatform
    public static Object gameInstance() {
        throw new AssertionError();
    }

    /**
     * the files the mod was loaded from (the jar; dev: the class / resource directories). A mod inside another jar has none:
     * Fabric throws an UnsupportedOperationException, Forge returns a path that is not on the default file system.
     */
    @ExpectPlatform
    public static java.util.List<java.nio.file.Path> modOriginPaths() {
        throw new AssertionError();
    }

    /** registers at once (Fabric: Registry#register; Forge: the registry's ForgeRegistry, if it has one) */
    @ExpectPlatform
    public static <T> void register(net.minecraft.core.Registry<T> registry, net.minecraft.resources.ResourceLocation id, T entry) {
        throw new AssertionError();
    }

    /** the players whose clients track the entity (Fabric PlayerLookup.tracking) */
    @ExpectPlatform
    public static Collection<ServerPlayer> trackingPlayers(Entity entity) {
        throw new AssertionError();
    }

    /** a dynamic land path node type of the block for mob path finding; null from the provider = vanilla's own */
    @ExpectPlatform
    public static void registerDynamicPathNodeType(Block block, DynamicPathNodeType provider) {
        throw new AssertionError();
    }

    /**
     * the loader's own free-form data of an entity, saved under "ForgeData" (Forge: Entity#getPersistentData, the 1.20
     * form of 1.12 Entity#getEntityData); null where the loader has none (Fabric: EntityForgeDataMixin keeps it)
     */
    @ExpectPlatform
    public static net.minecraft.nbt.CompoundTag loaderEntityData(Entity entity) {
        throw new AssertionError();
    }

    /**
     * the loader's own free-form data of a block entity, saved under "ForgeData" (Forge: BlockEntity#getPersistentData,
     * the 1.20 form of 1.12 TileEntity#getTileData); null where the loader has none (Fabric: BlockEntityForgeDataMixin
     * keeps it)
     */
    @ExpectPlatform
    public static net.minecraft.nbt.CompoundTag loaderBlockEntityData(net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        throw new AssertionError();
    }

    @FunctionalInterface
    public interface DynamicPathNodeType {
        BlockPathTypes getPathNodeType(BlockState state, BlockGetter world, BlockPos pos, boolean neighbor);
    }
}
