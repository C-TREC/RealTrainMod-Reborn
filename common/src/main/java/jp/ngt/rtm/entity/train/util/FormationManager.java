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

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.Map;

public final class FormationManager {
    private static final String SAVE_NAME = "rtm_formations";

    private final boolean isRemote;
    private FormationData saveData;
    private final Map<Long, Formation> formationMap = new HashMap<Long, Formation>();

    public FormationManager(boolean par1) {
        this.isRemote = par1;
    }

    public static FormationManager getInstance() {
        return RTMCore.proxy.getFormationManager();
    }

    public void loadData(Level world) {
        // port: 1.12 dimension 0 = overworld; world.loadData / setData = the overworld data storage
        if (world instanceof ServerLevel && world.dimension() == Level.OVERWORLD) {
            FormationData data = tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory.computeIfAbsent(((ServerLevel) world).getDataStorage(), FormationData.factory(SAVE_NAME), SAVE_NAME);
            this.saveData = data;
        }
    }

    public Map<Long, Formation> getFormations() {
        return this.formationMap;
    }

    public Formation getFormation(long id) {
        return this.formationMap.get(id);
    }

    public void setFormation(long id, Formation formation) {
        this.formationMap.put(id, formation);
        if (!this.isRemote && this.saveData != null)//NBT読み込み時に、先に編成登録が行われるため
        {
            this.saveData.markDirty();
        }
    }

    public void removeFormation(long id) {
        this.formationMap.remove(id);
        if (!this.isRemote && this.saveData != null) {
            this.saveData.markDirty();
        }
        //パケット送る
    }

    /** KaizPatchX FormationManager#clearFormations ("/rtm delAllTrain", user decision 2026-11-12: K) */
    public int clearFormations() {
        int count = this.formationMap.size();
        this.formationMap.clear();
        if (!this.isRemote && this.saveData != null) {
            this.saveData.markDirty();
        }
        //パケット送る
        return count;
    }

    //TickEventから呼び出し
	/*@Deprecated
	public void updateFormations(Level world)
	{
		for(Entry<Long, Formation> entry : this.formationMap.entrySet())
		{
			if(!entry.getValue().onUpdate(world))
			{
				this.removingFormations.add(entry.getKey());
			}
        }

		if(!this.removingFormations.isEmpty())
		{
			for(long id : this.removingFormations)
			{
				this.removeFormation(id);
			}
			this.removingFormations.clear();
		}
	}*/

    /** port: the last id {@link #getNewFormationId} gave (both sides) */
    private static final java.util.concurrent.atomic.AtomicLong LAST_NEW_ID = new java.util.concurrent.atomic.AtomicLong();

    /**
     * 1.12: {@code System.currentTimeMillis()}. port (fix, 2026-11-30): two formations made in the same millisecond (two
     * trains placed in one tick: traintest, scripts, commands) got the same id, and the second replaced the first in
     * this map; a car of the first then joined the second when its NBT arrived (readFormationData: setTrain on the
     * formation of that id), so on the client the other car kept a formation without its entry (E259 render:
     * formation.getEntry(entity) null every frame), and on the server the saved formation data kept only one of them.
     * Same as 1.12 otherwise: the current time in milliseconds, or the next id after the last one given / one in use.
     */
    public long getNewFormationId() {
        long id = LAST_NEW_ID.accumulateAndGet(System.currentTimeMillis(), (last, now) -> Math.max(now, last + 1));
        while (this.formationMap.containsKey(id)) {
            id = LAST_NEW_ID.accumulateAndGet(id + 1, Math::max);
        }
        return id;
    }

    /**
     * 編成を新規に作成(車両設置時のみ使用)
     */
    public Formation createNewFormation(EntityTrainBase par1) {
        long newId = this.getNewFormationId();
        Formation formation = new Formation(newId, 1);
        formation.setTrain(par1, 0, 0);
        return formation;
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): rebuild a formation that is missing from the saved data from a
     * loaded car (K FormationManager#createNewFormation(EntityTrainBase, long, byte, byte, int)); the other cars of the
     * same id join it when they load.
     */
    public Formation createNewFormation(EntityTrainBase par1, long id, byte pos, byte dir, int size) {
        Formation formation = new Formation(id, size);
        formation.setTrain(par1, pos, dir);
        return formation;
    }
}