package tw.com.c_trec.rtmr.ngtlib.world;

import jp.ngt.ngtlib.world.NGTWorld;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.mcte.mixin.LevelRandomAccessor;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * the client {@code Level} of the block entities inside an {@link NGTWorld} (miniature blocks and items, NGTO
 * models, the MCTE editor preview, moving machines). In 1.12 their {@code getWorld()} was the NGTWorld itself, so the
 * renderers read the fake world: the rail brightness (RailPartsRendererBase, 1.12 isBlockLoaded + getCombinedLight),
 * the signal base block (getLightBrightness), the connections of line poles (getBlockState) ... Without it they read
 * the real client level at the structure-local coordinates (near the world origin): rails in a miniature drawn black
 * (chunk not loaded there), poles connected to whatever stands at the origin.
 * <p>
 * Created without a constructor (Unsafe#allocateInstance, as MiniatureServerLevel; a ClientLevel needs a connection
 * and a level renderer): blocks, block entities, light and sky of the fake world; time, dimension, registries and the
 * light engine of the real level; sounds, particles, events, entities: none. Read only for the renderers (writes go
 * into the NGTObject, as 1.12 NGTWorld#setBlockState). A call that is not covered fails inside the renderer, which
 * NGTObjectRenderer catches per block entity class.
 */
@Environment(EnvType.CLIENT)
public final class FakeWorldClientLevel extends ClientLevel implements FakeWorldLevel {
    private NGTWorld fake;
    private ClientLevel real;

    private static final sun.misc.Unsafe UNSAFE;
    private static boolean createFailed;

    static {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (sun.misc.Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private FakeWorldClientLevel() {
        super(null, null, null, null, 0, 0, null, null, false, 0L); // never called
    }

    /** the view of {@code fake}; null when its wrapped world is not a client level or the view cannot be made */
    public static Level create(NGTWorld fake) {
        if (!(fake.world instanceof ClientLevel real)) {
            return null;
        }
        try {
            FakeWorldClientLevel level = (FakeWorldClientLevel) UNSAFE.allocateInstance(FakeWorldClientLevel.class);
            level.fake = fake;
            level.real = real;
            ((LevelRandomAccessor) (Object) level).mcte$setRandom(RandomSource.create());
            ((LevelRandomAccessor) (Object) level).mcte$setClientSide(true);
            return level;
        } catch (InstantiationException | ClassCastException e) {
            if (!createFailed) {
                createFailed = true;
                RTMCore.LOGGER.error("[RTM] the client level view of a fake world could not be made (reported once); its block entities read the real level", e);
            }
            return null;
        }
    }

    @Override
    public NGTWorld getFakeWorld() {
        return this.fake;
    }

    // ---------------------------------------------------------------- blocks / block entities (the fake world)

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return this.fake.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return this.fake.getFluidState(pos);
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return this.fake.getBlockEntity(pos);
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags) {
        return this.fake.setBlock(pos, state, flags, 512);
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags, int recursionLeft) {
        return this.fake.setBlock(pos, state, flags, recursionLeft);
    }

    @Override
    public void setBlockEntity(BlockEntity tile) {
    }

    @Override
    public void removeBlockEntity(BlockPos pos) {
    }

    @Override
    public void blockEntityChanged(BlockPos pos) {
    }

    /** 1.12 NGTWorld#isBlockLoaded */
    @Override
    public boolean isLoaded(BlockPos pos) {
        return this.isFakeBlockLoaded(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public boolean hasChunk(int x, int z) {
        return true;
    }

    @Override
    public int getMinBuildHeight() {
        return this.fake.getMinBuildHeight();
    }

    @Override
    public int getHeight() {
        return this.fake.getHeight();
    }

    // ---------------------------------------------------------------- light (1.12 NGTWorld rules)

    /** 1.12 getLightFromNeighborsFor: what getCombinedLight / LevelRenderer#getLightColor read */
    @Override
    public int getBrightness(LightLayer type, BlockPos pos) {
        return this.fake.getBrightness(type, pos);
    }

    @Override
    public int getRawBrightness(BlockPos pos, int amount) {
        return this.fake.getRawBrightness(pos, amount);
    }

    /** 1.12 getLightFromNeighbors (NGTWorld: the light of the stored block / world position, no sky subtraction) */
    @Override
    public int getMaxLocalRawBrightness(BlockPos pos) {
        return this.fake.getRawBrightness(pos, 0);
    }

    @Override
    public int getMaxLocalRawBrightness(BlockPos pos, int amount) {
        return this.fake.getRawBrightness(pos, 0);
    }

    @Override
    public boolean canSeeSky(BlockPos pos) {
        return this.fake.canSeeSky(pos);
    }

    @Override
    public int getSkyDarken() {
        return this.real.getSkyDarken();
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return this.real.getLightEngine();
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return this.real.getShade(direction, shade);
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return this.fake.getBlockTint(pos, resolver);
    }

    @Override
    public BiomeManager getBiomeManager() {
        return this.fake.getBiomeManager();
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return this.fake.getUncachedNoiseBiome(x, y, z);
    }

    // ---------------------------------------------------------------- the real level

    @Override
    public long getGameTime() {
        return this.real.getGameTime();
    }

    @Override
    public long getDayTime() {
        return this.real.getDayTime();
    }

    @Override
    public RegistryAccess registryAccess() {
        return this.real.registryAccess();
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return this.real.enabledFeatures();
    }

    @Override
    public WorldBorder getWorldBorder() {
        return this.real.getWorldBorder();
    }

    @Override
    public DimensionType dimensionType() {
        return this.real.dimensionType();
    }

    @Override
    public ResourceKey<DimensionType> dimensionTypeId() {
        return this.real.dimensionTypeId();
    }

    @Override
    public Holder<DimensionType> dimensionTypeRegistration() {
        return this.real.dimensionTypeRegistration();
    }

    @Override
    public ResourceKey<Level> dimension() {
        return this.real.dimension();
    }

    @Override
    public ClientLevel.ClientLevelData getLevelData() {
        return this.real.getLevelData();
    }

    @Override
    public ProfilerFiller getProfiler() {
        return this.real.getProfiler();
    }

    // ---------------------------------------------------------------- no entities, sounds, particles, events

    @Override
    public List<Entity> getEntities(Entity entity, AABB area, Predicate<? super Entity> predicate) {
        return Collections.emptyList();
    }

    @Override
    public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> test, AABB area, Predicate<? super T> predicate) {
        return Collections.emptyList();
    }

    @Override
    public Entity getEntity(int id) {
        return null;
    }

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
    }

    @Override
    public void setBlocksDirty(BlockPos pos, BlockState oldState, BlockState newState) {
    }

    @Override
    public void playSeededSound(Player player, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed) {
    }

    @Override
    public void playSeededSound(Player player, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed) {
    }

    @Override
    public void playLocalSound(double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean distanceDelay) {
    }

    @Override
    public void addParticle(ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
    }

    @Override
    public void addParticle(ParticleOptions particle, boolean force, double x, double y, double z, double dx, double dy, double dz) {
    }

    @Override
    public void addAlwaysVisibleParticle(ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
    }

    @Override
    public void addAlwaysVisibleParticle(ParticleOptions particle, boolean force, double x, double y, double z, double dx, double dy, double dz) {
    }

    @Override
    public void levelEvent(Player player, int type, BlockPos pos, int data) {
    }

    @Override
    public void globalLevelEvent(int type, BlockPos pos, int data) {
    }

    @Override
    public void gameEvent(GameEvent event, Vec3 pos, GameEvent.Context context) {
    }

    @Override
    public void destroyBlockProgress(int id, BlockPos pos, int progress) {
    }

    @Override
    public String toString() {
        return "FakeWorldClientLevel[" + this.fake.blockObject.xSize + "x" + this.fake.blockObject.ySize + "x" + this.fake.blockObject.zSize
                + " at " + this.fake.posX + ", " + this.fake.posY + ", " + this.fake.posZ + "]";
    }
}
