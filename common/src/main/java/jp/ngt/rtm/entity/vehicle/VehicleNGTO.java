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

package jp.ngt.rtm.entity.vehicle;

import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.renderer.GLObject;
import net.minecraft.nbt.CompoundTag;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import org.jetbrains.annotations.Nullable;

public final class VehicleNGTO {
    /**
     * TileEntityMMでの一時保存時はnull
     */
    @Nullable
    public final NGTObject ngto;
    public final float scale;
    public final float offsetX, offsetY, offsetZ;
    public float riderPosX, riderPosY, riderPosZ;
    public int type;

    @Environment(EnvType.CLIENT)
    public GLObject[] glLists;

    public VehicleNGTO(@Nullable NGTObject par1, float par2, float par3, float par4, float par5) {
        this.ngto = par1;
        this.offsetX = par2;
        this.offsetY = par3;
        this.offsetZ = par4;
        this.scale = par5;
    }

    public CompoundTag writeToNBT() {
        CompoundTag nbt = new CompoundTag();
        nbt.putFloat("OffsetX", this.offsetX);
        nbt.putFloat("OffsetY", this.offsetY);
        nbt.putFloat("OffsetZ", this.offsetZ);
        nbt.putFloat("RiderPosX", this.riderPosX);
        nbt.putFloat("RiderPosY", this.riderPosY);
        nbt.putFloat("RiderPosZ", this.riderPosZ);
        nbt.putFloat("Scale", this.scale);
        nbt.putInt("Type", this.type);
        if (this.ngto != null) {
            nbt.put("NGTO", this.ngto.writeToNBT());
        }
        return nbt;
    }

    public static VehicleNGTO readFromNBT(CompoundTag nbt, boolean allowNullNGTO) {
        float ox = nbt.getFloat("OffsetX");
        float oy = nbt.getFloat("OffsetY");
        float oz = nbt.getFloat("OffsetZ");
        float sc = nbt.getFloat("Scale");
        NGTObject ngto = null;
        if (nbt.contains("NGTO")) {
            ngto = NGTObject.readFromNBT(nbt.getCompound("NGTO"));
        }

        VehicleNGTO obj = new VehicleNGTO(ngto, ox, oy, oz, sc);
        obj.riderPosX = nbt.getFloat("RiderPosX");
        obj.riderPosY = nbt.getFloat("RiderPosY");
        obj.riderPosZ = nbt.getFloat("RiderPosZ");
        obj.type = nbt.getInt("Type");
        return (allowNullNGTO || ngto != null) ? obj : null;
    }
}