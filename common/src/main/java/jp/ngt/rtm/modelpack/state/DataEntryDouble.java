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

import net.minecraft.nbt.CompoundTag;

public final class DataEntryDouble extends DataEntry<Double> {
    public DataEntryDouble(Double value, int flag) {
        super(value, flag);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        this.data = nbt.getDouble("Data");
    }

    @Override
    public void writeToNBT(CompoundTag nbt) {
        nbt.putDouble("Data", this.data);
        nbt.putString("Type", this.getType().key);
    }

    @Override
    public DataType getType() {
        return DataType.DOUBLE;
    }

    @Override
    public String toString() {
        return this.data.toString();
    }
}