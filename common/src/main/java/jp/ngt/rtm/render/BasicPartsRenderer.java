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

package jp.ngt.rtm.render;

import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import net.minecraft.world.level.Level;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.List;

/**
 * 独自のPartsRendererがない場合に使用
 */
@Environment(EnvType.CLIENT)
public class BasicPartsRenderer<T, MS extends ModelSetBase> extends PartsRenderer<T, MS> {
    private Parts main;

    public BasicPartsRenderer(String... par1) {
        super(par1);
    }

    @Override
    public void init(MS par1, ModelObject par2) {
        List<GroupObject> goList = par2.model.getGroupObjects();
        String[] array = new String[goList.size()];
        for (int i = 0; i < array.length; ++i) {
            array[i] = goList.get(i).name;
        }
        this.main = this.registerParts(new Parts(array));

        super.init(par1, par2);
    }

    @Override
    public void render(T entity, RenderPass pass, float par3) {
        //発光パーツ描画のためpass指定しない
        if (this.main != null)//マルチでnullになる場合あり
        {
            this.main.render(this);
        }
    }

    @Override
    public Level getWorld(T entity) {
        return null;
    }
}
