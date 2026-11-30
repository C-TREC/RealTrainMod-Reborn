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

package jp.ngt.mcte.world;

import tw.com.c_trec.rtmr.mcte.world.MiniatureServerLevel;

import jp.ngt.mcte.MCTE;
import jp.ngt.mcte.block.BlockPort;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.world.NGTWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

/**
 * The world inside a miniature block (1.12: a fake World that simulated the redstone of the stored blocks).
 * <p>
 * port: {@link NGTWorld} is a LevelAccessor, not a Level; on the server the vanilla block logic runs against
 * {@link #getMiniatureLevel()}, a {@link MiniatureServerLevel} view of this world (1.20 neighborChanged / tick / triggerEvent /
 * block entity tickers take a Level / ServerLevel). The 1.12 rules are kept: a block write goes into the NGTObject
 * and notifies the six neighbours (always, whatever the flags; no onPlace / onRemove, as the 1.12 MCTEWorld wrote
 * past the chunk), the observers next to it and the comparators reading it; scheduled ticks use the 1.12 list (due
 * ticks in insertion order, "pending" = any tick at that position); block events run at once; the tile entities of
 * the miniature tick with the miniature as their level. The client keeps the plain NGTWorld (no simulation; 1.12
 * ticked the miniature on the server only).
 */
public class MCTEWorld extends NGTWorld {
    public boolean updated;
    private long tickCount;
    private List<BUEntry> updateList = new ArrayList<BUEntry>();
    private Map<BlockPos, Runnable> tickables = new LinkedHashMap<>();
    /** the ServerLevel view (server only); null on the client or after a failure */
    private MiniatureServerLevel level;
    private boolean failed;

    public MCTEWorld(Level par1, NGTObject par2, int x2, int y2, int z2) {
        super(par1, par2, x2, y2, z2);
        this.initWorld();
    }

    public MCTEWorld(Level par1, NGTObject par2) {
        super(par1, par2);
        this.initWorld();
    }

    protected void initWorld() {
        this.updated = true;
        if (this.world instanceof ServerLevel) {
            try {
                this.level = MiniatureServerLevel.create(this);
            } catch (Throwable e) {
                this.fail("creating the miniature level", e);
            }
        }
        for (int i = 0; i < this.blockObject.xSize; ++i) {
            for (int j = 0; j < this.blockObject.ySize; ++j) {
                for (int k = 0; k < this.blockObject.zSize; ++k) {
                    BlockPos pos = new BlockPos(i, j, k);
                    BlockEntity tileEntity = this.getBlockEntity(pos);
                    if (tileEntity != null) {
                        this.setTileEntity(pos, tileEntity);
                    }
                }
            }
        }
    }

    /** the ServerLevel the block logic of this miniature runs against (null on the client / after a failure) */
    public Level getMiniatureLevel() {
        return this.level;
    }

    /** 1.12 TileEntity#setWorld(this): the tile entities of a simulated miniature live in it */
    @Override
    protected Level getTileEntityLevel() {
        return this.level != null ? this.level : super.getTileEntityLevel(); // client: the Level view of NGTWorld
    }

    private void fail(String what, Throwable e) {
        if (!this.failed) {
            this.failed = true;
            MCTE.LOGGER.warn("[MCTE] miniature at {}, {}, {}: {} failed, its blocks are no longer simulated", this.posX, this.posY, this.posZ, what, e);
        }
        this.level = null;
        this.updateList.clear();
        this.tickables.clear();
    }

    /** 1.12 setBlockState (server only) */
    @Override
    public boolean setBlock(BlockPos pos, BlockState newState, int flags, int recursionLeft) {
        if (!this.isClientSide()) {
            BlockState oldState = this.getBlockState(pos);
            if (super.setBlock(pos, newState, flags, recursionLeft)) {
                if (oldState.getBlock() != newState.getBlock()) {
                    // port: 1.12 kept (and ticked) the tile entity of a replaced block; dropped here
                    this.removeTileEntity(pos.immutable());
                }
                this.notifyNeighborsRespectDebug(pos, newState);
                // 1.12: miniature.getUpdatePacket() (creates the packet, sends nothing)
                this.updated = true;
                return true;
            }
        }
        return false;
    }

    /**
     * 1.12 World#notifyNeighborsRespectDebug(pos, block, true): neighborChanged of the six neighbours and the
     * observers next to pos (1.12 updateObservingBlocksAt; 1.20 observers react to a shape update), and of the
     * 1.12 setBlockState, the comparators reading pos (updateComparatorOutputLevel)
     */
    private void notifyNeighborsRespectDebug(BlockPos pos, BlockState newState) {
        Block block = newState.getBlock();
        MiniatureServerLevel lv = this.level;
        if (lv == null) {
            if (this.failed) {
                return;
            }
            // no simulation (no ServerLevel): only the MCTE port blocks
            for (Direction dir : Direction.values()) {
                BlockPos p = pos.relative(dir);
                if (this.blockObject.isValidPos(p.getX(), p.getY(), p.getZ()) && this.getBlockState(p).getBlock() instanceof BlockPort port) {
                    port.onMiniatureNeighborChanged(this, p);
                }
            }
            return;
        }
        try {
            lv.updateNeighborsAt(pos, block);
            for (Direction dir : Direction.values()) {
                BlockPos p = pos.relative(dir);
                BlockState state = this.getBlockState(p);
                if (state.getBlock() instanceof ObserverBlock) {
                    BlockState updated = state.updateShape(dir.getOpposite(), newState, lv, p, pos);
                    if (updated != state) {
                        this.setBlock(p, updated, 2, 511);
                    }
                }
            }
            if (newState.hasAnalogOutputSignal()) {
                lv.updateNeighbourForOutputSignal(pos, block);
            }
        } catch (Throwable e) {
            this.fail("a block update", e);
        }
    }

    /** 1.12 World#getStrongPower(pos): the highest direct signal into pos */
    public int getStrongPower(BlockPos pos) {
        int i = 0;
        for (Direction dir : Direction.values()) {
            BlockPos p = pos.relative(dir);
            int j = this.getBlockState(p).getDirectSignal(this, p, dir);
            if (j > i) {
                i = j;
            }
            if (i >= 15) {
                return i;
            }
        }
        return i;
    }

    public void setTileEntity(BlockPos pos, BlockEntity tileEntity) {
        MiniatureServerLevel lv = this.level;
        if (lv != null) {
            tileEntity.setLevel(lv);
        }
        this.worldTileEntities.put(pos, tileEntity);
        this.tickables.remove(pos);
        if (lv == null) {
            return;
        }
        if (tileEntity instanceof ITickableTileEntity) {
            // 1.12 ITickable#update
            this.tickables.put(pos, ((ITickableTileEntity) tileEntity)::update);
        } else {
            // 1.12 vanilla ITickable tile entities: 1.20 block entity tickers
            BlockEntityTicker<BlockEntity> ticker = getTicker(this.getBlockState(pos), lv, tileEntity);
            if (ticker != null) {
                this.tickables.put(pos, () -> {
                    if (!tileEntity.isRemoved()) {
                        ticker.tick(lv, tileEntity.getBlockPos(), tileEntity.getBlockState(), tileEntity);
                    }
                });
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static BlockEntityTicker<BlockEntity> getTicker(BlockState state, Level level, BlockEntity tile) {
        if (!state.hasBlockEntity() || !tile.getType().isValid(state)) {
            return null;
        }
        return state.getTicker(level, (BlockEntityType<BlockEntity>) tile.getType());
    }

    public void removeTileEntity(BlockPos pos) {
        this.worldTileEntities.remove(pos);
        this.tickables.remove(pos);
    }

    public void scheduleUpdate(BlockPos pos, Block blockIn, int delay) {
        this.updateBlockTick(pos, blockIn, delay, 0);
    }

    public void updateBlockTick(BlockPos pos, Block block, int delay, int priority) {
        this.updateList.add(new BUEntry(pos.getX(), pos.getY(), pos.getZ(), block,
                (long) delay + this.getTotalWorldTime(), priority));
    }

    /** port: 1.12 liquids used the block tick list; 1.20 fluid ticks go into the same list */
    public void updateFluidTick(BlockPos pos, Fluid fluid, int delay, int priority) {
        this.updateList.add(new BUEntry(pos.getX(), pos.getY(), pos.getZ(), fluid,
                (long) delay + this.getTotalWorldTime(), priority));
    }

    /** 1.12 isBlockTickPending: any tick at pos, whatever the block */
    public boolean isBlockTickPending(BlockPos pos, Block blockType) {
        return this.isTickPending(pos, blockType);
    }

    public boolean isTickPending(BlockPos pos, Object type) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        for (int i = 0; i < this.updateList.size(); ++i) {
            BUEntry entry = this.updateList.get(i);
            if (entry.x == x && entry.y == y && entry.z == z) {
                return true;
            }
        }
        return false;
    }

    public long getTotalWorldTime() {
        return this.tickCount;
    }

    //TileEntity.update()から呼ぶ
    public void tick() {
        ++this.tickCount;
        if (this.level == null) {
            // client / failed: no block logic
            this.updateList.clear();
            return;
        }
        try {
            this.tickUpdates(false);
            this.updateEntities();
        } catch (Throwable e) {
            this.fail("a miniature tick", e);
        }
    }

    public boolean tickUpdates(boolean flag) {
        if (!this.updateList.isEmpty()) {
            List<BUEntry> delList = new ArrayList<BUEntry>();
            for (int i = 0; i < this.updateList.size() && this.level != null; ++i) {
                BUEntry entry = this.updateList.get(i);
                if (this.getTotalWorldTime() >= entry.time) {
                    BlockPos pos = new BlockPos(entry.x, entry.y, entry.z);
                    if (entry.type instanceof Fluid fluid) {
                        FluidState fluidState = this.getFluidState(pos);
                        if (fluidState.getType() == fluid) {
                            fluidState.tick(this.level, pos);
                            this.syncFlag = true;
                        }
                    } else {
                        BlockState state = this.getBlockState(pos);
                        if (state.getBlock() == entry.type) {
                            // 1.12 state.getBlock().updateTick(this, pos, state, rand)
                            state.tick(this.level, pos, this.getRandom());
                            this.syncFlag = true;
                        }
                    }
                    delList.add(entry);
                }
            }
            this.updateList.removeAll(delList);
        }
        return true;
    }

    private boolean syncFlag = false;

    public boolean needsSync() {
        boolean flag = this.syncFlag;
        this.syncFlag = false;
        return flag;
    }

    /**
     * 1.12: update() of the ticking tile entities inside the miniature (their world was this MCTEWorld).
     * port: iterates a copy (1.12 threw a ConcurrentModificationException when an update added / removed a tile
     * entity, e.g. a moving piston)
     */
    public void updateEntities() {
        if (this.tickables.isEmpty()) {
            return;
        }
        for (Entry<BlockPos, Runnable> entry : new ArrayList<>(this.tickables.entrySet())) {
            if (this.level == null) {
                return;
            }
            entry.getValue().run();
        }
    }

    /**
     * 出力ポートに信号が入った
     */
    public void onPortChanged(int x, int y, int z) {
        //this.world.notifyBlockOfStateChange(new BlockPos(this.posX, this.posY, this.posZ), MCTE.miniature);
        this.world.updateNeighborsAt(new BlockPos(this.posX, this.posY, this.posZ), MCTE.miniature);
    }

    private class BUEntry {
        public final long time;
        public final int x, y, z;
        /** a Block (1.12) or a Fluid (port) */
        public final Object type;
        public final int priority;

        public BUEntry(int p2, int p3, int p4, Object pType, long pTime, int pPriority) {
            this.x = p2;
            this.y = p3;
            this.z = p4;
            this.type = pType;
            this.time = pTime;
            this.priority = pPriority;
        }
    }
}
