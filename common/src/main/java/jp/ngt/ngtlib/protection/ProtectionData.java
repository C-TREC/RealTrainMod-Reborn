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

package jp.ngt.ngtlib.protection;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;

/**
 * 1.12 WorldSavedData "ProtectedObjects": overworld data/ProtectedObjects.dat, same file name and NBT layout
 * (root "data" / "Objects"), so 1.12 world data is read unchanged.
 */
public class ProtectionData extends SavedData {
    private Map<String, CompoundTag> protectedObjs = new HashMap<String, CompoundTag>();

    public ProtectionData(String par1) {
        super();
        this.setDirty(); // 1.12 markDirty()
    }

    /** 1.12 World#loadData(ProtectionData.class, name) / new ProtectionData(name) as a 1.20 SavedData factory */
    public static tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory<ProtectionData> factory(String name) {
        return new tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory<>(() -> new ProtectionData(name), nbt -> {
            ProtectionData data = new ProtectionData(name);
            data.readFromNBT(nbt);
            return data;
        }, null);
    }

    public void readFromNBT(CompoundTag nbt) {
        ListTag tagList = nbt.getList("Objects", 10);
        for (int i = 0; i < tagList.size(); ++i) {
            CompoundTag tagElement = tagList.getCompound(i);
            String objName = tagElement.getString("ObjName");
            this.protectedObjs.put(objName, tagElement);
        }
    }

    @Override
    public CompoundTag save(CompoundTag nbt) {
        return this.writeToNBT(nbt);
    }

    public CompoundTag writeToNBT(CompoundTag nbt) {
        ListTag tagList = new ListTag();
        Iterator iterator = this.protectedObjs.entrySet().iterator();
        while (iterator.hasNext()) {
            Entry<String, CompoundTag> entry = (Entry<String, CompoundTag>) iterator.next();
            CompoundTag tagElement = entry.getValue();
            tagElement.putString("ObjName", entry.getKey());
            tagList.add(tagElement);
        }
        nbt.put("Objects", tagList);
        return nbt;
    }

    public boolean hasObject(String id) {
        return this.protectedObjs.containsKey(id);
    }

    public CompoundTag getObject(String id) {
        return this.protectedObjs.get(id);
    }

    public void setObject(String id, CompoundTag data) {
        this.protectedObjs.put(id, data);
        this.setDirty();
    }

    public void removeObject(String id) {
        this.protectedObjs.remove(id);
        this.setDirty();
    }

    public Map<String, CompoundTag> getDatas() {
        return this.protectedObjs;
    }
}
