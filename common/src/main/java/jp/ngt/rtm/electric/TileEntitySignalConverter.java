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

package jp.ngt.rtm.electric;

import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.io.NGTLog;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager.Ticket;
import tw.com.c_trec.rtmr.compat.world.ForgeChunkManager.Type;
import jp.ngt.rtm.world.IChunkLoader;
import jp.ngt.rtm.world.RTMChunkManager;
import net.minecraft.world.level.ChunkPos;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public abstract class TileEntitySignalConverter extends TileEntityCustom implements IProvideElectricity, ITickableTileEntity {
    protected ComparatorType comparator = ComparatorType.EQUAL;
    /**
     * 条件がtrueの時の信号強度
     */
    protected int signalOnTrue;
    /**
     * 条件がfalseの時の信号強度
     */
    protected int signalOnFalse;

    protected int signal;

    protected TileEntitySignalConverter(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        int index = nbt.getInt("comparatorIndex");
        ComparatorType type = ComparatorType.getType(index);
        int i0 = nbt.getInt("signal_0");
        int i1 = nbt.getInt("signal_1");
        this.setSignalProp(i0, i1, type);
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putInt("comparatorIndex", this.comparator.id);
        nbt.putInt("signal_0", this.signalOnTrue);
        nbt.putInt("signal_1", this.signalOnFalse);
        return nbt;
    }

    @Override
    public void update() {
    }

    public ComparatorType getComparator() {
        return this.comparator;
    }

    public int[] getSignalLevel() {
        return new int[]{this.signalOnTrue, this.signalOnFalse};
    }

    public void setSignalProp(int par1, int par2, ComparatorType par3) {
        this.signalOnTrue = par1;
        this.signalOnFalse = par2;
        this.comparator = par3;
        this.markDirty();
    }

    @Override
    public void markDirty() {
        super.markDirty();
        this.sendPacket();
    }

    /**
     * ブロックのRS出力レベル
     */
    public abstract int getRSOutput();

    @Override
    @Environment(EnvType.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return 256.0D;
    }

    /** 1.12 createTileEntity(meta) (BlockSignalConverter#createNewTileEntity) */
    public static TileEntitySignalConverter createTileEntity(int par1, BlockPos pos, BlockState state) {
        switch (SignalConverterType.getType(par1)) {
            case RSIn:
                return new TileEntitySC_RSIn(pos, state);
            case RSOut:
                return new TileEntitySC_RSOut(pos, state);
            case Increment:
                return new TileEntitySC_Increment(pos, state);
            case Decrement:
                return new TileEntitySC_Decrement(pos, state);
            case Wireless:
                return new TileEntitySC_Wireless(pos, state);
            default:
                return new TileEntitySC_RSIn(pos, state);
        }
    }

    public static class TileEntitySC_RSIn extends TileEntitySignalConverter {
        public TileEntitySC_RSIn(BlockPos pos, BlockState state) {
            super(NGTRegHandler.getTileEntityType(TileEntitySC_RSIn.class), pos, state);
        }

        @Override
        public int getRSOutput() {
            return 0;
        }

        @Override
        public int getElectricity() {
            //いずれかの面からRS入力がある場合
            for (Direction side : Direction.values()) {
                //getStrongPowerだと直接入力
                // 1.12 World#isSidePowered(pos.offset(side), side) -> Level#hasSignal
                if (this.level.hasSignal(this.getPos().relative(side), side)) {
                    return this.signalOnTrue;
                }
            }
            return this.signalOnFalse;
        }

        @Override
        public void setElectricity(int x, int y, int z, int level) {
            ;
        }
    }

    public static class TileEntitySC_RSOut extends TileEntitySignalConverter {
        public TileEntitySC_RSOut(BlockPos pos, BlockState state) {
            super(NGTRegHandler.getTileEntityType(TileEntitySC_RSOut.class), pos, state);
        }

        @Override
        public int getRSOutput() {
            return this.signal == 1 ? 15 : 0;//signalはフラグ代わり
        }

        @Override
        public int getElectricity() {
            return 0;
        }

        @Override
        public void setElectricity(int x, int y, int z, int level) {
            int i0 = -1;
            switch (this.comparator) {
                case EQUAL:
                    i0 = (level == this.signalOnTrue) ? 1 : 0;
                    break;
                case GREATER_EQUAL:
                    i0 = (level >= this.signalOnTrue) ? 1 : 0;
                    break;
                case GREATER_THAN:
                    i0 = (level > this.signalOnTrue) ? 1 : 0;
                    break;
                case LESS_EQUAL:
                    i0 = (level <= this.signalOnTrue) ? 1 : 0;
                    break;
                case LESS_THAN:
                    i0 = (level < this.signalOnTrue) ? 1 : 0;
                    break;
                case NOT_EQUAL:
                    i0 = (level != this.signalOnTrue) ? 1 : 0;
                    break;
                default:
                    break;
            }

            if (i0 >= 0 && i0 != this.signal) {
                this.signal = i0;
                this.level.updateNeighborsAt(this.getPos(), this.getBlockState().getBlock());
            }
        }
    }

    public static class TileEntitySC_Increment extends TileEntitySignalConverter {
        public TileEntitySC_Increment(BlockPos pos, BlockState state) {
            super(NGTRegHandler.getTileEntityType(TileEntitySC_Increment.class), pos, state);
        }

        @Override
        public int getRSOutput() {
            return 0;
        }

        @Override
        public int getElectricity() {
            return this.signal;
        }

        @Override
        public void setElectricity(int x, int y, int z, int level) {
            this.signal = level > 0 ? ++level : 0;
        }
    }

    public static class TileEntitySC_Decrement extends TileEntitySignalConverter {
        public TileEntitySC_Decrement(BlockPos pos, BlockState state) {
            super(NGTRegHandler.getTileEntityType(TileEntitySC_Decrement.class), pos, state);
        }

        @Override
        public int getRSOutput() {
            return 0;
        }

        @Override
        public int getElectricity() {
            return this.signal;
        }

        @Override
        public void setElectricity(int x, int y, int z, int level) {
            this.signal = level > 1 ? --level : level;
        }
    }

    /**
     * port: the chunk loader uses {@link ForgeChunkManager} (1.20 region tickets). 1.12 validate / invalidate are 1.20
     * clearRemoved / setRemoved; setRemoved is also called when the chunk unloads (1.12 onChunkUnload kept the
     * ticket), which only happens once the ticket is gone anyway (the loader forces its own chunk).
     */
    public static class TileEntitySC_Wireless extends TileEntitySignalConverter implements IChunkLoader {
        private static Map<Integer, List<TileEntitySC_Wireless>> ADAPTER_MAP = new HashMap<Integer, List<TileEntitySC_Wireless>>();

        private int prevChannel = 0;

        public TileEntitySC_Wireless(BlockPos pos, BlockState state) {
            super(NGTRegHandler.getTileEntityType(TileEntitySC_Wireless.class), pos, state);
            List<TileEntitySC_Wireless> list = this.getList(this.prevChannel);
            list.add(this);
        }

        private List<TileEntitySC_Wireless> getList(int par1) {
            List<TileEntitySC_Wireless> list = ADAPTER_MAP.get(par1);
            if (list == null) {
                list = new ArrayList<TileEntitySC_Wireless>();
                ADAPTER_MAP.put(par1, list);
            }
            return list;
        }

        private void updateAntennaList() {
            List<TileEntitySC_Wireless> list = this.getList(this.prevChannel);
            if (list.contains(this)) {
                list.remove(this);
            }

            List<TileEntitySC_Wireless> list2 = this.getList(this.getChannel());
            list2.add(this);
            this.prevChannel = this.getChannel();
        }

        @Override
        public void update() {
            super.update();

            if (!this.level.isClientSide) {
                this.updateChunks();
            }
        }

        @Override
        public void setRemoved() {
            super.setRemoved();
            if (this.level != null && !this.level.isClientSide) {
                this.releaseTicket();
            }
        }

        @Override
        public void clearRemoved() {
            super.clearRemoved();

            if (this.level != null && !this.level.isClientSide) {
                this.updateChunks();
            }
        }

        public int getChannel() {
            return this.signalOnTrue;
        }

        public int getChunkLoadRange() {
            return this.signalOnFalse;
        }

        @Override
        public void setSignalProp(int par1, int par2, ComparatorType par3) {
            super.setSignalProp(par1, par2, par3);
            if (this.level == null || !this.level.isClientSide) {
                this.updateAntennaList();
            }
        }

        @Override
        public int getRSOutput() {
            return 0;
        }

        @Override
        public int getElectricity() {
            return this.signal;
        }

        @Override
        public void setElectricity(int x, int y, int z, int level) {
            List<TileEntitySC_Wireless> list = this.getList(this.getChannel());
            for (TileEntitySC_Wireless tile : list) {
                tile.setWirelessSignal(this.getPos().getX(), this.getPos().getY(), this.getPos().getZ(), level);
            }
        }

        private void setWirelessSignal(int x, int y, int z, int level) {
            this.signal = level;
        }

        //**ChunkLoader*******************************************************************************/

        private Ticket ticket;
        private final Set<ChunkPos> loadedChunks = new HashSet<>();
        private boolean finishSetup;

        /**
         * ServerTickごとに呼び出し
         */
        private void updateChunks() {
            if (this.isChunkLoaderEnable()) {
                this.forceChunkLoading();
            } else {
                this.releaseTicket();
            }
        }

        @Override
        public boolean isChunkLoaderEnable() {
            return this.getChunkLoadRange() > 0;
        }

        private void releaseTicket() {
            this.loadedChunks.clear();
            if (this.ticket != null) {
                ForgeChunkManager.releaseTicket(this.ticket);
                this.ticket = null;
            }
        }

        private boolean requestTicket() {
            Ticket chunkTicket = RTMChunkManager.INSTANCE.getNewTicket(this.level, Type.NORMAL);
            if (chunkTicket != null) {
                int depth = this.getChunkLoadRange();
                chunkTicket.getModData();
                chunkTicket.setChunkListDepth(depth);
                RTMChunkManager.writeData(chunkTicket, this);
                this.setChunkTicket(chunkTicket);
                return true;
            }
            NGTLog.debug("[RTM] Failed to get ticket (Chunk Loader)");
            return false;
        }

        @Override
        public void setChunkTicket(Ticket par1) {
            if (this.ticket != par1) {
                ForgeChunkManager.releaseTicket(this.ticket);
            }
            this.ticket = par1;
            this.finishSetup = false;
        }

        @Override
        public void forceChunkLoading() {
            int cX = this.getPos().getX() >> 4;
            int cZ = this.getPos().getZ() >> 4;
            this.forceChunkLoading(cX, cZ);
        }

        @Override
        public void forceChunkLoading(int x, int z) {
            if (!this.level.isClientSide) {
                if (this.ticket == null) {
                    if (!this.requestTicket()) {
                        return;
                    }
                }

                if (!this.finishSetup) {
                    this.setupChunks(x, z);
                    this.finishSetup = true;
                }

                for (ChunkPos chunk : this.loadedChunks) {
                    ForgeChunkManager.forceChunk(this.ticket, chunk);
                    //ForgeChunkManager.reorderChunk(this.ticket, chunk);//並び替え
                }
                ChunkPos myChunk = new ChunkPos(x, z);//省くと機能しない
                ForgeChunkManager.forceChunk(this.ticket, myChunk);
            }
        }

        private void setupChunks(int xChunk, int zChunk) {
            int range = this.getChunkLoadRange();
            RTMChunkManager.INSTANCE.getChunksAround(this.loadedChunks, xChunk, zChunk, range);
        }
    }

    /**
     * "==", ">", ">=", "<", "<=", "!="
     */
    public enum ComparatorType {
        EQUAL(0, "=="),
        GREATER_THAN(1, ">"),
        GREATER_EQUAL(2, ">="),
        LESS_THAN(3, "<"),
        LESS_EQUAL(4, "<="),
        NOT_EQUAL(5, "!=");

        public final byte id;
        public final String operator;

        private ComparatorType(int par1, String par2) {
            this.id = (byte) par1;
            this.operator = par2;
        }

        public static ComparatorType getType(int par1) {
            for (ComparatorType type : ComparatorType.values()) {
                if (type.id == par1) {
                    return type;
                }
            }
            return EQUAL;
        }
    }
}
