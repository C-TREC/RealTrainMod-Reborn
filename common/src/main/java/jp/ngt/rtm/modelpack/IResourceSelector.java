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

package jp.ngt.rtm.modelpack;

import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

public interface IResourceSelector<T extends ResourceSet> {
    ResourceState<T> getResourceState();

    /**
     * 1.7.10 / KaizPatchX script API (K EntityVehicleBase#getModelSet, TileEntityMachineBase#getModelSet,
     * TileEntitySignal#getModelSet, ...): the model set of this object. Pack scripts only call getConfig() (and the
     * config's fields / getName()) on it, which the 1.12 model set provides with the same names.
     * KaizPatchX behavior (user decision 2026-11-11): script-callable alias of getResourceState().getResourceSet()
     */
    default T getModelSet() {
        return this.getResourceState().getResourceSet();
    }

    /**
     * ResourceState更新必要時に呼び出し
     */
    void updateResourceState();

    /**
     * {x,y,z} or {entityId, -1, 0}
     */
    int[] getSelectorPos();

    /**
     * trueならState情報を同期
     */
    @Environment(EnvType.CLIENT)
    boolean closeGui(ResourceState par1);
}