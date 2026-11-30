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

package jp.apple.appleextended.train.render;

import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class TrainBeamState {
    private TrainBeamState() {
    }

    public static boolean isHigh(EntityTrainBase train) {
        return train.getVehicleState(TrainStateType.HighBeam) != 0;
    }

    public static boolean toggleHigh(EntityTrainBase train) {
        boolean next = !isHigh(train);
        train.syncVehicleState(TrainStateType.HighBeam, (byte) (next ? 1 : 0));
        return next;
    }

    public static boolean isOn(EntityTrainBase train) {
        return train.getVehicleState(TrainStateType.FrontLight) != 0;
    }

    public static boolean toggleOn(EntityTrainBase train) {
        boolean next = !isOn(train);
        train.syncVehicleState(TrainStateType.FrontLight, (byte) (next ? 1 : 0));
        return next;
    }
}
