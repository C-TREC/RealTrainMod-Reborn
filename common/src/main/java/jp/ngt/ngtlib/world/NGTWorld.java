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

package jp.ngt.ngtlib.world;

import com.mojang.serialization.Dynamic;
import jp.ngt.ngtlib.block.BlockSet;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * A fake world holding an {@link NGTObject} (block structure at 0..size-1), read by the block renderer.
 * <p>
 * port: 1.12 NGTWorld extended World (fake save handler / provider / profiler). A 1.20 Level cannot be created
 * without a server or a client connection, so this is a {@link LevelAccessor} (what the block renderer, block shape
 * updates and fluids read) with the 1.12 NGTWorld behaviour: blocks from the NGTObject (air outside), the 1.12
 * light rules ({@link #getBrightness}: 15 everywhere without a world position ({@link #noWorldPos}: models and scripts), biome ocean,
 * block writes go into the NGTObject, no entities in AABB, no chunks. Calls that need a real world (light engine,
 * registries, world border, level data) use the wrapped {@link #world}.
 * <p>
 * port (limitation): entities stored in the NGTObject (1.12 loadEntity: EntityList.createEntityFromNBT(nbt, this)) are not
 *  created; 1.20 entities need a real Level. NGTOs with entities render without them (logged once per NGTObject).
 */
public class NGTWorld implements LevelAccessor, IBlockAccessNGT {
    public final Level world;
    public final NGTObject blockObject;
    /**
     * 明るさの取得に使用
     */
    public final int posX, posY, posZ;
    /**
     * 1.12 {@code posY < 0}: the fake world has no position in the real world (the 2-argument constructor passes y -1:
     * models, items, scripts), so every block is lit 15 / 15. 1.12 worlds started at y 0, so a world position never
     * had a negative y; a 1.20 world goes down to its minimum build height (-64 in the overworld), where a placed
     * miniature / moving machine (MCTEWorld / NGTWorld at the block) was taken for a model and drawn at full
     * brightness, day and night. port: "below the bottom of the world" instead of "below 0".
     */
    private final boolean noWorldPos;
    private List<BlockEntity> renderTileEntities = new ArrayList<BlockEntity>();
    private final List<Entity> loadedEntityList = new ArrayList<>();
    public boolean tileEntityLoaded;

    /**
     * TileENtityのキャッシュ(描画用とは別)
     */
    protected Map<BlockPos, BlockEntity> worldTileEntities = new HashMap<>();

    private final RandomSource random = RandomSource.create();

    public NGTWorld(Level par1, NGTObject par2) {
        this(par1, par2, 0, -1, 0, true);
    }

    public NGTWorld(Level par1, NGTObject par2, int x2, int y2, int z2) {
        this(par1, par2, x2, y2, z2, y2 < (par1 != null ? par1.getMinBuildHeight() : 0));
    }

    private NGTWorld(Level par1, NGTObject par2, int x2, int y2, int z2, boolean noWorldPos) {
        this.world = par1;
        this.blockObject = par2;
        this.posX = x2;
        this.posY = y2;
        this.posZ = z2;
        this.noWorldPos = noWorldPos;
        this.loadTileEntity();
        this.loadEntity();
    }

    private void loadTileEntity() {
        //鯖側でできない処理含むためNGTRendererに移動
        this.tileEntityLoaded = false;
    }

    private void loadEntity() {
        ListTag tagList = this.blockObject.getEntityList();
        if (tagList != null && !tagList.isEmpty()) {
            // port (limitation): see class comment
            NGTLog.debug("[NGTLib] NGTWorld: %d stored entities are not created (1.20 entities need a real Level)", tagList.size());
        }
    }

    //AnvilChunkLoader
    public static ListTag writeEntitiesToNBT(List list) {
        ListTag tagList = new ListTag();
        Iterator iterator = list.iterator();
        while (iterator.hasNext()) {
            Entity entity = (Entity) iterator.next();
            //if(entity instanceof EntityPlayer){continue;}
            CompoundTag nbt = new CompoundTag();

            try {
                if (entity.save(nbt)) {
                    tagList.add(nbt);
                }
            } catch (Exception e) {
                NGTLog.debug("An Entity type %s has thrown an exception trying to write NBT.", entity.getClass().getName());
                e.printStackTrace();
            }
        }
        return tagList;
    }

    /******************************************************************/

    public List<BlockEntity> getTileEntityList() {
        return this.renderTileEntities;
    }

    public void setTileEntityList(List<BlockEntity> list) {
        this.renderTileEntities.addAll(list);
    }

    public List<Entity> getEntityList() {
        return this.loadedEntityList;
    }

    @Override
    public BlockSet getBlockSet(int x, int y, int z) {
        return this.blockObject.getBlockSet(x, y, z);
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        BlockSet set = this.getBlockSet(pos.getX(), pos.getY(), pos.getZ());
        return set.toBlockState();
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return this.getBlockState(pos).getFluidState();
    }

    /**
     * client: makes the Level view of an NGTWorld (tw.com.c_trec.rtmr.ngtlib.world.FakeWorldClientLevel#create, set by the
     * client init so that this common class never names the client class); returns null when it cannot
     */
    public static java.util.function.Function<NGTWorld, Level> clientLevelView;
    private Level levelView;
    private boolean levelViewTried;

    /**
     * the level of the block entities created here (1.12: this world). Client: a Level view of this world (see
     * FakeWorldClientLevel; port, user decision 2026-12-01: the renderers of block entities inside a miniature / NGTO
     * read the fake world, as in 1.12); otherwise, or when the view cannot be made, the wrapped world (MCTEWorld on the
     * server: its ServerLevel view).
     */
    protected Level getTileEntityLevel() {
        if (!this.levelViewTried) {
            this.levelViewTried = true;
            if (this.world != null && this.world.isClientSide && clientLevelView != null) {
                this.levelView = clientLevelView.apply(this);
            }
        }
        return this.levelView != null ? this.levelView : this.world;
    }

    /**
     * 1.12 getTileEntity: created once per position from the stored NBT (1.12 TileEntity#readFromNBT). port: vanilla
     * block entity NBT is upgraded with the vanilla data fixer first (1.12 ids "minecraft:x" from data version 1343,
     * 1.7.10 ids "Chest" from 99); NGT/RTM tile entities read their 1.12 NBT as-is. The level of the block entity is
     * {@link #getTileEntityLevel()} (1.12: this NGTWorld, which is no Level here).
     */
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        if (this.worldTileEntities.containsKey(pos)) {
            return this.worldTileEntities.get(pos);
        }

        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        BlockSet set = this.getBlockSet(x, y, z);
        BlockState state = set.toBlockState();
        if (state.hasBlockEntity() && state.getBlock() instanceof EntityBlock) {
            BlockEntity tile = null;
            try {
                tile = ((EntityBlock) state.getBlock()).newBlockEntity(pos.immutable(), state);
                if (tile == null) {
                    return null;
                }
                Level tileLevel = this.getTileEntityLevel();
                if (tileLevel != null) {
                    tile.setLevel(tileLevel);
                }
                if (set.nbt != null) {
                    CompoundTag nbt = set.nbt.copy();
                    tile.load(tile instanceof TileEntityCustom ? nbt : fixTileEntityNBT(nbt));
                }
                if (tile instanceof TileEntityCustom) {
                    ((TileEntityCustom) tile).setPos(x, y, z, x + this.blockObject.origX, y + this.blockObject.origY, z + this.blockObject.origZ);
                }
            } catch (Exception e) {
                return null;
            }

            this.worldTileEntities.put(pos.immutable(), tile);
            return tile;
        }
        return null;
    }

    /** port: vanilla block entity NBT of 1.12 ("minecraft:x" ids, data version 1343) or 1.7.10 ("Chest", 99) to 1.20 */
    public static CompoundTag fixTileEntityNBT(CompoundTag nbt) {
        // port: NBT captured by this port (BlockSet#getBlockSet) carries its "DataVersion"
        int from = nbt.contains("DataVersion", 3) ? nbt.getInt("DataVersion") : (nbt.getString("id").contains(":") ? 1343 : 99);
        int to = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        try {
            Dynamic<Tag> d = DataFixers.getDataFixer().update(References.BLOCK_ENTITY, new Dynamic<>(NbtOps.INSTANCE, (Tag) nbt), from, to);
            return d.getValue() instanceof CompoundTag c ? c : nbt;
        } catch (RuntimeException e) {
            return nbt;
        }
    }

    @Override
    public <T extends BlockEntity> Optional<T> getBlockEntity(BlockPos pos, BlockEntityType<T> type) {
        BlockEntity tile = this.getBlockEntity(pos);
        return tile != null && tile.getType() == type ? Optional.of((T) tile) : Optional.empty();
    }

    // ---------------------------------------------------------------- light (1.12 NGTWorld)

    /** 1.12 getLightFromNeighborsFor(type, pos), what Block#getPackedLightmapCoords / AO read */
    @Override
    public int getBrightness(LightLayer type, BlockPos pos) {
        int defaultLightValue = type == LightLayer.SKY ? 15 : 0;
        BlockSet set = this.getBlockSet(pos.getX(), pos.getY(), pos.getZ());
        if (set.toBlockState().useShapeForLightOcclusion() /* port: 1.12 getUseNeighborBrightness (slabs, stairs, farmland) */) {
            int up = this.getLightValue(pos.above(), defaultLightValue, false);//this.getLightFor(type, pos.up());
            int east = this.getLightValue(pos.east(), defaultLightValue, false);//this.getLightFor(type, pos.east());
            int west = this.getLightValue(pos.west(), defaultLightValue, false);//this.getLightFor(type, pos.west());
            int south = this.getLightValue(pos.above(), defaultLightValue, false);//this.getLightFor(type, pos.south());
            int north = this.getLightValue(pos.above(), defaultLightValue, false);//this.getLightFor(type, pos.north());
            int res = up;

            if (east > up) {
                res = east;
            }

            if (west > res) {
                res = west;
            }

            if (south > res) {
                res = south;
            }

            if (north > res) {
                res = north;
            }

            return res;
        } else {
            return this.canSeeSky(pos) ? defaultLightValue : this.getLightValue(pos, defaultLightValue, false);
        }
        //return this.getLightFor(type, pos);
    }

    //旧getBlockLightValue (1.12 getLightFromNeighbors)
    @Override
    public int getRawBrightness(BlockPos pos, int amount) {
        return this.getLightValue(pos.getX(), pos.getY(), pos.getZ(), 0, false);
    }

    /** 1.12 getLightFor: the light emission of the stored block for both sky and block light */
    public int getLightFor(LightLayer type, BlockPos pos) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        if (this.blockObject.isValidPos(x, y, z)) {
            return this.blockObject.getBlockSet(x, y, z).toBlockState().getLightEmission();
        }
        return type == LightLayer.SKY ? 15 : 0;
    }

    private int getLightValue(BlockPos pos, int defaultValue, boolean blend) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        return this.getLightValue(x, y, z, defaultValue, blend);
    }

    private int getLightValue(int x, int y, int z, int defaultValue, boolean blend) {
        BlockPos pos = new BlockPos(x, y, z);
        int skyLight = this.getLightFor(LightLayer.SKY, pos);
        int blockLight = this.getLightFor(LightLayer.BLOCK, pos);

        if (blockLight < defaultValue) {
            blockLight = defaultValue;
        }

        if (this.noWorldPos) { // 1.12: this.posY < 0
            skyLight = blockLight = 15;
        } else {
            // port: 1.12 read the world light before the posY check (also for models, posY = -1); same result
            int brightness = NGTUtil.getLightValue(this.world, this.posX, this.posY, this.posZ);
            if (blockLight < brightness) {
                blockLight = brightness;
            }
        }

        return blend ? (skyLight << 20 | blockLight << 4) : (skyLight > blockLight ? skyLight : blockLight);
    }

    @Override
    public boolean canSeeSky(BlockPos pos) {
        int y0 = pos.getY() + 1;
        while (y0 < this.blockObject.ySize) {
            BlockState state = this.getBlockState(new BlockPos(pos.getX(), y0, pos.getZ()));
            if (state.getBlock() != Blocks.AIR) {
                return false;
            }
            ++y0;
        }
        return true;//this.world.canBlockSeeTheSky(this.posX, this.posY, this.posZ);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return this.world != null ? this.world.getLightEngine() : null;
    }

    /** 1.12 block model face shading (FaceBakery: down 0.5, up 1.0, north / south 0.8, west / east 0.6) */
    @Override
    public float getShade(Direction direction, boolean shade) {
        if (!shade) {
            return 1.0F;
        }
        return switch (direction) {
            case DOWN -> 0.5F;
            case UP -> 1.0F;
            case NORTH, SOUTH -> 0.8F;
            case WEST, EAST -> 0.6F;
        };
    }

    /** 1.12 getBiome: ocean everywhere */
    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        Holder<Biome> biome = this.ocean();
        return biome == null ? -1 : resolver.getColor(biome.value(), (double) pos.getX(), (double) pos.getZ());
    }

    private Holder<Biome> ocean() {
        RegistryAccess access = this.registryAccess();
        return access.registry(Registries.BIOME).flatMap(r -> r.getHolder(Biomes.OCEAN)).orElse(null);
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z) {
        return this.ocean();
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return this.ocean();
    }

    @Override
    public BiomeManager getBiomeManager() {
        return new BiomeManager(this, 0L);
    }

    // ---------------------------------------------------------------- writes (into the NGTObject)

    @Override
    public boolean setBlock(BlockPos pos, BlockState newState, int flags, int recursionLeft) {
        return this.blockObject.setBlockState(pos.getX(), pos.getY(), pos.getZ(), newState);
    }

    @Override
    public boolean removeBlock(BlockPos pos, boolean isMoving) {
        return this.setBlock(pos, Blocks.AIR.defaultBlockState(), 3, 512);
    }

    @Override
    public boolean destroyBlock(BlockPos pos, boolean dropBlock, Entity entity, int recursionLeft) {
        return this.removeBlock(pos, false);
    }

    @Override
    public boolean isStateAtPosition(BlockPos pos, Predicate<BlockState> predicate) {
        return predicate.test(this.getBlockState(pos));
    }

    @Override
    public boolean isFluidAtPosition(BlockPos pos, Predicate<FluidState> predicate) {
        return predicate.test(this.getFluidState(pos));
    }

    // ---------------------------------------------------------------- no chunks / entities / ticks (as 1.12)

    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean nonnull) {
        return null;
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        return false;
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        return 0;
    }

    @Override
    public BlockPos getHeightmapPos(Heightmap.Types type, BlockPos pos) {
        return new BlockPos(pos.getX(), this.getHeight(type, pos.getX(), pos.getZ()), pos.getZ());
    }

    @Override
    public BlockGetter getChunkForCollisions(int chunkX, int chunkZ) {
        return this;
    }

    @Override
    public List<VoxelShape> getEntityCollisions(Entity entity, AABB collisionBox) {
        return List.of();
    }

    @Override
    public List<Entity> getEntities(Entity entity, AABB area, Predicate<? super Entity> predicate) {
        return new ArrayList<>();
    }

    @Override
    public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> test, AABB area, Predicate<? super T> predicate) {
        return new ArrayList<>();
    }

    @Override
    public List<? extends Player> players() {
        return List.of();
    }

    @Override
    public long nextSubTickCount() {
        return 0L;
    }

    @Override
    public LevelTickAccess<net.minecraft.world.level.block.Block> getBlockTicks() {
        return BlackholeTickAccess.emptyLevelList();
    }

    @Override
    public LevelTickAccess<net.minecraft.world.level.material.Fluid> getFluidTicks() {
        return BlackholeTickAccess.emptyLevelList();
    }

    @Override
    public void playSound(Player player, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch) {
    }

    @Override
    public void addParticle(ParticleOptions particle, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
    }

    @Override
    public void levelEvent(Player player, int type, BlockPos pos, int data) {
    }

    @Override
    public void gameEvent(GameEvent event, Vec3 pos, GameEvent.Context context) {
    }

    // ---------------------------------------------------------------- world properties (1.12: flat creative "NGT" world)

    /** 1.12 NGTWorld#getHeight */
    @Override
    public int getHeight() {
        return 64;
    }

    @Override
    public int getMinBuildHeight() {
        return 0;
    }

    @Override
    public int getSkyDarken() {
        return 0;
    }

    @Override
    public boolean isClientSide() {
        return this.world == null || this.world.isClientSide();
    }

    @Override
    public int getSeaLevel() {
        return 63;
    }

    @Override
    public DimensionType dimensionType() {
        return this.world.dimensionType();
    }

    @Override
    public RegistryAccess registryAccess() {
        return this.world != null ? this.world.registryAccess() : RegistryAccess.EMPTY;
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return this.world != null ? this.world.enabledFeatures() : FeatureFlags.DEFAULT_FLAGS;
    }

    @Override
    public WorldBorder getWorldBorder() {
        return this.world != null ? this.world.getWorldBorder() : new WorldBorder();
    }

    @Override
    public long dayTime() {
        return this.world != null ? this.world.getDayTime() : 0L;
    }

    @Override
    public LevelData getLevelData() {
        return this.world.getLevelData();
    }

    @Override
    public DifficultyInstance getCurrentDifficultyAt(BlockPos pos) {
        return new DifficultyInstance(Difficulty.PEACEFUL, this.dayTime(), 0L, 0.0F);
    }

    @Override
    public MinecraftServer getServer() {
        return this.world != null ? this.world.getServer() : null;
    }

    @Override
    public ChunkSource getChunkSource() {
        return this.world != null ? this.world.getChunkSource() : null;
    }

    @Override
    public RandomSource getRandom() {
        return this.random;
    }
}
