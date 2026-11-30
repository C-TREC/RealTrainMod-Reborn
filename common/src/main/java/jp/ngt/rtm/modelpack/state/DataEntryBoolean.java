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

public final class DataEntryBoolean extends DataEntry<Boolean> {
    public DataEntryBoolean(Boolean value, int flag) {
        super(value, flag);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        this.data = nbt.getBoolean("Data");
    }

    @Override
    public void writeToNBT(CompoundTag nbt) {
        nbt.putBoolean("Data", this.data);
        nbt.putString("Type", this.getType().key);
    }

    @Override
    public DataType getType() {
        return DataType.BOOLEAN;
    }

    @Override
    public String toString() {
        return this.data.toString();
    }
}