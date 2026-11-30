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

import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.msims.MSIMS;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

public class TileEntityStation extends TileEntityCustom {
    private String stationName;
    public int maxHeight;
    /** KaizPatchX behavior (user decision 2026-11-11): K TileEntityStation width / height / depth (station frame size) */
    public int width = 8, height = 3, depth = 8;

    public TileEntityStation(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityStation.class), pos, state);
        this.stationName = String.format("default_%d", System.currentTimeMillis());
    }

    /**
     * NBT: AppleExtended "station_name" (1.12) and KaizPatchX "StationName" (1.7.10) are both read (the 1.12 key first)
     * and both written, so the station keeps its name in either version's world.
     * KaizPatchX behavior (user decision 2026-11-11): K's "Width" / "Height" / "Depth" (int) are read and written; a
     * station saved without them (1.12, plain 1.7.10 RTM) keeps the defaults 8 / 3 / 8 (K would read 0).
     */
    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.setName(nbt.contains("station_name") ? nbt.getString("station_name") : nbt.getString("StationName"));
        if (nbt.contains("Width")) {
            this.width = nbt.getInt("Width");
        }
        if (nbt.contains("Height")) {
            this.height = nbt.getInt("Height");
        }
        if (nbt.contains("Depth")) {
            this.depth = nbt.getInt("Depth");
        }
        this.sendPacket();
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putString("station_name", this.stationName);
        nbt.putString("StationName", this.stationName);
        nbt.putInt("Width", this.width);
        nbt.putInt("Height", this.height);
        nbt.putInt("Depth", this.depth);
        return nbt;
    }

    /** KaizPatchX behavior (user decision 2026-11-11): K TileEntityStation#setData (PacketStationData on the server) */
    public void setData(CompoundTag nbt) {
        this.readFromNBT(nbt);
        this.sendPacket();
        this.markDirty();
    }

    public String getName() {
        return this.stationName;
    }

    public void setName(String par1) {
        this.stationName = par1;
        this.markDirty();
        MSIMS.INSTANCE.add(this);
    }

    public void checkHeight() {
        BlockPos pos = this.getPos();
        // 1.12 World#getHeight(pos) (light-opacity height map) -> closest 1.20 height map: MOTION_BLOCKING
        this.maxHeight = this.getWorld().getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - pos.getY();
    }

    @Override
    @Environment(EnvType.CLIENT)
    public double getMaxRenderDistanceSquared() {
        return Double.POSITIVE_INFINITY;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        return INFINITE_EXTENT_AABB;
    }
}
