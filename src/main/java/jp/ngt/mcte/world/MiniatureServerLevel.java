package jp.ngt.mcte.world;

import jp.ngt.mcte.mixin.LevelRandomAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;
import net.minecraft.world.level.redstone.NeighborUpdater;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;

import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Predicate;

/**
 * port: the 1.12 MCTEWorld was a {@code World}, so vanilla blocks inside a miniature ran their 1.12 logic
 * (neighborChanged / updateTick / eventReceived / ITickable#update) against it. 1.20 block logic takes a Level and
 * scheduled ticks a ServerLevel, so this is a ServerLevel view of an {@link MCTEWorld}: created without a constructor
 * (Unsafe#allocateInstance; a ServerLevel needs a server, storage and chunk map), every call the block logic of
 * redstone / pistons / block entities makes is overridden to read and write the miniature (blocks, block entities,
 * the 1.12 MCTEWorld tick list and time) or to do nothing (sound, particles, game events, entities: none, as 1.12),
 * and registries / features / rules come from the real level. Anything else (chunks, entity storage) is not
 * initialised; {@link MCTEWorld} catches what fails there and stops simulating that miniature.
 */
public class MiniatureServerLevel extends net.minecraft.server.level.ServerLevel {
    MCTEWorld mw;
    net.minecraft.server.level.ServerLevel real;
    private NeighborUpdater updater;
    private MiniTicks<Block> blockTicks;
    private MiniTicks<Fluid> fluidTicks;

    private static final sun.misc.Unsafe UNSAFE;

    static {
        try {
            Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (sun.misc.Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private MiniatureServerLevel() {
        super(null, null, null, null, null, null, null, false, 0L, null, false, null); // never called
    }

    static MiniatureServerLevel create(MCTEWorld mw) throws InstantiationException {
        MiniatureServerLevel level = (MiniatureServerLevel) UNSAFE.allocateInstance(MiniatureServerLevel.class);
        level.mw = mw;
        level.real = (net.minecraft.server.level.ServerLevel) mw.world;
        ((LevelRandomAccessor) level).mcte$setRandom(mw.getRandom());
        // 1.20 server neighbour updates (queued, bounded); 1.12 World#notifyNeighborsOfStateChange was recursive
        level.updater = new CollectingNeighborUpdater(level, 1000000);
        level.blockTicks = new MiniTicks<>(level, false);
        level.fluidTicks = new MiniTicks<>(level, true);
        return level;
    }

    public MCTEWorld getMCTEWorld() {
        return this.mw;
    }

    // ---------------------------------------------------------------- blocks / block entities (the miniature)

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return this.mw.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return this.mw.getFluidState(pos);
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags) {
        return this.mw.setBlock(pos, state, flags, 512);
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags, int recursionLeft) {
        return this.mw.setBlock(pos, state, flags, recursionLeft);
    }

    @Override
    public boolean removeBlock(BlockPos pos, boolean isMoving) {
        return this.mw.setBlock(pos, this.getFluidState(pos).createLegacyBlock(), 3, 512);
    }

    @Override
    public boolean destroyBlock(BlockPos pos, boolean drop, Entity entity, int recursionLeft) {
        BlockState state = this.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        return this.mw.setBlock(pos, this.getFluidState(pos).createLegacyBlock(), 3, recursionLeft);
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return this.mw.getBlockEntity(pos);
    }

    @Override
    public void setBlockEntity(BlockEntity tile) {
        this.mw.setTileEntity(tile.getBlockPos().immutable(), tile);
    }

    @Override
    public void removeBlockEntity(BlockPos pos) {
        BlockEntity tile = this.mw.getBlockEntity(pos);
        if (tile != null) {
            tile.setRemoved();
        }
        this.mw.removeTileEntity(pos.immutable());
    }

    @Override
    public void blockEntityChanged(BlockPos pos) {
    }

    @Override
    public boolean isLoaded(BlockPos pos) {
        return true;
    }

    @Override
    public boolean hasChunk(int x, int z) {
        return true;
    }

    @Override
    public boolean shouldTickBlocksAt(long chunkPos) {
        return true;
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        return this.mw.getHeight(type, x, z);
    }

    @Override
    public int getMinBuildHeight() {
        return this.mw.getMinBuildHeight();
    }

    @Override
    public int getHeight() {
        return this.mw.getHeight();
    }

    @Override
    public int getBrightness(LightLayer type, BlockPos pos) {
        return this.mw.getBrightness(type, pos);
    }

    @Override
    public int getRawBrightness(BlockPos pos, int amount) {
        return this.mw.getRawBrightness(pos, amount);
    }

    @Override
    public boolean canSeeSky(BlockPos pos) {
        return this.mw.canSeeSky(pos);
    }

    @Override
    public BiomeManager getBiomeManager() {
        return this.mw.getBiomeManager();
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return this.mw.getUncachedNoiseBiome(x, y, z);
    }

    @Override
    public DifficultyInstance getCurrentDifficultyAt(BlockPos pos) {
        return this.mw.getCurrentDifficultyAt(pos);
    }

    // ---------------------------------------------------------------- neighbour updates

    @Override
    public void updateNeighborsAt(BlockPos pos, Block block) {
        this.updater.updateNeighborsAtExceptFromFacing(pos, block, null);
    }

    @Override
    public void updateNeighborsAtExceptFromFacing(BlockPos pos, Block block, Direction except) {
        this.updater.updateNeighborsAtExceptFromFacing(pos, block, except);
    }

    @Override
    public void neighborChanged(BlockPos pos, Block block, BlockPos fromPos) {
        this.updater.neighborChanged(pos, block, fromPos);
    }

    @Override
    public void neighborChanged(BlockState state, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        this.updater.neighborChanged(state, pos, block, fromPos, isMoving);
    }

    @Override
    public void neighborShapeChanged(Direction dir, BlockState state, BlockPos pos, BlockPos neighborPos, int flags, int recursionLeft) {
        this.updater.shapeUpdate(dir, state, pos, neighborPos, flags, recursionLeft);
    }

    /** 1.20 Level#updateNeighbourForOutputSignal without the chunk checks */
    @Override
    public void updateNeighbourForOutputSignal(BlockPos pos, Block block) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos p = pos.relative(dir);
            BlockState state = this.getBlockState(p);
            if (state.is(Blocks.COMPARATOR)) {
                this.neighborChanged(state, p, block, pos, false);
            } else if (state.isRedstoneConductor(this, p)) {
                p = p.relative(dir);
                state = this.getBlockState(p);
                if (state.is(Blocks.COMPARATOR)) {
                    this.neighborChanged(state, p, block, pos, false);
                }
            }
        }
    }

    @Override
    public void blockEvent(BlockPos pos, Block block, int id, int param) {
        // 1.12 MCTEWorld#addBlockEvent: run at once
        this.getBlockState(pos).triggerEvent(this, pos, id, param);
    }

    // ---------------------------------------------------------------- scheduled ticks (the 1.12 MCTEWorld list)

    @Override
    public void scheduleTick(BlockPos pos, Block block, int delay, TickPriority priority) {
        this.mw.updateBlockTick(pos, block, delay, priority.getValue());
    }

    @Override
    public void scheduleTick(BlockPos pos, Block block, int delay) {
        this.mw.updateBlockTick(pos, block, delay, 0);
    }

    @Override
    public void scheduleTick(BlockPos pos, Fluid fluid, int delay, TickPriority priority) {
        this.mw.updateFluidTick(pos, fluid, delay, priority.getValue());
    }

    @Override
    public void scheduleTick(BlockPos pos, Fluid fluid, int delay) {
        this.mw.updateFluidTick(pos, fluid, delay, 0);
    }

    @Override
    public LevelTicks<Block> getBlockTicks() {
        return this.blockTicks;
    }

    @Override
    public LevelTicks<Fluid> getFluidTicks() {
        return this.fluidTicks;
    }

    @Override
    public long getGameTime() {
        return this.mw.getTotalWorldTime();
    }

    @Override
    public long getDayTime() {
        return this.real.getDayTime();
    }

    /** LevelTicks over the MCTEWorld tick list (1.12 isBlockTickPending for both checks) */
    static class MiniTicks<T> extends LevelTicks<T> {
        private final MiniatureServerLevel level;
        private final boolean fluid;

        MiniTicks(MiniatureServerLevel level, boolean fluid) {
            super(l -> true, () -> InactiveProfiler.INSTANCE);
            this.level = level;
            this.fluid = fluid;
        }

        @Override
        public void schedule(ScheduledTick<T> tick) {
            int delay = (int) (tick.triggerTick() - this.level.real.getGameTime());
            if (this.fluid) {
                this.level.mw.updateFluidTick(tick.pos(), (Fluid) tick.type(), delay, tick.priority().getValue());
            } else {
                this.level.mw.updateBlockTick(tick.pos(), (Block) tick.type(), delay, tick.priority().getValue());
            }
        }

        @Override
        public boolean hasScheduledTick(BlockPos pos, T type) {
            return this.level.mw.isTickPending(pos, type);
        }

        @Override
        public boolean willTickThisTick(BlockPos pos, T type) {
            return this.level.mw.isTickPending(pos, type);
        }

        @Override
        public int count() {
            return 0;
        }
    }

    // ---------------------------------------------------------------- nothing outside the miniature (1.12 fake world)

    @Override
    public void sendBlockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int flags) {
    }

    @Override
    public void setBlocksDirty(BlockPos pos, BlockState oldState, BlockState newState) {
    }

    @Override
    public void onBlockStateChange(BlockPos pos, BlockState oldState, BlockState newState) {
    }

    @Override
    public void playSeededSound(Player player, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed) {
    }

    @Override
    public void playSeededSound(Player player, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed) {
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
    public <T extends ParticleOptions> int sendParticles(T particle, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        return 0;
    }

    @Override
    public List<Entity> getEntities(Entity entity, AABB area, Predicate<? super Entity> predicate) {
        return new java.util.ArrayList<>();
    }

    @Override
    public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> test, AABB area, Predicate<? super T> predicate) {
        return new java.util.ArrayList<>();
    }

    @Override
    public <T extends Entity> void getEntities(EntityTypeTest<Entity, T> test, AABB area, Predicate<? super T> predicate, List<? super T> out) {
    }

    @Override
    public <T extends Entity> void getEntities(EntityTypeTest<Entity, T> test, AABB area, Predicate<? super T> predicate, List<? super T> out, int max) {
    }

    @Override
    public <T extends Entity> List<? extends T> getEntities(EntityTypeTest<Entity, T> test, Predicate<? super T> predicate) {
        return new java.util.ArrayList<>();
    }

    @Override
    public Entity getEntity(int id) {
        return null;
    }

    @Override
    public List<ServerPlayer> players() {
        return List.of();
    }

    @Override
    public List<ServerPlayer> getPlayers(Predicate<? super ServerPlayer> predicate) {
        return new java.util.ArrayList<>();
    }

    @Override
    public boolean addFreshEntity(Entity entity) {
        return false;
    }

    // ---------------------------------------------------------------- properties of the real level

    @Override
    public RandomSource getRandom() {
        return this.mw.getRandom();
    }

    @Override
    public MinecraftServer getServer() {
        return this.real.getServer();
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
    public DamageSources damageSources() {
        return this.real.damageSources();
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
    public LevelData getLevelData() {
        return this.real.getLevelData();
    }

    @Override
    public GameRules getGameRules() {
        return this.real.getGameRules();
    }

    @Override
    public TickRateManager tickRateManager() {
        return this.real.tickRateManager();
    }

    @Override
    public RecipeManager getRecipeManager() {
        return this.real.getRecipeManager();
    }

    @Override
    public net.minecraft.server.ServerScoreboard getScoreboard() {
        return this.real.getScoreboard();
    }

    @Override
    public ProfilerFiller getProfiler() {
        return InactiveProfiler.INSTANCE;
    }

    @Override
    public boolean noSave() {
        return true;
    }

    @Override
    public String toString() {
        return "MiniatureServerLevel[" + this.mw.posX + ", " + this.mw.posY + ", " + this.mw.posZ + "]";
    }
}
