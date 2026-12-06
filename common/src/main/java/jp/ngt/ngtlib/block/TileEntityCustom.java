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

import jp.ngt.ngtlib.util.NGTUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 1.12.2 NGT TileEntity base on a 1.20 {@link BlockEntity}.
 * <p>
 * NBT: subclasses keep the 1.12 {@link #readFromNBT} / {@link #writeToNBT} pair; {@link #load} /
 * {@link #saveAdditional} delegate to them. {@link #writeToNBT} writes {@code id/x/y/z} like 1.12
 * {@code TileEntity#writeInternal}, so explicit callers get the same compound as in 1.12.
 * Sync: the update tag is the full {@code writeToNBT} output and the client applies it with
 * {@code readFromNBT}, as 1.12 getUpdateTag / onDataPacket did.
 */
public class TileEntityCustom extends BlockEntity {
    public TileEntityCustom(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /**
     * port (perf, client, tw.com.c_trec.rtmr.render.retained): raised whenever {@link #load} applied data (update tag /
     * packet), part of the record signature; and the records of what the renderer drew (RetainedCache.Holder)
     */
    public int renderVersion;
    public Object retainedRender;

    /**
     * port (perf, retained renderer P3 multi-state): on the client the hash of the whole state after the data was applied
     * (what it would save), so data that brings it back to a state it had before (a signal back to an aspect) gives the
     * same value and the record kept for that state is found again; a counter on the server or when it cannot be written
     */
    private int renderStateHash() {
        if (this.level != null && this.level.isClientSide) {
            try {
                CompoundTag t = new CompoundTag();
                this.writeToNBT(t);
                return t.hashCode();
            } catch (RuntimeException e) {
                // (state the client cannot write: counted as new data)
            }
        }
        return this.renderVersion + 1;
    }

    /**
     * 1.12: moved the tile entity ({@code setPos(new BlockPos(x, y, z))}); subclasses shift their stored coordinates
     * by (x - prevX, ...). 1.20 block entity positions are final: NGTObject code creates the block entity at the new
     * position first, so the base part is a no-op when (x, y, z) is already the position.
     */
    public void setPos(int x, int y, int z, int prevX, int prevY, int prevZ) {
        BlockPos pos = this.getBlockPos();
        if (pos.getX() != x || pos.getY() != y || pos.getZ() != z) {
            // port (limitation): moving to another position needs a new block entity there (only MCTE did that)
            throw new UnsupportedOperationException("TileEntityCustom#setPos to another position is not supported on 1.20");
        }
    }

    public int getX() {
        return this.getBlockPos().getX();
    }

    public int getY() {
        return this.getBlockPos().getY();
    }

    public int getZ() {
        return this.getBlockPos().getZ();
    }

    /** 1.12 TileEntity#getPos */
    public BlockPos getPos() {
        return this.getBlockPos();
    }

    /** 1.12 TileEntity#getWorld */
    public Level getWorld() {
        return this.level;
    }

    /** 1.12 TileEntity#getBlockMetadata (the meta property of the current state) */
    public int getBlockMetadata() {
        return BlockUtil.getMetadata(this.getBlockState());
    }

    /** 1.12 TileEntity#getBlockType (the block at this position) */
    public net.minecraft.world.level.block.Block getBlockType() {
        return this.getBlockState().getBlock();
    }

    /** 1.12 TileEntity#markDirty */
    public void markDirty() {
        this.setChanged();
    }

    /*NBT******************************************************/

    /**
     * 1.12 TileEntity#readFromNBT (the 1.12 base also read x/y/z into pos; 1.20 positions are final): Forge's
     * "ForgeData" (getTileData, see ForgeTileData) and "ForgeCaps", here through BlockEntity#load, where Forge 1.20 /
     * the Fabric mixin read them
     */
    public void readFromNBT(CompoundTag nbt) {
        super.load(nbt);
    }

    /**
     * 1.12 TileEntity#writeToNBT (base: id, x, y, z, then Forge's "ForgeData" / "ForgeCaps" like 1.12 writeInternal,
     * here through BlockEntity#saveAdditional, where Forge 1.20 / the Fabric mixin write them). So the update tag, which
     * is this compound, carries getTileData to clients as 1.12 RTM tile entities did.
     */
    public CompoundTag writeToNBT(CompoundTag nbt) {
        ResourceLocation id = BlockEntityType.getKey(this.getType());
        if (id != null) {
            nbt.putString("id", id.toString());
        }
        nbt.putInt("x", this.worldPosition.getX());
        nbt.putInt("y", this.worldPosition.getY());
        nbt.putInt("z", this.worldPosition.getZ());
        super.saveAdditional(nbt);
        return nbt;
    }

    /**
     * Port helper for partially ported tile entities: keeps the 1.12 NBT that the ported code does not read
     * (without id/x/y/z), see {@link #writeLegacyData}.
     */
    protected static CompoundTag copyLegacyData(CompoundTag nbt) {
        CompoundTag copy = nbt.copy();
        copy.remove("id");
        copy.remove("x");
        copy.remove("y");
        copy.remove("z");
        return copy;
    }

    /** writes back the kept 1.12 NBT for every key the ported code did not write itself */
    protected static void writeLegacyData(CompoundTag nbt, CompoundTag legacyData) {
        for (String key : legacyData.getAllKeys()) {
            if (!nbt.contains(key)) {
                nbt.put(key, legacyData.get(key).copy());
            }
        }
    }

    /** BlockEntity#load runs in the base readFromNBT (1.12: TileEntity#readFromNBT read Forge's data) */
    @Override
    public void load(CompoundTag nbt) {
        this.readFromNBT(nbt);
        this.renderVersion = this.renderStateHash(); // port (perf): new data from the server, the drawing may differ (retained renderer)
        this.legacyCullBox = null; // port: BlockEntityCulling recomputes the culling box from the new data
    }

    /** BlockEntity#saveAdditional runs in the base writeToNBT (1.12: writeInternal wrote Forge's data) */
    @Override
    protected void saveAdditional(CompoundTag nbt) {
        this.writeToNBT(nbt);
    }

    /*Sync******************************************************/

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return this.writeToNBT(new CompoundTag());
    }

    protected void sendPacket() {
        if (this.level != null && !this.level.isClientSide) {
            BlockState state = this.level.getBlockState(this.getBlockPos());
            this.level.sendBlockUpdated(this.getBlockPos(), state, state, 0);
        }
    }

    /*Render******************************************************/
    /** 1.12 TileEntity#shouldRenderInPass (default: pass 0 only); the legacy TESR adapter renders pass 1 when true */
    public boolean shouldRenderInPass(int pass) {
        return pass == 0;
    }


    // used by tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer (shouldRender); getRenderBoundingBox: the 1.12
    // frustum test, done by tw.com.c_trec.rtmr.ngtlib.renderer.compat.BlockEntityCulling
    @Environment(EnvType.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return NGTUtil.getChunkLoadDistanceSq();
    }

    /** port: state of tw.com.c_trec.rtmr.ngtlib.renderer.compat.BlockEntityCulling (client only, never saved) */
    public AABB legacyCullBox;
    public long legacyCullBoxTime;
    public boolean legacyCullOffScreen;
    public int legacyCullFrame = -1;
    /** the same for the Iris shadow pass (port; see BlockEntityCulling#isVisible) */
    public int legacyCullShadowFrame = -1;

    /** 1.12 TileEntity.INFINITE_EXTENT_AABB */
    public static final AABB INFINITE_EXTENT_AABB = new AABB(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY,
            Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);

    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        return INFINITE_EXTENT_AABB;
    }
}
