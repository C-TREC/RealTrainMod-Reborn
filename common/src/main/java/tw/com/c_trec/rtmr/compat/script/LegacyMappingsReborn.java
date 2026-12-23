package tw.com.c_trec.rtmr.compat.script;

import tw.com.c_trec.rtmr.compat.script.LegacyClassAliases;
import tw.com.c_trec.rtmr.compat.script.LegacyMembers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.BaseCommandBlock;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import tw.com.c_trec.rtmr.compat.script.shim.LegacyBiomes;
import tw.com.c_trec.rtmr.compat.script.shim.LegacyChunkDataPacket;
import tw.com.c_trec.rtmr.compat.script.shim.LegacyMapStorage;
import tw.com.c_trec.rtmr.compat.script.shim.LegacyParticleTypes;
import tw.com.c_trec.rtmr.compat.script.shim.LegacyStructureData;
import tw.com.c_trec.rtmr.compat.script.shim.LegacyWorldProvider;
import tw.com.c_trec.rtmr.mixin.BlockEntityPositionAccessor;
import tw.com.c_trec.rtmr.mixin.ChunkMapChunksInvoker;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.field;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.method;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticField;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticMethod;

/**
 * Third tranche of legacy (1.7.10 / 1.12.2) members for pack scripts: the SRG names still unmapped in the installed
 * packs (SuperRailBuilderX / hi03 toolkit lib, NGTO Builder, NPCCars, Taiwan platform doors, TR-TIDS). 1.12 semantics
 * are kept; where 1.7.10 used the same SRG name differently it is noted.
 */
public final class LegacyMappingsReborn {
    private LegacyMappingsReborn() {
    }

    /** client levels: the block entities of the chunks around the player (set by the client mappings) */
    public static Function<Level, List<BlockEntity>> clientLoadedBlockEntities = l -> new ArrayList<>();

    private static int i(Object o) {
        return LegacyMembers.toInt32(o);
    }

    private static double d(Object o) {
        return LegacyMembers.toNumber(o);
    }

    private static float f(Object o) {
        return (float) LegacyMembers.toNumber(o);
    }

    private static boolean b(Object o) {
        return o instanceof Boolean v ? v : o instanceof Number n && n.doubleValue() != 0.0D;
    }

    public static void register() {
        aliases();
        world();
        chunks();
        biomes();
        entities();
        blocks();
        misc();
        // per-pack KaizPatchX persona (PackPersona): RTMCore.VERSION through the legacy static member table, which both
        // runtimes consult first (Nashorn: LegacyMemberLinker; sai: SaiCompat.LegacyJavaClass), with the reading script's
        // global; Java callers keep the constant
        staticField(jp.ngt.rtm.RTMCore.class, (LegacyMembers.ScriptStatic) PackPersona::version, "VERSION");
    }

    private static void aliases() {
        LegacyClassAliases.register("net.minecraft.tileentity.TileEntitySign", () -> SignBlockEntity.class);
        LegacyClassAliases.register("net.minecraft.util.text.ITextComponent", () -> Component.class);
        LegacyClassAliases.register("net.minecraft.item.ItemBlock", () -> BlockItem.class);
        LegacyClassAliases.register("net.minecraft.entity.player.PlayerCapabilities", () -> Abilities.class);
        LegacyClassAliases.register("net.minecraft.entity.player.EntityPlayerMP", () -> ServerPlayer.class);
        LegacyClassAliases.register("net.minecraft.network.NetHandlerPlayServer", () -> ServerGamePacketListenerImpl.class);
        LegacyClassAliases.register("net.minecraft.network.play.server.SPacketChunkData", () -> LegacyChunkDataPacket.class);
        LegacyClassAliases.register("net.minecraft.network.play.server.S21PacketChunkData", () -> LegacyChunkDataPacket.class);
        LegacyClassAliases.register("net.minecraft.world.chunk.Chunk", () -> LevelChunk.class);
        LegacyClassAliases.register("net.minecraft.world.gen.ChunkProviderServer", () -> ServerChunkCache.class);
        LegacyClassAliases.register("net.minecraft.world.storage.MapStorage", () -> LegacyMapStorage.class);
        LegacyClassAliases.register("net.minecraft.world.WorldSavedData", () -> SavedData.class);
        LegacyClassAliases.register("net.minecraft.world.storage.WorldSavedData", () -> SavedData.class);
        LegacyClassAliases.register("net.minecraft.world.gen.structure.MapGenStructureData", () -> LegacyStructureData.class);
        LegacyClassAliases.register("net.minecraft.world.WorldProvider", () -> LegacyWorldProvider.class);
        LegacyClassAliases.register("net.minecraft.util.EnumParticleTypes", () -> LegacyParticleTypes.class);
        LegacyClassAliases.register("net.minecraft.world.biome.Biome", () -> Biome.class);
        LegacyClassAliases.register("net.minecraft.world.biome.BiomeGenBase", () -> Biome.class);
        LegacyClassAliases.register("net.minecraft.init.Biomes", () -> Biomes.class);
    }

    // ------------------------------------------------------------------ World

    private static void world() {
        // 1.12 rayTraceBlocks(start, end, stopOnLiquid, ignoreBlockWithoutBoundingBox, returnLastUncollidableBlock)
        // (1.7.10 func_147447_a is the same method); 1.12 / 1.7.10 rayTraceBlocks(start, end, stopOnLiquid)
        method(Level.class, (w, a) -> rayTraceBlocks(w, (Vec3) a[0], (Vec3) a[1], a.length > 2 && b(a[2]),
                a.length > 3 && b(a[3]), a.length > 4 && b(a[4])), "func_147447_a", "func_72901_a");
        field(Level.class, LegacyMappingsReborn::loadedBlockEntities, null, "field_147482_g", "loadedTileEntityList");
        field(Level.class, LegacyWorldProvider::of, null, "field_73011_w", "provider");
        field(Level.class, w -> w instanceof ServerLevel s ? LegacyMapStorage.of(s) : null, null, "field_72988_C", "mapStorage");
        method(Level.class, (w, a) -> w.getChunkSource(), "func_72863_F", "getChunkProvider");
        method(Level.class, (w, a) -> w.getChunk(i(a[0]), i(a[1])), "func_72964_e", "getChunkFromChunkCoords");
        // 1.7.10 isBlockIndirectlyGettingPowered(x, y, z): boolean
        method(Level.class, (w, a) -> w.hasNeighborSignal(new BlockPos(i(a[0]), i(a[1]), i(a[2]))), "func_72864_z");
        // 1.12 spawnParticle(EnumParticleTypes, [ignoreRange,] x, y, z, vx, vy, vz, int... args)
        method(Level.class, (w, a) -> {
            int o = a.length > 1 && a[1] instanceof Boolean ? 2 : 1;
            if (a[0] instanceof LegacyParticleTypes t && a.length >= o + 6) {
                t.spawn(w, d(a[o]), d(a[o + 1]), d(a[o + 2]), d(a[o + 3]), d(a[o + 4]), d(a[o + 5]));
            }
            return null;
        }, "func_175688_a", "func_175682_a", "spawnParticle");
        // 1.7.10 spawnParticle(String name, x, y, z, vx, vy, vz)
        method(Level.class, (w, a) -> {
            LegacyParticleTypes t = LegacyParticleTypes.getByName(String.valueOf(a[0]));
            if (t != null) t.spawn(w, d(a[1]), d(a[2]), d(a[3]), d(a[4]), d(a[5]), d(a[6]));
            return null;
        }, "func_72869_a");
    }

    /**
     * 1.12 World#rayTraceBlocks: blocks are hit on their outline (selection) box; with ignoreBlockWithoutBoundingBox,
     * blocks without a collision box are passed through; liquid sources stop it only with stopOnLiquid; at most 200
     * block steps as in 1.12. Nothing hit: null, or with returnLastUncollidableBlock a MISS result at the last block
     * passed through.
     */
    public static BlockHitResult rayTraceBlocks(Level w, Vec3 start, Vec3 end, boolean stopOnLiquid,
                                                boolean ignoreBlockWithoutBoundingBox, boolean returnLastUncollidableBlock) {
        if (start == null || end == null || Double.isNaN(start.x + start.y + start.z + end.x + end.y + end.z)) {
            return null;
        }
        BlockPos[] last = {null};
        int[] steps = {0};
        BlockHitResult hit = BlockGetter.traverseBlocks(start, end, w, (level, pos) -> {
            if (steps[0]++ > 200) return BlockHitResult.miss(end, Direction.UP, pos); // 1.12 gave up here
            BlockState state = level.getBlockState(pos);
            BlockHitResult r = null;
            if (!(ignoreBlockWithoutBoundingBox && state.getCollisionShape(level, pos).isEmpty())) {
                VoxelShape shape = state.getShape(level, pos);
                if (!shape.isEmpty()) r = shape.clip(start, end, pos);
            }
            if (stopOnLiquid) {
                FluidState fluid = state.getFluidState();
                if (fluid.isSource()) {
                    BlockHitResult fr = fluid.getShape(level, pos).clip(start, end, pos);
                    if (fr != null && (r == null || start.distanceToSqr(fr.getLocation()) < start.distanceToSqr(r.getLocation()))) {
                        r = fr;
                    }
                }
            }
            if (r == null) last[0] = pos.immutable();
            return r;
        }, level -> null);
        if (hit != null && hit.getType() != BlockHitResult.Type.MISS) return hit;
        if (!returnLastUncollidableBlock || last[0] == null) return null;
        Optional<Vec3> at = new AABB(last[0]).clip(start, end);
        return BlockHitResult.miss(at.orElse(end), Direction.getNearest(end.x - start.x, end.y - start.y, end.z - start.z).getOpposite(), last[0]);
    }

    /** 1.12 World#loadedTileEntityList: the block entities of the loaded chunks (a new list on each read) */
    public static List<BlockEntity> loadedBlockEntities(Level w) {
        if (!(w instanceof ServerLevel s)) return clientLoadedBlockEntities.apply(w);
        List<BlockEntity> list = new ArrayList<>();
        for (ChunkHolder holder : ((ChunkMapChunksInvoker) s.getChunkSource().chunkMap).rtmr$getChunks()) {
            LevelChunk chunk = holder.getFullChunk();
            if (chunk != null) list.addAll(chunk.getBlockEntities().values());
        }
        return list;
    }

    // ------------------------------------------------------------------ chunks

    private static void chunks() {
        method(ChunkSource.class, (c, a) -> c.getChunkNow(i(a[0]), i(a[1])), "func_186026_b", "getLoadedChunk");
        // 1.7.10 / 1.12 ChunkProviderServer#chunkExists: the chunk is loaded (not hasChunk: true while still loading)
        method(ChunkSource.class, (c, a) -> c.getChunkNow(i(a[0]), i(a[1])) != null, "func_73149_a", "chunkExists");
        method(ChunkSource.class, (c, a) -> c.hasChunk(i(a[0]), i(a[1])), "isChunkGeneratedAt");
        // 1.7.10 ChunkProviderServer#provideChunk / 1.12 provideChunk: loads the chunk when needed
        method(ChunkSource.class, (c, a) -> c.getChunk(i(a[0]), i(a[1]), true), "func_73154_d", "func_186025_d", "provideChunk", "loadChunk");
        // 1.12 Chunk#getTileEntityMap; 1.7.10 Chunk#chunkTileEntityMap (keyed by ChunkPosition: scripts use the values)
        method(LevelChunk.class, (c, a) -> c.getBlockEntities(), "func_177434_r", "getTileEntityMap");
        field(LevelChunk.class, LevelChunk::getBlockEntities, null, "field_150816_i", "chunkTileEntityMap");
        method(LevelChunk.class, (c, a) -> LegacyBiomes.getBiomeArray(c), "func_76605_m", "getBiomeArray");
        // 1.12 Chunk#markDirty / 1.7.10 setChunkModified
        method(LevelChunk.class, (c, a) -> {
            LegacyBiomes.markDirty(c);
            return null;
        }, "func_76630_e", "markDirty", "setChunkModified");
        // the 1.20 Level / Chunk objects also answer x / z position fields of 1.12 Chunk
        field(LevelChunk.class, c -> c.getPos().x, null, "field_76635_g", "xPosition", "x");
        field(LevelChunk.class, c -> c.getPos().z, null, "field_76647_h", "zPosition", "z");
    }

    // ------------------------------------------------------------------ biomes

    private static void biomes() {
        // 1.12 Biomes.PLAINS / ICE_PLAINS, 1.7.10 BiomeGenBase.plains / icePlains: the biome key
        for (Class<?> c : new Class<?>[]{Biomes.class, Biome.class}) {
            staticField(c, () -> Biomes.PLAINS, "field_76772_c", "PLAINS", "plains");
            staticField(c, () -> Biomes.SNOWY_PLAINS, "field_76774_n", "ICE_PLAINS", "icePlains");
            staticField(c, () -> Biomes.OCEAN, "field_76771_b", "OCEAN", "ocean");
            staticField(c, () -> Biomes.DESERT, "field_76769_d", "DESERT", "desert");
            staticField(c, () -> Biomes.FOREST, "field_76767_f", "FOREST", "forest");
            staticField(c, () -> Biomes.TAIGA, "field_76768_g", "TAIGA", "taiga");
            staticField(c, () -> Biomes.SWAMP, "field_76780_h", "SWAMPLAND", "swampland");
            staticField(c, () -> Biomes.RIVER, "field_76781_i", "RIVER", "river");
            staticField(c, () -> Biomes.BEACH, "field_76787_r", "BEACH", "beach");
        }
        // 1.12 Biome.getIdForBiome(biome) / 1.7.10 BiomeGenBase#biomeID
        staticMethod(Biome.class, a -> LegacyBiomes.idOf(a[0]), "func_185362_a", "getIdForBiome");
        field(ResourceKey.class, LegacyBiomes::idOf, null, "field_76756_M", "biomeID");
        field(Biome.class, LegacyBiomes::idOf, null, "field_76756_M", "biomeID");
    }

    // ------------------------------------------------------------------ entities

    private static void entities() {
        // 1.7.10 Entity#yOffset: 1.20 positions are at the feet (1.7.10 players were at the eyes with yOffset 1.62),
        // so the eye height scripts compute (1.62 - yOffset) comes out right with 0
        field(Entity.class, e -> 0.0F, null, "field_70129_M", "yOffset");
        // 1.12 Entity#renderDistanceWeight: 1.20 has one view scale for all entities; the per-entity value is not kept
        field(Entity.class, e -> 1.0D, (e, v) -> {
        }, "field_70155_l", "renderDistanceWeight");
        method(Entity.class, (e, a) -> a.length > 1 ? e.startRiding((Entity) a[0], b(a[1])) : e.startRiding((Entity) a[0]),
                "func_184220_m", "func_184205_a");
        field(Player.class, Player::getAbilities, null, "field_71075_bZ", "capabilities");
        field(Abilities.class, c -> c.instabuild, (c, v) -> c.instabuild = b(v), "field_75098_d", "isCreativeMode");
        field(Abilities.class, c -> c.invulnerable, (c, v) -> c.invulnerable = b(v), "field_75102_a", "disableDamage");
        field(Abilities.class, c -> c.flying, (c, v) -> c.flying = b(v), "field_75100_b", "isFlying");
        field(Abilities.class, c -> c.mayfly, (c, v) -> c.mayfly = b(v), "field_75101_c", "allowFlying");
        field(Abilities.class, c -> c.mayBuild, (c, v) -> c.mayBuild = b(v), "field_75099_e", "allowEdit");
        // 1.12 EntityPlayerMP#connection (1.7.10 playerNetServerHandler), NetHandlerPlayServer#sendPacket
        field(ServerPlayer.class, p -> p.connection, null, "field_71135_a", "connection", "playerNetServerHandler");
        method(ServerGamePacketListenerImpl.class, (h, a) -> {
            if (a[0] instanceof LegacyChunkDataPacket p) h.send(p.toPacket());
            else if (a[0] instanceof Packet<?> p) h.send(p);
            return null;
        }, "func_147359_a", "sendPacket");
        // 1.12 EntityPlayerMP / EntityPlayerSP#closeScreen
        method(Player.class, (p, a) -> {
            p.closeContainer();
            return null;
        }, "func_71053_j", "closeScreen");
    }

    // ------------------------------------------------------------------ blocks, tile entities, items

    private static void blocks() {
        // 1.12 Block#hasTileEntity() (Forge also hasTileEntity(IBlockState))
        method(Block.class, (bl, a) -> bl instanceof EntityBlock, "func_149716_u", "hasTileEntity");
        // 1.7.10 / 1.12 ITileEntityProvider (implemented by BlockContainer and the blocks that create a tile entity) =
        // 1.20 EntityBlock, so `block instanceof ITileEntityProvider` holds for the same blocks (SuperRailBuilderX
        // RTMApiCompat#hasTileEntity, mc1710 / mc1122 targets)
        LegacyClassAliases.register("net.minecraft.block.ITileEntityProvider", () -> EntityBlock.class);
        // pre-flattening blocks (Blocks.xxx: LegacyBlock, not a Block): Forge 1.12 hasTileEntity(IBlockState) /
        // 1.7.10 hasTileEntity(int meta) = whether that state's block has a block entity
        method(tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.LegacyBlock.class, (b, a) -> (a.length == 0 ? b.getDefaultState()
                : a[0] instanceof BlockState s ? s : b.getState(i(a[0]))).hasBlockEntity(), "func_149716_u", "hasTileEntity");
        // 1.12 Block#getStateFromMeta(meta) on a 1.20 block (RTM / NGT blocks: their 1.12 metadata, others the default
        // state), as LegacyBlock has it
        method(Block.class, (bl, a) -> jp.ngt.ngtlib.block.BlockUtil.getStateFromMeta(bl, i(a[0])), "func_176203_a", "getStateFromMeta");
        method(Block.class, (bl, a) -> bl.defaultBlockState(), "func_176223_P", "getDefaultState");
        // 1.12 canPlaceBlockAt(World, BlockPos) / 1.7.10 canPlaceBlockAt(World, x, y, z)
        method(Block.class, (bl, a) -> {
            Level w = (Level) a[0];
            BlockPos pos = a.length >= 4 ? new BlockPos(i(a[1]), i(a[2]), i(a[3])) : (BlockPos) a[1];
            return w.getBlockState(pos).canBeReplaced() && bl.defaultBlockState().canSurvive(w, pos);
        }, "func_176196_c", "func_149742_c", "canPlaceBlockAt");
        method(BlockEntity.class, (te, a) -> {
            te.setRemoved();
            return null;
        }, "func_145843_s", "invalidate");
        method(BlockEntity.class, (te, a) -> {
            ((BlockEntityPositionAccessor) te).rtmr$setWorldPosition(((BlockPos) a[0]).immutable());
            return null;
        }, "func_174878_a");
        // 1.12 TileEntitySign#signText: the front lines (1.12 signs had one side)
        field(SignBlockEntity.class, s -> s.getFrontText().getMessages(false), null, "field_145915_a", "signText");
        method(Component.class, (c, a) -> ownText(c), "func_150261_e", "getUnformattedComponentText");
        method(BaseCommandBlock.class, (l, a) -> {
            l.load((net.minecraft.nbt.CompoundTag) a[0]);
            return null;
        }, "func_145759_b", "readDataFromNBT");
        field(BlockItem.class, BlockItem::getBlock, null, "field_150939_a", "block", "blockInstance");
        method(BlockItem.class, (it, a) -> it.getBlock(), "func_179223_d");
        method(BlockPos.class, (p, a) -> p.relative((Direction) a[0], a.length > 1 ? i(a[1]) : 1), "func_177967_a", "func_177972_a");
        method(SavedData.class, (s, a) -> {
            s.setDirty();
            return null;
        }, "func_76185_a", "markDirty");
    }

    /** 1.12 ITextComponent#getUnformattedComponentText: this component's own text, without its siblings */
    static String ownText(Component c) {
        StringBuilder sb = new StringBuilder();
        c.getContents().visit(s -> {
            sb.append(s);
            return Optional.empty();
        });
        return sb.toString();
    }

    // ------------------------------------------------------------------ MathHelper

    private static void misc() {
        staticMethod(Mth.class, a -> Mth.sin(f(a[0])), "func_76126_a");
        staticMethod(Mth.class, a -> Mth.cos(f(a[0])), "func_76134_b");
        // wrapDegrees(double) / wrapDegrees(float) (1.7.10 wrapAngleTo180_double / _float)
        staticMethod(Mth.class, a -> Mth.wrapDegrees(d(a[0])), "func_76138_g", "func_76142_g", "wrapAngleTo180_float", "wrapAngleTo180_double");
    }
}
