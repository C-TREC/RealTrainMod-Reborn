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

package jp.ngt.rtm.rail;

import tw.com.c_trec.rtmr.rail.RailBaseTicking;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.protection.Lockable;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.network.PacketLargeRailBase;
import jp.ngt.rtm.rail.util.RailMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public class TileEntityLargeRailBase extends TileEntityCustom implements ILargeRail, Lockable, ITickableTileEntity {
    /** samples of a rail its surface is computed from */
    public static final int SPLIT = 128;

    protected int[] startPoint = new int[3];
    private boolean finishSetupBlockBounds;
    private float[] blockHeights;
    private Block blockType;

    public TileEntityLargeRailBase(BlockPos pos, BlockState state) {
        this(NGTRegHandler.getTileEntityType(TileEntityLargeRailBase.class), pos, state);
    }

    protected TileEntityLargeRailBase(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        int x = nbt.getInt("spX");
        int y = nbt.getInt("spY");
        int z = nbt.getInt("spZ");
        this.setStartPoint(x, y, z);
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putInt("spX", this.startPoint[0]);
        nbt.putInt("spY", this.startPoint[1]);
        nbt.putInt("spZ", this.startPoint[2]);
        return nbt;
    }

    public int[] getStartPoint() {
        return this.startPoint;
    }

    public void setStartPoint(int x, int y, int z) {
        this.startPoint[0] = x;
        this.startPoint[1] = y;
        this.startPoint[2] = z;
        if (this.getWorld() == null || !this.getWorld().isClientSide) {
            this.markDirty();
            this.sendPacket();
        }
    }

    /**
     * the chunk of the core (at the start point, possibly 100+ blocks away) is loaded, so {@link #getRailCore}
     * does not make the server thread wait for it (always true on a client)
     */
    public boolean isCoreLoaded() {
        return tw.com.c_trec.rtmr.chunk.LoadedChunks.has(this.getWorld(), this.startPoint[0], this.startPoint[2]);
    }

    /** {@link #isCoreLoaded}, having the core's chunk loaded off the server thread when it is not */
    public boolean requestCore() {
        return tw.com.c_trec.rtmr.chunk.LoadedChunks.request(this.getWorld(), this.startPoint[0], this.startPoint[2]);
    }

    public boolean isTrainOnRail() {
        TileEntityLargeRailCore tile = this.getRailCore();
        if (tile != null) {
            return tile.isLogicalRailOccupied();
        }
        return false;
    }

    @Override
    protected void sendPacket() {
        RTMCore.NETWORK_WRAPPER.sendToAll(new PacketLargeRailBase(this));
    }

    /** the client-side setup of update() is done (see RailBaseTicking) */
    public boolean isClientSetupDone() {
        return this.finishSetupBlockBounds;
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        // no vanilla ticker for base blocks, the client setup runs from RailBaseTicking
        if (level != null && level.isClientSide && RailBaseTicking.ENABLED && RailBaseTicking.isBaseType(this.getType())
                && !this.finishSetupBlockBounds) {
            RailBaseTicking.onClientLevelSet(this);
        }
    }

    @Override
    public void update() {
        if (this.level.isClientSide) {
            if (!this.finishSetupBlockBounds && this.getRailCore() != null) {
                BlockUtil.markBlockForUpdate(this.getWorld(), this.getBlockPos());
                this.finishSetupBlockBounds = true;
            }
        }
    }

    @Override
    public RailMap getRailMap(Entity entity) {
        TileEntityLargeRailCore tile = this.getRailCore();
        if (tile != null) {
            return ((ILargeRail) tile).getRailMap(entity);
        }
        return null;
    }

    /**
     * null as well while this block entity is in no level: terrain generation asks the rails beside it for their shape
     * before their chunk is part of the level, and the core may be in a chunk generation cannot read
     */
    public TileEntityLargeRailCore getRailCore() {
        if (this.getWorld() == null) {
            return null;
        }
        BlockEntity tile = BlockUtil.getTileEntity(this.getWorld(), this.startPoint[0], this.startPoint[1], this.startPoint[2]);
        if (tile != null && tile instanceof TileEntityLargeRailCore) {
            return (TileEntityLargeRailCore) tile;
        }
        return null;
    }

    public static TileEntityLargeRailBase getRailFromCoordinates(Level world, double px, double py, double pz, int minY) {
        int x = NGTMath.floor(px);
        int y = NGTMath.floor(py);
        int z = NGTMath.floor(pz);
        while (y > minY) {
            Block block = BlockUtil.getBlock(world, x, y, z);
            if (block instanceof BlockLargeRailBase) {
                break;
            }
            --y;
        }

        BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
        if (tile != null && tile instanceof TileEntityLargeRailBase) {
            return (TileEntityLargeRailBase) tile;
        }
        return null;
    }

    /**
     * 1.7.10 / KaizPatchX signature (KaizPatchX TileEntityLargeRailBase.java:118): searches down to the bottom of the
     * world (1.7.10 y = 0, here getMinBuildHeight() as in getRailMapFromCoordinates).
     * KaizPatchX behavior: script-callable alias
     */
    public static TileEntityLargeRailBase getRailFromCoordinates(Level world, double px, double py, double pz) {
        return getRailFromCoordinates(world, px, py, pz, world.getMinBuildHeight());
    }

    public static RailMap getRailMapFromCoordinates(Level world, Entity entity, double px, double py, double pz) {
        // 1.12 searched down to y = 0, the bottom of the world; 1.20 worlds start at getMinBuildHeight()
        TileEntityLargeRailBase rail = TileEntityLargeRailBase.getRailFromCoordinates(world, px, py, pz, world.getMinBuildHeight());
        if (rail != null) {
            return rail.getRailMap(entity);
        }
        return null;
    }

    @Override
    public Block getBlockType() {
        if (this.blockType == null) {
            Block block = this.level.getBlockState(this.getBlockPos()).getBlock();
            if (block instanceof BlockLargeRailBase) {
                this.blockType = block;
            }
        }

        return this.blockType;
    }

    public float[] getBlockHeights(int x, int y, int z, float defaultHeight, boolean useCache) {
        if (useCache && this.blockHeights != null) {
            return this.blockHeights;
        }

        if (this.finishSetupBlockBounds || !useCache) {
            float[] fa = this.getBlockHeights(x, y, z, defaultHeight);
            if (fa != null) {
                if (useCache) {
                    this.blockHeights = fa;
                    if (!this.level.isClientSide) {
                        this.finishSetupBlockBounds = true;
                    }
                }
                return fa;
            }
        }

        float f0 = BlockLargeRailBase.THICKNESS;
        return new float[]{f0, f0, f0, f0};
    }

    private float[] getBlockHeights(int x, int y, int z, float defaultHeight) {
        // in no level (see getRailCore): the flat bounds of a rail without a core
        if (this.level == null) {
            return null;
        }
        TileEntityLargeRailCore core = BlockLargeRailBase.getCore(this.level, new BlockPos(x, y, z));
        if (core == null) {
            return null;
        }

        RailMap[] rms = core.getAllRailMaps();
        if (rms == null) {
            return null;
        }

        float[] fa = new float[]{defaultHeight, defaultHeight, defaultHeight, defaultHeight};
        for (int i = 0; i < fa.length; ++i) {
            int x0 = x + ((i == 1 || i == 2) ? 1 : 0);
            int z0 = z + ((i == 0 || i == 1) ? 1 : 0);
            double distanceSq = Double.MAX_VALUE;

            for (RailMap rm : rms) {
                if (rm == null) return null;
                int index = rm.getNearlestPoint(SPLIT, x0, z0);
                if (index < 0) {
                    index = 0;
                }

                double[] rpos = rm.getRailPos(SPLIT, index);
                double dSq2 = NGTMath.getDistanceSq(x0, z0, rpos[1], rpos[0]);
                if (dSq2 < distanceSq) {
                    distanceSq = dSq2;

                    double height = rm.getRailHeight(SPLIT, index);
                    float yaw = rm.getRailRotation(SPLIT, index);
                    float cant = rm.getCant(SPLIT, index);
                    float yaw2 = (float) NGTMath.toDegrees(Math.atan2(rpos[1] - x0, rpos[0] - z0));
                    double len = Math.sqrt((rpos[1] - x0) * (rpos[1] - x0) + (rpos[0] - z0) * (rpos[0] - z0));
                    boolean dirFlag = NGTMath.wrapAngle(yaw2 - yaw) > 0.0F;
                    double h2 = NGTMath.sin(cant) * len * (dirFlag ? -1.0F : 1.0F);
                    // + defaultHeight - 0.0625 (ballast height above the rail; the marker no longer raises the rail as
                    // AppleExtended did). Collision bounds pass 0.0625, so they are unchanged.
                    fa[i] = (float) (height - (double) y + h2 + defaultHeight - 0.0625);
                }
            }
        }
        return fa;
    }

    public boolean isReberbSound() {
        TileEntityLargeRailCore core = this.getRailCore();
        if (core != null) {
            ResourceStateRail property = core.getResourceState();
            // 1.12 IBlockState#isOpaqueCube -> 1.20 isSolidRender
            if (!property.getBlockState().isSolidRender(this.getWorld(), this.getBlockPos())) {
                BlockState state = this.getWorld().getBlockState(this.getBlockPos().below());
                if (!state.isSolidRender(this.getWorld(), this.getBlockPos().below())) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void setPos(int x, int y, int z, int prevX, int prevY, int prevZ) {
        int difX = x - prevX;
        int difY = y - prevY;
        int difZ = z - prevZ;
        this.startPoint[0] += difX;
        this.startPoint[1] += difY;
        this.startPoint[2] += difZ;
        super.setPos(x, y, z, prevX, prevY, prevZ);
    }

    @Override
    public Object getTarget(Level world, int x, int y, int z) {
        return this.getRailCore();
    }

    @Override
    public boolean lock(Player player, String code) {
        return true;
    }

    @Override
    public boolean unlock(Player player, String code) {
        return true;
    }

    @Override
    public int getProhibitedAction() {
        return 1;
    }
}