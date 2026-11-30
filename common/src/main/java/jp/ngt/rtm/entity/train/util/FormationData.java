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

package jp.ngt.rtm.entity.train.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 1.12 WorldSavedData "rtm_formations" (data/rtm_formations.dat, root {"data": {Formations: [...]}}): same file and
 * format as a 1.20 SavedData.
 */
public final class FormationData extends SavedData {
    public FormationData(String name) {
        super();
    }

    public static tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory<FormationData> factory(String name) {
        return new tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory<>(() -> new FormationData(name), nbt -> {
            FormationData data = new FormationData(name);
            data.readFromNBT(nbt);
            return data;
        }, null);
    }

    public void readFromNBT(CompoundTag nbt) {
        ListTag tagList = nbt.getList("Formations", 10);
        for (int i = 0; i < tagList.size(); ++i) {
            CompoundTag tag = tagList.getCompound(i);
            Formation formation = Formation.readFromNBT(tag, false);
            //登録はFormationコンストラクタで行ってる
        }
    }

    @Override
    public CompoundTag save(CompoundTag nbt) {
        ListTag tagList = new ListTag();
        for (Formation formation : FormationManager.getInstance().getFormations().values()) {
            CompoundTag tag = new CompoundTag();
            formation.writeToNBT(tag, false);
            tagList.add(tag);
        }
        nbt.put("Formations", tagList);
        return nbt;
    }

    public void markDirty() {
        this.setDirty();
    }
}
