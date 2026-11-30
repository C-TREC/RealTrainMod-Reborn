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

package jp.ngt.rtm.modelpack.state;

import jp.ngt.ngtlib.math.Vec3;
import net.minecraft.nbt.CompoundTag;

public abstract class DataEntry<T> {
    protected T data;
    public final int flag;

    public DataEntry(T value, int flag) {
        this.data = value;
        this.flag = flag;
    }

    public abstract void readFromNBT(CompoundTag nbt);

    public abstract void writeToNBT(CompoundTag nbt);

    public abstract DataType getType();

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K DataEntry#getTypeName, the type used in DataMap strings
     * ("List&lt;Int&gt;" for lists, {@link DataType#key} for every other type).
     */
    public String getTypeName() {
        return this.getType().key;
    }

    public T get() {
        return this.data;
    }

    public static DataEntry getEntry(String type, String data, int flag) {
        // KaizPatchX behavior (user decision 2026-11-11): K DataEntry.getEntry list handling ("List<X>", then "List")
        DataType listElementType = DataEntryList.elementTypeFromTypeName(type);
        if (listElementType != null) {
            return DataEntryList.fromString(data, listElementType, flag);
        }
        DataType dType = DataType.getType(type);

        if (dType == DataType.INT) {
            int i = data.isEmpty() ? 0 : Integer.valueOf(data);
            return new DataEntryInt(i, flag);
        } else if (dType == DataType.DOUBLE) {
            double d = data.isEmpty() ? 0.0D : Double.valueOf(data);
            return new DataEntryDouble(d, flag);
        } else if (dType == DataType.BOOLEAN) {
            boolean f = data.isEmpty() ? false : Boolean.valueOf(data);
            return new DataEntryBoolean(f, flag);
        } else if (dType == DataType.STRING) {
            return new DataEntryString(data, flag);
        } else if (dType == DataType.VEC) {
            Vec3 vec = DataEntryVec.fromString(data);
            return new DataEntryVec(vec, flag);
        } else if (dType == DataType.HEX) {
            int i = data.isEmpty() ? 0 : Integer.decode(data);
            return new DataEntryHex(i, flag);
        } else if (dType == DataType.LIST) {
            // KaizPatchX behavior (user decision 2026-11-11): K DataEntry.getEntry, "List" without element type
            return DataEntryList.fromString(data, DataType.STRING, flag);
        }
        return null;
    }

    @Override
    public String toString() {
        return data.toString();
    }
}