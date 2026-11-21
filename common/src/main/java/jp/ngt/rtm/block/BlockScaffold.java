/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.block;

import com.anatawa12.fixRtm.rtm.block.BlockOrnamentMain;
import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMSound;
import jp.ngt.rtm.block.tileentity.TileEntityScaffold;
import jp.ngt.rtm.block.tileentity.TileEntityScaffoldStairs;
import jp.ngt.rtm.item.ItemInstalledObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import tw.com.c_trec.rtmr.util.EntityPerfIndex;

/** 1.12: Material.IRON, multi-box collision (floor + rails), conveyor via model config. */
public class BlockScaffold extends BlockContainerCustomWithMeta {
    private static final AABB FULL_BLOCK_AABB = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);

    public BlockScaffold() {
        super(LegacyBlockProps.of(LegacyMaterial.IRON).hardness(2.0F).resistance(10.0F).sound(RTMSound.SOUND_METAL2));
        this.setAABB(FULL_BLOCK_AABB);
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityScaffold(pos, state);
    }

    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        int i0 = (NGTMath.floor((NGTMath.normalizeAngle(placer.getYRot() + 180.0D) / 90.0D) + 0.5D) & 3);
        BlockEntity tile = world.getBlockEntity(pos);
        if (tile instanceof TileEntityScaffold) {
            ((TileEntityScaffold) tile).setDir((byte) i0);
        }
    }

    /** 1.12 addCollisionBoxToList: floor + rails on the open sides */
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        VoxelShape shape = Shapes.create(new AABB(0.0F, 0.0F, 0.0F, 1.0F, 0.0625F, 1.0F));

        BlockEntity tile = world.getBlockEntity(pos);
        if (!(tile instanceof TileEntityScaffold)) {
            return shape;
        }
        byte dir = ((TileEntityScaffold) tile).getDir();
        boolean b0 = (dir == 0 || dir == 2);
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        byte flag0 = BlockScaffold.getConnectionType(world, x + 1, y, z, (byte) 1);
        byte flag1 = BlockScaffold.getConnectionType(world, x - 1, y, z, (byte) 1);
        byte flag2 = BlockScaffold.getConnectionType(world, x, y, z + 1, (byte) 0);
        byte flag3 = BlockScaffold.getConnectionType(world, x, y, z - 1, (byte) 0);
        boolean flagXP = !(flag0 >= 1 && flag0 <= 3) && (b0 || (flag2 == 1 || flag3 == 1 || flag2 == 3 || flag3 == 3));
        boolean flagXN = !(flag1 >= 1 && flag1 <= 3) && (b0 || (flag2 == 1 || flag3 == 1 || flag2 == 3 || flag3 == 3));
        boolean flagZP = !(flag2 >= 1 && flag2 <= 3) && (!b0 || (flag0 == 2 || flag1 == 2 || flag0 == 3 || flag1 == 3));
        boolean flagZN = !(flag3 >= 1 && flag3 <= 3) && (!b0 || (flag0 == 2 || flag1 == 2 || flag0 == 3 || flag1 == 3));

        if (flagXP) {
            shape = Shapes.or(shape, Shapes.create(new AABB(0.9375F, 0.0F, 0.0F, 1.0F, 1.5F, 1.0F)));
        }
        if (flagXN) {
            shape = Shapes.or(shape, Shapes.create(new AABB(0.0F, 0.0F, 0.0F, 0.0625F, 1.5F, 1.0F)));
        }
        if (flagZP) {
            shape = Shapes.or(shape, Shapes.create(new AABB(0.0F, 0.0F, 0.9375F, 1.0F, 1.5F, 1.0F)));
        }
        if (flagZN) {
            shape = Shapes.or(shape, Shapes.create(new AABB(0.0F, 0.0F, 0.0F, 1.0F, 1.5F, 0.0625F)));
        }
        return shape;
    }

    public static byte getConnectionType(BlockGetter world, int x, int y, int z, byte dir) {
        BlockState state = BlockUtil.getBlockState(world, x, y, z);
        Block block0 = state.getBlock();
        Block block1 = BlockUtil.getBlock(world, x, y - 1, z);
        if (block0 == RTMBlock.scaffold) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof TileEntityScaffold) {
                byte dir2 = ((TileEntityScaffold) tile).getDir();
                boolean b0 = (dir2 == 0 || dir2 == 2);
                return (byte) (b0 ? 1 : 2);
            }
            return 0;
        } else if (block0 == RTMBlock.scaffoldStairs) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof TileEntityScaffoldStairs) {
                byte dir2 = ((TileEntityScaffoldStairs) tile).getDir();
                boolean flag = (dir == 1 && ((dir2 == 1) || (dir2 == 3))) || (dir == 0 && ((dir2 == 0) || (dir2 == 2)));
                return (byte) (flag ? 3 : 0);
            }
            return 0;
        } else if (block1 == RTMBlock.scaffoldStairs) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y - 1, z);
            if (tile instanceof TileEntityScaffoldStairs) {
                byte dir2 = ((TileEntityScaffoldStairs) tile).getDir();
                boolean flag = (dir == 1 && ((dir2 == 1) || (dir2 == 3))) || (dir == 0 && ((dir2 == 0) || (dir2 == 2)));
                return (byte) (flag ? 3 : 0);
            }
            return 0;
        } else if (state.isSolidRender(world, new BlockPos(x, y, z))) {
            // 1.12 IBlockState#isOpaqueCube
            return 4;
        } else {
            return 0;
        }
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(this, 1, damage);
    }

    public static float getSpeed(BlockGetter world, BlockPos pos) {
        BlockEntity tile = world.getBlockEntity(pos);
        if (tile instanceof TileEntityScaffold) {
            return ((TileEntityScaffold) tile).getResourceState().getResourceSet().getConfig().conveyorSpeed;
        }
        return 0.0F;
    }

    /** 1.12 (Forge) isEntityInsideMaterial: a moving conveyor counts as water for the entity (also BlockScaffoldStairs) */
    public static boolean isEntityInsideMaterial(BlockGetter world, BlockPos pos) {
        return BlockScaffold.getSpeed(world, pos) != 0.0F;
    }

    /** 1.12 modifyAcceleration (BlockScaffold / BlockScaffoldStairs: the same body) */
    public static void modifyAcceleration(Level world, BlockPos pos, Entity entity) {
        BlockEntity tile = world.getBlockEntity(pos);
        if (tile instanceof TileEntityScaffold) {
            Vec3 vec = ((TileEntityScaffold) tile).getMotionVec();
            BlockScaffold.addVecToEntity(entity, vec);
        }
    }

    /**
     * port: 1.12 Entity#handleWaterMovement -&gt; World#handleMaterialAcceleration(box.grow(0, -0.4, 0).shrink(0.001),
     * WATER, entity) asked every block in the box (block cells) isEntityInsideMaterial; TRUE (a moving conveyor) made
     * the entity "in water" and called modifyAcceleration. Called from {@code mixin.ConveyorEntityMixin} right after
     * the 1.20 water state update (same point of the entity tick).
     *
     * @return whether a conveyor counted as water
     */
    public static boolean handleConveyors(Entity entity) {
        if (EntityPerfIndex.legacy) {
            return (scanConveyors(entity, false, null, true) & CONVEYOR_PUSHED) != 0;
        }
        if (EntityPerfIndex.CHECK) {
            return checkConveyors(entity);
        }
        return (scanConveyors(entity, true, null, true) & CONVEYOR_PUSHED) != 0;
    }

    private static final int CONVEYOR_PUSHED = 1;
    /** added per scaffold block found (a count in bits 3 and up) */
    private static final int CONVEYOR_SCAFFOLD_SEEN = 8;
    private static final int CONVEYOR_GATED = 4;

    /**
     * the 1.12 scan. indexed = false: the original code. indexed = true (port perf, same results and side effects):
     * returns false before reading any block when EntityPerfIndex says that no cell of the box can hold a scaffold state
     * (the original loop would find no scaffold block: no block entity lookup, nothing pushed, false); on a scaffold
     * block the block entity is fetched once (the original fetched the same one twice: getSpeed, modifyAcceleration)
     * and no immutable BlockPos is made. Debug worlds (block states not stored in the chunk sections) take the original
     * path. record: the pushes (tests), apply: really push.
     *
     * @return CONVEYOR_* bits
     */
    private static int scanConveyors(Entity entity, boolean indexed, @Nullable List<Vec3> record, boolean apply) {
        if (entity.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat) {
            return 0;
        }
        Level world = entity.level();
        boolean gates = indexed && !world.isDebug();
        if (gates && !EntityPerfIndex.levelMayHaveScaffold(world)) {
            return CONVEYOR_GATED;
        }
        net.minecraft.world.phys.AABB bb = entity.getBoundingBox().inflate(0.0D, -0.4000000059604645D, 0.0D).deflate(0.001D);
        int j2 = net.minecraft.util.Mth.floor(bb.minX);
        int k2 = net.minecraft.util.Mth.ceil(bb.maxX);
        int l2 = net.minecraft.util.Mth.floor(bb.minY);
        int i3 = net.minecraft.util.Mth.ceil(bb.maxY);
        int j3 = net.minecraft.util.Mth.floor(bb.minZ);
        int k3 = net.minecraft.util.Mth.ceil(bb.maxZ);
        if (!world.hasChunksAt(j2, l2, j3, k2, i3, k3)) {
            return 0;
        }
        if (gates && !EntityPerfIndex.sectionsMayHaveScaffold(world, j2, l2, j3, k2, i3, k3)) {
            return CONVEYOR_GATED;
        }
        int result = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minY = world.getMinBuildHeight(), maxY = world.getMaxBuildHeight();
        int scx = Integer.MIN_VALUE, scz = Integer.MIN_VALUE;
        net.minecraft.world.level.chunk.LevelChunkSection[] sections = null;
        for (int x = j2; x < k2; ++x) {
            for (int y = l2; y < i3; ++y) {
                for (int z = j3; z < k3; ++z) {
                    if (gates) {
                        // the per-cell scaffold bits of the section: a clear bit = no scaffold state there (cells outside
                        // the build height read as void air)
                        if (y < minY || y >= maxY) {
                            continue;
                        }
                        if ((x >> 4) != scx || (z >> 4) != scz) {
                            scx = x >> 4;
                            scz = z >> 4;
                            sections = world.getChunk(scx, scz).getSections();
                        }
                        int si = world.getSectionIndex(y);
                        if (si >= 0 && si < sections.length && sections[si] instanceof EntityPerfIndex.SectionFlag
                                && !((EntityPerfIndex.SectionFlag) sections[si]).rtm$scaffoldAt(x & 15, y & 15, z & 15)) {
                            continue;
                        }
                    }
                    pos.set(x, y, z);
                    net.minecraft.world.level.block.Block block = world.getBlockState(pos).getBlock();
                    if (!(block instanceof BlockScaffold || block instanceof BlockScaffoldStairs)) {
                        continue;
                    }
                    result += CONVEYOR_SCAFFOLD_SEEN;
                    if (indexed) {
                        // = isEntityInsideMaterial + modifyAcceleration on the one block entity both looked up
                        BlockEntity tile = world.getBlockEntity(pos);
                        if (tile instanceof TileEntityScaffold && ((TileEntityScaffold) tile).getResourceState().getResourceSet().getConfig().conveyorSpeed != 0.0F) {
                            push(entity, ((TileEntityScaffold) tile).getMotionVec(), record, apply);
                            result |= CONVEYOR_PUSHED;
                        }
                    } else if (isEntityInsideMaterial(world, pos)) {
                        if (apply) {
                            modifyAcceleration(world, pos.immutable(), entity);
                        }
                        if (record != null) {
                            BlockEntity tile = world.getBlockEntity(pos.immutable());
                            if (tile instanceof TileEntityScaffold) {
                                push(entity, ((TileEntityScaffold) tile).getMotionVec(), record, false);
                            }
                        }
                        result |= CONVEYOR_PUSHED;
                    }
                }
            }
        }
        return result;
    }

    /** addVecToEntity, optionally recording the push instead of / besides applying it */
    private static void push(Entity entity, Vec3 vec, @Nullable List<Vec3> record, boolean apply) {
        if (record != null && vec.length() > 0.0D && entity.isPushedByFluid()) {
            record.add(vec);
        }
        if (apply) {
            addVecToEntity(entity, vec);
        }
    }

    /** -Drtm.perfcheck: the original scan (recording only) and the indexed one (applied) must push the same way */
    private static boolean checkConveyors(Entity entity) {
        List<Vec3> reference = new ArrayList<>();
        int ref = scanConveyors(entity, false, reference, false);
        List<Vec3> fast = new ArrayList<>();
        int res = scanConveyors(entity, true, fast, true);
        EntityPerfIndex.CHECK_CONVEYOR.incrementAndGet();
        if ((res & CONVEYOR_GATED) != 0) {
            EntityPerfIndex.CHECK_CONVEYOR_GATED.incrementAndGet();
        }
        if ((ref & CONVEYOR_PUSHED) != 0) {
            EntityPerfIndex.CHECK_CONVEYOR_HITS.incrementAndGet();
        }
        boolean same = (ref & CONVEYOR_PUSHED) == (res & CONVEYOR_PUSHED) && reference.size() == fast.size()
                && (ref >> 3) == (res >> 3); // the same number of scaffold blocks looked at (none when the index skipped)
        for (int i = 0; same && i < reference.size(); ++i) {
            Vec3 a = reference.get(i), b = fast.get(i);
            same = Double.compare(a.getX(), b.getX()) == 0 && Double.compare(a.getY(), b.getY()) == 0 && Double.compare(a.getZ(), b.getZ()) == 0;
        }
        if (!same) {
            EntityPerfIndex.CHECK_MISMATCH.incrementAndGet();
            jp.ngt.rtm.RTMCore.LOGGER.error("[perfcheck] FAIL conveyor mismatch for {} at {}: reference bits {} {}, indexed bits {} {}",
                    entity, entity.blockPosition(), ref, reference, res, fast);
        }
        return (res & CONVEYOR_PUSHED) != 0;
    }

    public static void addVecToEntity(Entity entity, Vec3 vec) {
        // 1.12: entity.isPushedByWater()
        if (vec.length() > 0.0D && entity.isPushedByFluid()) {
            double d1 = 1.0;
            entity.setDeltaMovement(entity.getDeltaMovement().add(vec.getX() * d1, vec.getY() * d1, vec.getZ() * d1));
        }
    }

    @Override
    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        return BlockOrnamentMain.onBlockActivated(holder);
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.SCAFFOLD);
    }
}
