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

import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

public final class FormationEntry implements Comparable<FormationEntry> {
    public final EntityTrainBase train;
    public byte entryId;
    public byte dir;

    private float mileage;
    private byte jointCount = -1;

    /**
     * @param par1 車両
     * @param par2 位置
     * @param par3 向き
     */
    public FormationEntry(EntityTrainBase par1, int par2, int par3) {
        this.train = par1;
        this.entryId = (byte) par2;
        this.dir = (byte) par3;
    }

    public static FormationEntry readFromNBT(CompoundTag nbt) {
        int trainId = nbt.getInt("TrainId");
        byte pos = nbt.getByte("EntryPos");
        byte dir = nbt.getByte("EntryDir");
        while (NGTUtil.getClientWorld() == null || NGTUtilClient.getMinecraft().player == null)//タイミングによってはnull
        {
            try {
                Thread.sleep(200L);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
        Level world = NGTUtil.getClientWorld();
        EntityTrainBase entity = (EntityTrainBase) world.getEntity(trainId);
        if (entity == null) {
            return null;
        }
        return new FormationEntry(entity, pos, dir);
    }

    public void writeToNBT(CompoundTag nbt) {
        nbt.putInt("TrainId", this.train.getId());
        nbt.putByte("EntryPos", this.entryId);
        nbt.putByte("EntryDir", this.dir);
    }

    /**
     * 編成データ更新(Entity側も)
     *
     * @param par1
     * @param i    位置
     */
    public void updateFormationData(Formation par1, int i) {
        this.entryId = (byte) i;
        this.train.setFormation(par1);
    }

    @Override
    public int compareTo(FormationEntry obj) {
        return this.entryId - obj.entryId;
    }
}