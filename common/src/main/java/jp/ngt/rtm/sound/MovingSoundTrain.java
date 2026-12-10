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

package jp.ngt.rtm.sound;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class MovingSoundTrain extends MovingSoundEntity {
    public boolean changePitch;

    protected MovingSoundTrain(EntityTrainBase train, String sound, boolean par3) {
        super(train, sound, par3);
    }

    @Override
    public void update() {
        super.update();

        if (this.changePitch) {
            EntityTrainBase train = (EntityTrainBase) this.entity;
            ModelSetTrain modelset = train.getResourceState().getResourceSet();
            float f0 = modelset.getConfig().maxSpeed[0];
            // port: maxSpeed[4] -> the 5th or last entry (a car without cab panel may have fewer than 5, user decision 2026-12-10)
            float span = modelset.getConfig().maxSpeed[Math.min(4, modelset.getConfig().maxSpeed.length - 1)] - f0;
            float f1 = (Math.abs(train.getSpeed()) - f0) / (span != 0.0F ? span : 1.0F) + 1.0F;
            this.pitch = f1;
        }
    }
}