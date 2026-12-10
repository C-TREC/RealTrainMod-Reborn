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

import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.Formation;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import net.minecraft.client.sounds.SoundManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class SoundUpdaterTrain extends SoundUpdaterVehicle<EntityTrainBase> {
    /**
     * {sound1, bell}
     */
    private MovingSoundEntity[] atsSound = new MovingSoundEntity[2];
    private int currentSignal;

    public SoundUpdaterTrain(SoundManager par1, EntityTrainBase par2) {
        super(par1, par2);
    }

    @Override
    public void update() {
        EntityTrainBase train = this.vehicle;
        EntityBogie bogie = train.getBogie(train.getTrainDirection());
        if (bogie == null) {
            return;
        }

        int signal = train.getSignal();
        // KaizPatchX behavior (user decision 2026-11-11): ATS chime only on the control car (K SoundUpdaterTrain.java:37)
        if (train.isControlCar() && Math.abs(train.getSpeed()) > 0.0F) {
            switch (signal) {
                case 1:
                    if (this.currentSignal != 1) {
                        if (this.atsSound[0] != null) {
                            this.atsSound[0].stop();
                        }
                        if (this.atsSound[1] != null) {
                            this.atsSound[1].stop();
                        }

                        ModelSetVehicleBase<TrainConfig> modelSet = this.getEntity().getResourceState().getResourceSet();
                        this.atsSound[0] = MovingSoundMaker.create(bogie, modelSet.getConfig().sound_ATSChime, true);
                        this.soundHandler.play(this.atsSound[0]);
                        this.atsSound[1] = MovingSoundMaker.create(bogie, modelSet.getConfig().sound_ATSBell, true);
                        this.soundHandler.play(this.atsSound[1]);
                        this.currentSignal = 1;
                    }
                    break;

                case -1:
                    if (this.currentSignal != -1) {
                        if (this.atsSound[1] != null) {
                            this.atsSound[1].stop();
                        }
                        this.currentSignal = -1;
                    }
                    break;
            }
        } else {
            if (signal != -1 && this.currentSignal != 0) {
                if (this.atsSound[0] != null) {
                    this.atsSound[0].stop();
                }
                if (this.atsSound[1] != null) {
                    this.atsSound[1].stop();
                }
                this.currentSignal = 0;
            }
        }

        super.update();
    }

    @Override
    protected String getSound(ModelSetVehicleBase modelset) {
        float speed = Math.abs(this.vehicle.getSpeed());
        if (speed > 0) {
            // port (user decisions 2026-12-10): the effective command (= the lever without automatic systems) on the
            // car's own maxSpeed table; 1.12 used the fixed P1..P5 table (P6 and above sounded as braking)
            TrainConfig cfg = (TrainConfig) modelset.getConfig();
            int notch = this.getNotch();
            boolean accelerating = notch > 0 && speed < cfg.maxSpeed[Math.min(notch, cfg.maxSpeed.length) - 1];
            float acceleration = accelerating ? 1.0F : 0.0F;

            if (speed < cfg.maxSpeed[0]) {
                return acceleration > 0.0F ? modelset.getConfig().sound_S_A : modelset.getConfig().sound_D_S;
            } else {
                return acceleration > 0.0F ? modelset.getConfig().sound_Acceleration : modelset.getConfig().sound_Deceleration;
            }
        }
        return modelset.getConfig().sound_Stop;
    }

    @Override
    protected boolean changePitch() {
        ModelSetTrain modelset = this.vehicle.getResourceState().getResourceSet();
        float speed = Math.abs(this.vehicle.getSpeed());
        return speed > 0 ? (speed < modelset.getConfig().maxSpeed[0] ? false : true) : false;
    }

    public float getSpeed() {
        return Math.abs(this.vehicle.getSpeed()) * 72.0F;
    }

    public float getMaxSpeed() {
        // KaizPatchX behavior (user decision 2026-11-11): last element (K :109-112); AppleExtended used maxSpeed[4]
        TrainConfig cfg = this.vehicle.getResourceState().getResourceSet().getConfig();
        return cfg.maxSpeed[cfg.maxSpeed.length - 1] * 72.0F;
    }

    /**
     * the notch the formation runs by, for sound scripts (su.getNotch()). port (TrainControl, user decision 2026-12-10:
     * sounds follow the effective command): the effective notch, equal to the driver's lever unless an automatic system
     * (ATS / ATC / ATO ...) takes part; {@link #getLeverNotch} is the lever.
     */
    public int getNotch() {
        Formation formation = this.vehicle.getFormation();
        // KaizPatchX behavior (user decision 2026-11-11): without a formation the control car reports its own notch
        // (K :114-117); AppleExtended returned 0
        return formation == null ? this.vehicle.isControlCar() ? this.vehicle.getEffectiveNotch() : 0 : formation.getEffectiveNotch();
    }

    /** port addition (TrainControl): the driver's lever of the formation (getNotch() before 0.3.6) */
    public int getLeverNotch() {
        Formation formation = this.vehicle.getFormation();
        return formation == null ? this.vehicle.isControlCar() ? this.vehicle.getNotch() : 0 : formation.getNotch();
    }

    public byte getState(int id) {
        return this.vehicle.getVehicleState(TrainStateType.get(id));
    }

    public boolean isComplessorActive() {
        return this.vehicle.complessorActive;
    }

    public int complessorCount() {
        return this.vehicle.brakeAirCount - EntityTrainBase.MIN_AIR_COUNT;
    }
}