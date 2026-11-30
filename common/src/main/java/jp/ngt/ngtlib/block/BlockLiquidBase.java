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

package jp.ngt.ngtlib.block;

import tw.com.c_trec.rtmr.ngtlib.block.ILegacyMetaBlock;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyLiquidFluid;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMMaterial;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 1.12 BlockLiquidBase (extends Forge BlockFluidClassic).
 * <p>
 * port: Forge fluid blocks do not exist on Fabric. The block is a plain {@link Block} with the 1.12 metadata
 * (Forge {@code BlockFluidBase.LEVEL} 0..15) as the {@code meta} property, and RTM's own flow logic below (1.12
 * overrode the Forge flow completely). What the Forge base class supplied is reproduced here:
 * <ul>
 * <li>no collision, not targetable by normal ray traces (1.12 canCollideCheck(hitIfLiquid)), replaceable, no drops,
 * hardness / resistance 0, random ticks (Forge setTickRandomly: 1.12 Block#randomTick called updateTick);</li>
 * <li>rendering (Forge ModelFluid with the fluid's still / flowing textures, translucent): the block state carries a
 * {@link LegacyLiquidFluid} fluid state, drawn by the vanilla fluid renderer (Fabric FluidRenderHandler) with the
 * Forge per-block height {@code getFluidHeightForRender} (see {@link LegacyLiquidFluid#getOwnHeight}) and the Forge
 * flow vector {@link #getFlowVector}. The corner averaging is the 1.20 vanilla one (same weighting rule as Forge);</li>
 * <li>Material.LAVA fluids (BlockMeltedMetal) are in the {@code minecraft:lava} fluid tag, which gives the 1.12
 * {@code Entity#isInLava} effects (lava damage / fire, lava movement, lava fog).</li>
 * </ul>
 */
public abstract class BlockLiquidBase extends Block implements ILegacyMetaBlock {
    /** 1.12 Forge BlockFluidBase.LEVEL (= metadata) */
    public static final IntegerProperty META = BlockCustomWithMeta.META;

    protected final LegacyLiquidFluid fluid;
    protected final LegacyMaterial legacyMaterial;

    public BlockLiquidBase(LegacyLiquidFluid fluid, LegacyMaterial material, float lightLevel) {
        super(properties(material, lightLevel));
        this.fluid = fluid;
        this.legacyMaterial = material;
        fluid.setBlock(this);
        this.registerDefaultState(this.stateDefinition.any().setValue(META, 0));
    }

    private static BlockBehaviour.Properties properties(LegacyMaterial material, float lightLevel) {
        // 1.12 Block#setLightLevel(float): (int) (15 * value)
        final int light = (int) (15.0F * lightLevel);
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of()
                .mapColor(material.mapColor)
                .noCollission()
                .noOcclusion()
                .replaceable()
                .liquid()
                .pushReaction(material.pushReaction)
                .randomTicks()
                .noLootTable()
                .strength(0.0F)
                .lightLevel(state -> light);
        return p;
    }

    public LegacyMaterial getLegacyMaterial() {
        return this.legacyMaterial;
    }

    public LegacyLiquidFluid getLegacyFluid() {
        return this.fluid;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(META);
    }

    @Override
    public BlockState getStateFromMeta(int meta) {
        return this.defaultBlockState().setValue(META, meta & 15);
    }

    @Override
    public int getMetaFromState(BlockState state) {
        return state.getValue(META);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return this.fluid.getLegacyState(state.getValue(META));
    }

    /** Forge fluids rendered through the fluid model, not a block model */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    /** 1.12 canCollideCheck(state, hitIfLiquid) = hitIfLiquid: only liquid ray traces hit (via the fluid shape) */
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    /** Forge getItemDropped = AIR, quantityDropped = 0 */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return Collections.emptyList();
    }

    /** 1.12 Block#getItem: Item.getItemFromBlock(this) (the fluid has an ItemBlock, see RTMFluid) */
    public int tickRate(Level world)//water:5, lava:30(10)
    {
        return 5;
    }

    /** 1.12 updateTick (scheduled) */
    @Override
    public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        this.updateTick(world, pos, state, random);
    }

    /** 1.12 Block#randomTick (Forge setTickRandomly) called updateTick */
    @Override
    public void randomTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        this.updateTick(world, pos, state, random);
    }

    public void updateTick(Level world, BlockPos pos, BlockState state, RandomSource random) {
        if (!world.isClientSide) {
            int x = pos.getX();
            int y = pos.getY();
            int z = pos.getZ();
            int meta = BlockUtil.getMetadata(world, x, y, z);
            int prevMeta = meta;

            meta = this.setLiquid(world, x, y, z, x, y - 1, z, meta);
            if (meta == prevMeta) {
                if ((meta >= 0 && this.canFlowLiquid(world, x - 1, y - 1, z) > 0) || this.canFlowLiquid(world, x - 1, y, z) + meta > 15) {
                    meta = this.setLiquid(world, x, y, z, x - 1, y, z, meta);
                }

                if ((meta >= 0 && this.canFlowLiquid(world, x + 1, y - 1, z) > 0) || this.canFlowLiquid(world, x + 1, y, z) + meta > 15) {
                    meta = this.setLiquid(world, x, y, z, x + 1, y, z, meta);
                }

                if ((meta >= 0 && this.canFlowLiquid(world, x, y - 1, z - 1) > 0) || this.canFlowLiquid(world, x, y, z - 1) + meta > 15) {
                    meta = this.setLiquid(world, x, y, z, x, y, z - 1, meta);
                }

                if ((meta >= 0 && this.canFlowLiquid(world, x, y - 1, z + 1) > 0) || this.canFlowLiquid(world, x, y, z + 1) + meta > 15) {
                    meta = this.setLiquid(world, x, y, z, x, y, z + 1, meta);
                }
            }

            if (this == BlockUtil.getBlock(world, x, y, z)) {
                this.meltNeighborBlocks(world, x, y, z, random);
            }

            if (meta != prevMeta) {
                world.scheduleTick(pos, this, this.tickRate(world));
            }
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        if (this == BlockUtil.getBlock(world, pos)) {
            world.scheduleTick(pos, this, this.tickRate(world));
        }
        //溶岩では、水との反応の処理を行う
    }

    /**
     * @return 流し込み可能な量(0~15, -1で不可)
     */
    protected int canFlowLiquid(Level world, int x, int y, int z) {
        if (world.isEmptyBlock(new BlockPos(x, y, z))) {
            return 15;
        } else if (this == BlockUtil.getBlock(world, x, y, z)) {
            return 14 - BlockUtil.getMetadata(world, x, y, z);
        }
        return -1;
    }

    /**
     * ※BlockUpdateのスケジュール無し
     *
     * @return 処理後の自身のメタデータ(流れ切った場合は-1)
     */
    protected int setLiquid(Level world, int x, int y, int z, int targetX, int targetY, int targetZ, int myMetadata) {
        int i0 = this.canFlowLiquid(world, targetX, targetY, targetZ);
        if (i0 >= 0) {
            BlockUtil.setBlock(world, targetX, targetY, targetZ, this, this.clampMetadata(15 - i0), 2);
            world.scheduleTick(new BlockPos(targetX, targetY, targetZ), this, this.tickRate(world));

            if (myMetadata > 0) {
                --myMetadata;
                BlockUtil.setBlock(world, x, y, z, this, this.clampMetadata(myMetadata), 2);
                return myMetadata;
            } else {
                // 1.12 World#setBlockToAir: flag 3
                world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                return -1;
            }
        }
        return myMetadata;
    }

    /**
     * @param world
     * @param x
     * @param y
     * @param z
     * @param block
     * @param amount     流し込む量(1~16)
     * @param checkBlock ブロックがあるかどうかチェック
     * @return 余った量(流し切った場合は0)
     */
    public static int addLiquid(Level world, int x, int y, int z, Block block, int amount, boolean checkBlock) {
        Block block0 = BlockUtil.getBlock(world, x, y, z);
        if (!checkBlock || (block0 == Blocks.AIR || (block0 == block && block0 instanceof BlockLiquidBase))) {
            int i0 = BlockUtil.getMetadata(world, x, y, z) + amount;
            int i1 = i0 & 15;
            BlockUtil.setBlock(world, x, y, z, block, i1, 2);
            return i0 > i1 ? i0 - i1 : 0;
        }
        return amount;
    }

    /** 1.12 onBlockAdded: Forge BlockFluidBase scheduled (fluid tick rate 5), then RTM scheduled again (merged) */
    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, world, pos, oldState, isMoving);
        if (!world.isClientSide) {
            world.scheduleTick(pos, this, this.tickRate(world));
        }
    }

    protected int clampMetadata(int par1) {
        return NGTMath.clamp(par1, 0, 15);
    }

    /** 1.12 onEntityCollidedWithBlock */
    @Override
    public void entityInside(BlockState state, Level world, BlockPos pos, Entity entity) {
        this.onEntityCollidedWithBlock(world, pos, state, entity);
    }

    public void onEntityCollidedWithBlock(Level world, BlockPos pos, BlockState state, Entity entity) {
    }

    private void meltNeighborBlocks(Level world, int x, int y, int z, RandomSource random) {
        int i = random.nextInt(BlockUtil.facing.length);
        int x0 = x + BlockUtil.facing[i][0];
        int y0 = y + BlockUtil.facing[i][1];
        int z0 = z + BlockUtil.facing[i][2];
        this.meltBlock(world, x0, y0, z0);
    }

    protected void meltBlock(Level world, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        MeltMaterial material = MeltMaterial.of(state);

        if (material == MeltMaterial.SKIP) {
            return;
        } else if (material == MeltMaterial.GROUND) {
            //world.setBlock(x, y, z, RTMCore.slag, 15, 2);
            this.setFire(world, x, y, z);
        } else if (block == Blocks.BEDROCK) {
            return;
        } else if (material == MeltMaterial.ROCK_IRON_ANVIL) {
            if (state.getDestroySpeed(world, pos) < 3.5F) {
                //world.setBlock(x, y, z, RTMCore.slag, 15, 2);
                this.setFire(world, x, y, z);
            }
        } else if (material == MeltMaterial.SAND_CLAY) {
            return;
        } else if (block == Blocks.TNT) {
            // 1.12: setBlockToAir + Blocks.TNT.onBlockDestroyedByPlayer(world, pos, TNT default state): the default
            // state has EXPLODE=false, so BlockTNT#explode spawned nothing - the TNT just disappears (kept)
            world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        } else if (material == MeltMaterial.BURN) {
            this.setFire(world, x, y, z);
        } else if (material == MeltMaterial.REMOVE) {
            world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
        //dragonEgg,portal
    }

    private void setFire(Level world, int x, int y, int z) {
        for (int i = 0; i < BlockUtil.facing.length; ++i) {
            int x0 = x - BlockUtil.facing[i][0];
            int y0 = y - BlockUtil.facing[i][1];
            int z0 = z - BlockUtil.facing[i][2];
            if (BlockUtil.isAir(world, x0, y0, z0)) {
                // 1.12 setBlock(FIRE, meta i (= AGE), 2); the 1.12 fire connections were computed in getActualState,
                // 1.20 stores them in the state: Block.updateFromNeighbourShapes gives the same faces
                BlockPos p = new BlockPos(x0, y0, z0);
                BlockState fire = Blocks.FIRE.defaultBlockState().setValue(FireBlock.AGE, i);
                world.setBlock(p, Block.updateFromNeighbourShapes(fire, world, p), 2);
            }
        }
    }

    /**
     * Forge BlockFluidBase#getFlowVector (rendering flow direction; also the lava push of tagged fluids).
     * quantaPerBlock 8, densityDir -1 (Fluid default density 1000).
     */
    public Vec3 getFlowVector(BlockGetter world, BlockPos pos) {
        Vec3 vec = Vec3.ZERO;
        int decay = this.getFlowDecay(world, pos);

        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos offset = pos.relative(side);
            int otherDecay = this.getFlowDecay(world, offset);
            if (otherDecay >= QUANTA_PER_BLOCK) {
                if (!blocksMovement(world.getBlockState(offset))) {
                    otherDecay = this.getFlowDecay(world, offset.below());
                    if (otherDecay < QUANTA_PER_BLOCK) {
                        int power = otherDecay - (decay - QUANTA_PER_BLOCK);
                        vec = vec.add(side.getStepX() * power, 0, side.getStepZ() * power);
                    }
                }
            } else {
                int power = otherDecay - decay;
                vec = vec.add(side.getStepX() * power, 0, side.getStepZ() * power);
            }
        }

        if (this.hasVerticalFlow(world, pos)) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos offset = pos.relative(side);
                if (this.causesDownwardCurrent(world, offset, side) || this.causesDownwardCurrent(world, offset.above(), side)) {
                    vec = vec.normalize().add(0.0D, -6.0D, 0.0D);
                    break;
                }
            }
        }
        return vec.normalize();
    }

    private static final int QUANTA_PER_BLOCK = 8;

    /** Forge BlockFluidClassic#getQuantaValue */
    public int getQuantaValue(BlockGetter world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) {
            return 0;
        }
        if (state.getBlock() != this) {
            return -1;
        }
        return QUANTA_PER_BLOCK - state.getValue(META);
    }

    private int getFlowDecay(BlockGetter world, BlockPos pos) {
        return QUANTA_PER_BLOCK - this.getEffectiveQuanta(world, pos);
    }

    private int getEffectiveQuanta(BlockGetter world, BlockPos pos) {
        int quantaValue = this.getQuantaValue(world, pos);
        return quantaValue > 0 && quantaValue < QUANTA_PER_BLOCK && this.hasVerticalFlow(world, pos) ? QUANTA_PER_BLOCK : quantaValue;
    }

    /** densityDir -1: pos.down(densityDir) = above */
    private boolean hasVerticalFlow(BlockGetter world, BlockPos pos) {
        return world.getBlockState(pos.above()).getBlock() == this;
    }

    private boolean causesDownwardCurrent(BlockGetter world, BlockPos pos, Direction face) {
        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block == this) return false;
        if (face == Direction.UP) return true;
        if (state.is(BlockTags.ICE)) return false;
        // 1.12: !isExceptBlockForAttaching(block) && !(block instanceof BlockStairs) && face shape SOLID
        boolean flag = state.is(BlockTags.LEAVES) || state.is(BlockTags.STAIRS) || state.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock;
        return !flag && state.isFaceSturdy(world, pos, face);
    }

    private static boolean blocksMovement(BlockState state) {
        return state.blocksMotion();
    }

    /**
     * The 1.12 Material groups that {@link #meltBlock} distinguishes. Vanilla blocks that existed in 1.12: their 1.12
     * material (by the 1.12 block, {@link LegacyBlocks#blockOf}); NGT / RTM blocks: their {@link LegacyMaterial};
     * blocks that did not exist in 1.12: a guess from the 1.20 tags / properties.
     */
    enum MeltMaterial {
        /** fireproof, melted, air, lava, water */
        SKIP,
        /** GROUND */
        GROUND,
        /** ROCK, IRON, ANVIL (melted when hardness < 3.5) */
        ROCK_IRON_ANVIL,
        /** SAND, CLAY */
        SAND_CLAY,
        /** canBurn (WOOD, LEAVES, VINE, CLOTH, CARPET, TNT) and GRASS, CIRCUITS, SPONGE, PLANTS, CORAL, CACTUS, WEB, GOURD */
        BURN,
        /** FIRE, GLASS, REDSTONE_LIGHT, ICE, PACKED_ICE, SNOW, CRAFTED_SNOW, CAKE */
        REMOVE,
        /** PORTAL, DRAGON_EGG, PISTON, BARRIER, STRUCTURE_VOID, other mod materials */
        NONE;

        private static final Map<String, MeltMaterial> VANILLA = new HashMap<>();

        private static void put(MeltMaterial m, String... names) {
            for (String s : names) {
                VANILLA.put(s, m);
            }
        }

        static {
            put(SKIP, "air", "water", "flowing_water", "lava", "flowing_lava");
            put(GROUND, "dirt", "farmland", "grass_path");
            put(SAND_CLAY, "sand", "gravel", "soul_sand", "clay", "slime", "monster_egg");
            put(ROCK_IRON_ANVIL, "stone", "cobblestone", "bedrock", "gold_ore", "iron_ore", "coal_ore", "lapis_ore", "dispenser",
                    "sandstone", "stone_slab", "double_stone_slab", "brick_block", "mossy_cobblestone", "obsidian", "mob_spawner",
                    "diamond_ore", "furnace", "lit_furnace", "stone_pressure_plate", "redstone_ore", "lit_redstone_ore", "stone_stairs",
                    "netherrack", "stonebrick", "brick_stairs", "stone_brick_stairs", "nether_brick", "nether_brick_fence",
                    "nether_brick_stairs", "enchanting_table", "end_portal_frame", "end_stone", "emerald_ore", "sandstone_stairs",
                    "ender_chest", "cobblestone_wall", "quartz_ore", "quartz_block", "quartz_stairs", "dropper", "stained_hardened_clay",
                    "hardened_clay", "coal_block", "red_sandstone", "red_sandstone_stairs", "double_stone_slab2", "stone_slab2",
                    "prismarine", "purpur_block", "purpur_pillar", "purpur_stairs", "purpur_double_slab", "purpur_slab", "end_bricks",
                    "magma", "red_nether_brick", "bone_block", "observer", "concrete",
                    "white_glazed_terracotta", "orange_glazed_terracotta", "magenta_glazed_terracotta", "light_blue_glazed_terracotta",
                    "yellow_glazed_terracotta", "lime_glazed_terracotta", "pink_glazed_terracotta", "gray_glazed_terracotta",
                    "silver_glazed_terracotta", "cyan_glazed_terracotta", "purple_glazed_terracotta", "blue_glazed_terracotta",
                    "brown_glazed_terracotta", "green_glazed_terracotta", "red_glazed_terracotta", "black_glazed_terracotta",
                    // Material.IRON
                    "iron_block", "gold_block", "diamond_block", "iron_bars", "iron_door", "brewing_stand", "cauldron", "emerald_block",
                    "command_block", "repeating_command_block", "chain_command_block", "redstone_block", "hopper", "iron_trapdoor",
                    "light_weighted_pressure_plate", "heavy_weighted_pressure_plate", "lapis_block", "structure_block",
                    // Material.ANVIL
                    "anvil");
            put(BURN,
                    // WOOD
                    "planks", "log", "log2", "noteblock", "bookshelf", "oak_stairs", "spruce_stairs", "birch_stairs", "jungle_stairs",
                    "acacia_stairs", "dark_oak_stairs", "chest", "trapped_chest", "crafting_table", "wooden_door", "spruce_door",
                    "birch_door", "jungle_door", "acacia_door", "dark_oak_door", "standing_sign", "wall_sign", "wooden_pressure_plate",
                    "jukebox", "fence", "spruce_fence", "birch_fence", "jungle_fence", "dark_oak_fence", "acacia_fence", "fence_gate",
                    "spruce_fence_gate", "birch_fence_gate", "jungle_fence_gate", "dark_oak_fence_gate", "acacia_fence_gate",
                    "trapdoor", "wooden_slab", "double_wooden_slab", "brown_mushroom_block", "red_mushroom_block",
                    "daylight_detector", "daylight_detector_inverted", "standing_banner", "wall_banner",
                    // LEAVES, VINE, CLOTH, CARPET, TNT (tnt is handled before)
                    "leaves", "leaves2", "vine", "tallgrass", "deadbush", "double_plant", "wool", "bed", "carpet", "tnt",
                    // GRASS
                    "grass", "mycelium", "hay_block",
                    // CIRCUITS
                    "redstone_wire", "torch", "redstone_torch", "unlit_redstone_torch", "lever", "stone_button", "wooden_button",
                    "unpowered_repeater", "powered_repeater", "unpowered_comparator", "powered_comparator", "rail", "golden_rail",
                    "detector_rail", "activator_rail", "tripwire_hook", "tripwire", "flower_pot", "skull", "ladder", "end_rod",
                    // SPONGE, CACTUS, WEB, GOURD
                    "sponge", "cactus", "web", "pumpkin", "lit_pumpkin", "melon_block",
                    // PLANTS
                    "sapling", "yellow_flower", "red_flower", "brown_mushroom", "red_mushroom", "wheat", "reeds", "pumpkin_stem",
                    "melon_stem", "waterlily", "nether_wart", "cocoa", "carrots", "potatoes", "beetroots", "chorus_plant", "chorus_flower");
            put(REMOVE, "fire", "glass", "stained_glass", "glass_pane", "stained_glass_pane", "glowstone", "sea_lantern", "beacon",
                    "redstone_lamp", "lit_redstone_lamp", "ice", "frosted_ice", "packed_ice", "snow_layer", "snow", "cake");
        }

        static MeltMaterial of(BlockState state) {
            Block block = state.getBlock();
            LegacyMaterial lm = null;
            if (block instanceof BlockCustom) {
                lm = ((BlockCustom) block).getLegacyMaterial();
            } else if (block instanceof BlockContainerCustom) {
                lm = ((BlockContainerCustom) block).getLegacyMaterial();
            } else if (block instanceof BlockLiquidBase) {
                lm = ((BlockLiquidBase) block).getLegacyMaterial();
            }
            if (lm != null) {
                if (lm == RTMMaterial.fireproof || lm == RTMMaterial.melted || lm == LegacyMaterial.AIR || lm == LegacyMaterial.LAVA) return SKIP;
                if (lm == LegacyMaterial.ROCK || lm == LegacyMaterial.IRON) return ROCK_IRON_ANVIL;
                if (lm == LegacyMaterial.GRASS || lm == LegacyMaterial.PLANTS || lm == LegacyMaterial.CIRCUITS) return BURN;
                if (lm == LegacyMaterial.GLASS) return REMOVE;
                return NONE;
            }

            LegacyBlocks.LegacyBlock legacy = LegacyBlocks.blockOf(state);
            if (legacy != null && VANILLA.containsKey(legacy.name)) {
                return VANILLA.get(legacy.name);
            }
            if (legacy != null) {
                return NONE;
            }

            // port: not in 1.12 - guess the 1.12 material from the 1.20 properties / tags
            if (state.isAir() || block instanceof LiquidBlock) return SKIP;
            if (block instanceof BaseFireBlock || state.is(BlockTags.ICE) || state.is(BlockTags.SNOW) || state.is(BlockTags.IMPERMEABLE)) return REMOVE;
            if (state.ignitedByLava() || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.CROPS)
                    || state.is(BlockTags.REPLACEABLE_BY_TREES) || state.is(BlockTags.RAILS)) return BURN;
            if (state.is(BlockTags.SAND) || state.is(BlockTags.MINEABLE_WITH_SHOVEL) && !state.is(BlockTags.DIRT)) return SAND_CLAY;
            if (state.is(BlockTags.DIRT)) return GROUND;
            if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return ROCK_IRON_ANVIL;
            return NONE;
        }
    }
}
