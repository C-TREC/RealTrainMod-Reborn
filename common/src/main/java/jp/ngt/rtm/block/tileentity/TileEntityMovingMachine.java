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

package jp.ngt.rtm.block.tileentity;

import jp.ngt.ngtlib.block.BlockSet;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.NGTOUtil;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.math.AABBInt;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.GLObject;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.world.NGTWorld;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.EntityMMBoundingBox;
import jp.ngt.rtm.entity.vehicle.EntityCar;
import jp.ngt.rtm.entity.vehicle.EntityPlane;
import jp.ngt.rtm.entity.vehicle.EntityShip;
import jp.ngt.rtm.entity.vehicle.EntityVehicle;
import jp.ngt.rtm.entity.vehicle.VehicleNGTO;
import jp.ngt.rtm.network.PacketMoveMM;
import jp.ngt.rtm.network.PacketNotice;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

public class TileEntityMovingMachine extends TileEntityCustom implements ITickableTileEntity {
    public boolean guideVisibility = true;
    public int width, height, depth;
    public int offsetX, offsetY, offsetZ;
    public VehicleNGTO vngto = new VehicleNGTO(null, 0.5F, 0.5F, 0.5F, 1.0F);
    public float speed = 0.0625F;

    /**
     * 相対座標
     */
    public int pairBlockX, pairBlockY, pairBlockZ;
    public boolean isCore;

    /**
     * 移動してるオブジェクトの相対座標
     */
    public double posX, posY, posZ;
    public double prevPosX, prevPosY, prevPosZ;
    /**
     * 1:終点方向, 0:停止, -1:始点方向, -2:ブロック再設置
     */
    public byte moveDir;

    /**
     * 移動速度
     */
    private double motionX, motionY, motionZ;
    private List<EntityMMBoundingBox> bbList = new ArrayList<EntityMMBoundingBox>();
    private int[] bbIds;

    public NGTObject blocksObject;
    @Environment(EnvType.CLIENT)
    public NGTWorld dummyWorld; // 1.12 World (NGTWorld is a LevelAccessor here)
    @Environment(EnvType.CLIENT)
    public GLObject[] glLists;

    public TileEntityMovingMachine(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityMovingMachine.class), pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.isCore = nbt.getBoolean("IsCore");
        int[] ia0 = nbt.getIntArray("Range");
        this.width = ia0[0];
        this.height = ia0[1];
        this.depth = ia0[2];
        int[] ia2 = nbt.getIntArray("Offset");
        this.offsetX = ia2[0];
        this.offsetY = ia2[1];
        this.offsetZ = ia2[2];
        this.vngto = VehicleNGTO.readFromNBT(nbt.getCompound("VNGTO"), true);
        int[] ia1 = nbt.getIntArray("PairBlock");
        this.pairBlockX = ia1[0];
        this.pairBlockY = ia1[1];
        this.pairBlockZ = ia1[2];
        this.speed = nbt.getFloat("Speed");
        this.posX = nbt.getDouble("PosX");
        this.posY = nbt.getDouble("PosY");
        this.posZ = nbt.getDouble("PosZ");
        this.moveDir = nbt.getByte("MoveDir");
        this.guideVisibility = nbt.getBoolean("GuideVisibility");

        if (this.level == null && this.moveDir != 0 && nbt.contains("NGTO")) {
            this.blocksObject = NGTObject.readFromNBT(nbt.getCompound("NGTO"));
            this.moveDir = -2;
        }

        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;

        if (this.getWorld() == null || !this.getWorld().isClientSide) {
            this.sendPacket();
            this.markDirty();
        }
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putBoolean("IsCore", this.isCore);
        nbt.putIntArray("Range", new int[]{this.width, this.height, this.depth});
        nbt.putIntArray("Offset", new int[]{this.offsetX, this.offsetY, this.offsetZ});
        nbt.put("VNGTO", this.vngto.writeToNBT());
        nbt.putIntArray("PairBlock", new int[]{this.pairBlockX, this.pairBlockY, this.pairBlockZ});
        nbt.putFloat("Speed", this.speed);
        nbt.putDouble("PosX", this.posX);
        nbt.putDouble("PosY", this.posY);
        nbt.putDouble("PosZ", this.posZ);
        nbt.putByte("MoveDir", this.moveDir);
        nbt.putBoolean("GuideVisibility", this.guideVisibility);
        if (this.moveDir != 0 && this.blocksObject != null) {
            nbt.put("NGTO", this.blocksObject.writeToNBT());
        }
        return nbt;
    }

    @Override
    public void update() {
        if (!this.isCore) {
            return;
        }

        if (this.moveDir == 1 || this.moveDir == -1) {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            this.posX += this.motionX;
            this.posY += this.motionY;
            this.posZ += this.motionZ;

            boolean flag = false;
            if (this.moveDir == 1) {
                if (Math.abs(this.posX) > (double) Math.abs(this.pairBlockX)) {
                    this.posX = this.pairBlockX;
                    flag = true;
                }

                if (Math.abs(this.posY) > (double) Math.abs(this.pairBlockY)) {
                    this.posY = this.pairBlockY;
                    flag = true;
                }

                if (Math.abs(this.posZ) > (double) Math.abs(this.pairBlockZ)) {
                    this.posZ = this.pairBlockZ;
                    flag = true;
                }
            } else {
                if (Math.abs((double) this.pairBlockX - this.posX) > (double) Math.abs(this.pairBlockX)) {
                    this.posX = 0.0D;
                    flag = true;
                }

                if (Math.abs((double) this.pairBlockY - this.posY) > (double) Math.abs(this.pairBlockY)) {
                    this.posY = 0.0D;
                    flag = true;
                }

                if (Math.abs((double) this.pairBlockZ - this.posZ) > (double) Math.abs(this.pairBlockZ)) {
                    this.posZ = 0.0D;
                    flag = true;
                }
            }

            this.moveEntities();

            if (flag && !this.level.isClientSide) {
                this.setMovement((byte) 0);
            }
        } else if (this.moveDir == -2) {
            this.moveDir = 0;
            this.editBlock(1);
            this.onBlockChanged();
        }
    }

    private void moveEntities() {
        if (!this.level.isClientSide) {
            double mX = this.posX - this.prevPosX;
            double mY = this.posY - this.prevPosY;
            double mZ = this.posZ - this.prevPosZ;

            //MMBBを全て動かしてから各Entityの当たり判定処理

            for (int pass = 0; pass < 2; ++pass) {
                for (int i = 0; i < this.bbList.size(); ++i) {
                    EntityMMBoundingBox entity = this.bbList.get(i);
                    switch (pass) {
                        case 0:
                            entity.setPos(entity.getX() + mX, entity.getY() + mY, entity.getZ() + mZ);
                            break;
                        case 1:
                            entity.moveMM(mX, mY, mZ);
                            break;
                    }
                }
            }

            //同期は後で
            if (this.bbIds != null) {
                RTMCore.NETWORK_WRAPPER.sendToAll(new PacketMoveMM(this.bbIds, mX, mY, mZ));
            }
        }
    }

    /**
     * Server Only
     */
    public void onBlockChanged() {
        if (!this.hasPair()) {
            return;
        }

        if (!this.isCore) {
            this.getCore().onBlockChanged();
        }

        int md = 0;
        // 1.12 World#isBlockIndirectlyGettingPowered(pos) > 0
        boolean bs = this.level.getBestNeighborSignal(this.getPos()) > 0;
        boolean be = this.level.getBestNeighborSignal(this.getPos().offset(this.pairBlockX, this.pairBlockY, this.pairBlockZ)) > 0;
        if (be && !bs) {
            md = 1;
        } else if (bs && !be) {
            md = -1;
        } else {
            md = 0;
        }

        if (this.moveDir != md) {
            this.setMovement((byte) md);
        }
    }

    public void setMovement(byte par1) {
        this.moveDir = par1;
        if (par1 == 0) {
            this.motionX = this.motionY = this.motionZ = 0.0D;
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            this.editBlock(1);
        } else {
            Vec3 vec = PooledVec3.create(this.pairBlockX, this.pairBlockY, this.pairBlockZ).normalize();
            double d0 = (par1 == 1) ? 1.0D : -1.0D;
            this.motionX = vec.getX() * (double) this.speed * d0;
            this.motionY = vec.getY() * (double) this.speed * d0;
            this.motionZ = vec.getZ() * (double) this.speed * d0;
            this.editBlock(0);
        }

        if (!this.level.isClientSide) {
            this.sendPacket();
            this.markDirty();

            String s = "MM," + par1;
            RTMCore.NETWORK_WRAPPER.sendToAll(new PacketNotice(PacketNotice.Side_CLIENT, s, this));
        }
    }

    /**
     * @param mode 0:DelBlocks, 1:PutBlocks
     */
    private void editBlock(int mode) {
        if (mode == 1 && this.blocksObject == null) {
            return;
        }

        List<BlockSet> list = new ArrayList<>();
        int x0 = this.getPos().getX() + (int) this.posX + 1;
        int y0 = this.getPos().getY() + (int) this.posY + 1;
        int z0 = this.getPos().getZ() + (int) this.posZ + 1;
        AABBInt box = new AABBInt(this.width, this.height, this.depth);
        for (int pass = 0; pass < 2; ++pass) {
            final int passF = pass;
            box.repeat((i, j, k, count) -> {
                int x = x0 + i;
                int y = y0 + j;
                int z = z0 + k;
                if (mode == 0) {
                    if (passF == 0) {
                        list.add(this.getBlockSet(x, y, z));

                        if (!this.level.isClientSide) {
                            BlockPos pos = new BlockPos(x, y, z);
                            BlockState state = this.level.getBlockState(pos);
                            AABB aabb = getLegacyBoundingBox(this.level, state, pos);

                            if (canCollideCheck(state) && aabb != null) {
                                aabb = aabb.move(-x, -y, -z);
                                boolean b = BlockUtil.isAir(this.getWorld(), x, y + 1, z);
                                EntityMMBoundingBox entity = new EntityMMBoundingBox(this.level, this, b);
                                entity.setPositionAndRotation((double) x + 0.5D, (double) y, (double) z + 0.5D, 0.0F, 0.0F);
                                entity.setAABB(aabb);
                                this.level.addFreshEntity(entity);
                                this.bbList.add(entity);
                            }
                        }
                    } else {
                        if (!this.level.isClientSide) {
                            BlockUtil.setAir(this.getWorld(), x, y, z);
                        }
                    }
                } else {
                    if (passF == 0) {
                        if (!this.level.isClientSide) {
                            BlockSet set = this.blocksObject.blockList.get(count);
                            this.setBlockSet(set, x, y, z);
                        }
                    }
                }
            });
        }

        if (!this.level.isClientSide && mode == 1) {
            for (EntityMMBoundingBox entity : this.bbList) {
                entity.discard(); // 1.12 setDead
            }
            this.bbList.clear();
            this.bbIds = null;
        }

        if (mode == 0) {
            this.blocksObject = NGTObject.createNGTO(list, this.width, this.height, this.depth, x0, y0, z0);
            if (this.level.isClientSide) {
                this.setNewDummyWorld();
            } else {
                int size = this.bbList.size();
                this.bbIds = new int[size];
                for (int i = 0; i < size; ++i) {
                    this.bbIds[i] = this.bbList.get(i).getId();
                }
            }
        } else {
            this.blocksObject = null;
            if (this.level.isClientSide && this.glLists != null) {
                GLHelper.deleteGLList(this.glLists[0]);
                GLHelper.deleteGLList(this.glLists[1]);
                this.glLists = null;
                this.dummyWorld = null;
            }
        }
    }

    /**
     * 1.12 the block box used for the moving machine collision: BlockLargeRailBase#addCollisionBoxToList with an
     * empty entity box at the origin (only a rail box intersecting it, i.e. none in practice: null), other blocks
     * Block#getBoundingBox (the outline box, block-local)
     */
    private static AABB getLegacyBoundingBox(Level level, BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof BlockLargeRailBase) {
            return null;
        }
        VoxelShape shape = state.getShape(level, pos);
        // 1.12 blocks always had a bounding box (the full block by default); 1.20 empty outline = full block
        return shape.isEmpty() ? new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D) : shape.bounds();
    }

    /**
     * 1.12 Block#canCollideCheck(state, false): false for air and liquids
     */
    private static boolean canCollideCheck(BlockState state) {
        return !state.isAir() && !(state.getBlock() instanceof LiquidBlock);
    }

    @Environment(EnvType.CLIENT)
    private void setNewDummyWorld() {
        int x = this.getPos().getX() + 1 + (int) this.posX;
        int y = this.getPos().getY() + 1 + (int) this.posY;
        int z = this.getPos().getZ() + 1 + (int) this.posZ;
        this.dummyWorld = new NGTWorld(NGTUtil.getClientWorld(), this.blocksObject, x, y, z);
    }

    private BlockSet getBlockSet(int x, int y, int z) {
        return BlockSet.getBlockSet(this.getWorld(), x, y, z, false);
    }

    private void setBlockSet(BlockSet set, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        // 1.12 BlockUtil.setBlock(world, pos, set.block, set.metadata, 3); port: the exact captured state
        BlockState state = set.toBlockState();
        this.getWorld().setBlock(pos, state, 3);

        if (state.hasBlockEntity()) {
            BlockEntity tile = this.level.getBlockEntity(pos);
            if (tile != null) {
                int prevX = 0;
                int prevY = 0;
                int prevZ = 0;

                if (set.nbt != null) {
                    CompoundTag nbt0 = (CompoundTag) set.nbt.copy();
                    prevX = nbt0.getInt("x");
                    prevY = nbt0.getInt("y");
                    prevZ = nbt0.getInt("z");
                    nbt0.putInt("x", x);
                    nbt0.putInt("y", y);
                    nbt0.putInt("z", z);
                    tile.load(tile instanceof TileEntityCustom ? nbt0 : NGTWorld.fixTileEntityNBT(nbt0));
                    tile.setChanged();
                }

                if (tile instanceof TileEntityCustom) {
                    ((TileEntityCustom) tile).setPos(x, y, z, prevX, prevY, prevZ);
                }
                // (1.12 else tile.setPos(pos): 1.20 block entities are created at their position)
            }
        }
    }

    public void setData(int p1, int p2, int p3, int ox, int oy, int oz, float p4, boolean p5) {
        this.width = p1;
        this.height = p2;
        this.depth = p3;
        this.offsetX = ox;
        this.offsetY = oy;
        this.offsetZ = oz;
        this.speed = p4;
        this.guideVisibility = p5;
        this.sendPacket();
        this.markDirty();
    }

    public boolean hasPair() {
        return !(this.pairBlockX == 0 && this.pairBlockY == 0 && this.pairBlockZ == 0);
    }

    /** port (security, user decision 2026-11-14): the pair position without looking it up (null without a pair) */
    public BlockPos getPairPos() {
        return this.hasPair() ? this.getPos().offset(this.pairBlockX, this.pairBlockY, this.pairBlockZ) : null;
    }

    public TileEntityMovingMachine getPair() {
        BlockPos pos = this.getPos().offset(this.pairBlockX, this.pairBlockY, this.pairBlockZ);
        return (TileEntityMovingMachine) this.level.getBlockEntity(pos);
    }

    public void setPair(TileEntityMovingMachine par1) {
        this.pairBlockX = par1.getPos().getX() - this.getPos().getX();
        this.pairBlockY = par1.getPos().getY() - this.getPos().getY();
        this.pairBlockZ = par1.getPos().getZ() - this.getPos().getZ();
        this.sendPacket();
        this.markDirty();
    }

    public void searchMM(int x, int y, int z) {
        int range = 128;
        // port: 1.12 searched y 0..255 (its build height); 1.20: the world's build height
        int minY = this.level.getMinBuildHeight();
        int maxY = this.level.getMaxBuildHeight();
        for (int i = -range; i < range; ++i) {
            for (int j = minY; j < maxY; ++j) {
                for (int k = -range; k < range; ++k) {
                    if (i == 0 && j == y && k == 0) {
                        continue;
                    }

                    BlockPos pos = new BlockPos(x + i, j, z + k);
                    if (this.level.getBlockState(pos).getBlock() == RTMBlock.movingMachine) {
                        TileEntityMovingMachine tile = (TileEntityMovingMachine) this.level.getBlockEntity(pos);
                        if (!tile.hasPair()) {
                            this.isCore = true;
                            this.setPair(tile);
                            tile.setPair(this);
                            return;
                        }
                    }
                }
            }
        }
    }

    public TileEntityMovingMachine getCore() {
        return (this.isCore || !this.hasPair()) ? this : this.getPair();
    }

    public void reset(boolean par1) {
        if (par1 && this.hasPair()) {
            TileEntityMovingMachine tile = this.getPair();
            if (tile != null) {
                tile.reset(false);
            }
        }

        this.isCore = false;
        this.pairBlockX = this.pairBlockY = this.pairBlockZ = 0;
        this.posX = this.posY = this.posZ = 0.0D;
        this.motionX = this.motionY = this.motionZ = 0.0D;
        this.sendPacket();
        this.markDirty();
    }

    public void generateVehicle(Player player) {
        if (this.getWorld().isClientSide) {
            return;
        }
        int startX = this.getX() + 1 + this.offsetX;
        int startY = this.getY() + 1 + this.offsetY;
        int startZ = this.getZ() + 1 + this.offsetZ;
        NGTObject ngto = NGTOUtil.copyBlocks(this.getWorld(), startX, startY, startZ, this.width, this.height, this.depth);

        AABBInt box = new AABBInt(this.width, this.height, this.depth);
        box.repeat((i, j, k, c) -> {
            BlockUtil.setAir(this.getWorld(), startX + i, startY + j, startZ + k); // 1.12 setBlockToAir
        });

        EntityVehicle vehicle = null;
        switch (this.vngto.type) {
            case 0:
                vehicle = new EntityCar(this.getWorld());
                break;
            case 1:
                vehicle = new EntityShip(this.getWorld());
                break;
            case 2:
                vehicle = new EntityPlane(this.getWorld());
                break;
            default:
                vehicle = new EntityCar(this.getWorld());
        }
        // 1.12 setPositionAndUpdate (not spawned yet: the position)
        vehicle.setPos(this.getX() + 0.5D, this.getY() + 0.5D, this.getZ() + 0.5D);
        this.getWorld().addFreshEntity(vehicle);
        VehicleNGTO obj = new VehicleNGTO(ngto, this.vngto.offsetX, this.vngto.offsetY, this.vngto.offsetZ, this.vngto.scale);
        obj.riderPosX = this.vngto.riderPosX;
        obj.riderPosY = this.vngto.riderPosY;
        obj.riderPosZ = this.vngto.riderPosZ;
        vehicle.setNGTO(obj);
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return pass >= 0;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return Double.MAX_VALUE;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        return INFINITE_EXTENT_AABB;
    }
}
