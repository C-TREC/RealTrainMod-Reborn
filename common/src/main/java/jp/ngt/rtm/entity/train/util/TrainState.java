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

import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.cfg.VehicleBaseConfig;
import tw.com.c_trec.rtmr.util.RepeatLog;

public enum TrainState {
    Door_Close(TrainStateType.Door, 0, "close"),
    Door_OpenRight(TrainStateType.Door, 1, "open_right"),
    Door_OpenLeft(TrainStateType.Door, 2, "open_left"),
    Door_OpenAll(TrainStateType.Door, 3, "open_all"),

    Light_Off(TrainStateType.Light, 0, "off"),
    Light_Head(TrainStateType.Light, 1, "on_0"),
    Light_Head_Tail(TrainStateType.Light, 2, "on_1"),

    Pantograph_Down(TrainStateType.Pantograph, 0, "down"),
    Pantograph_Up(TrainStateType.Pantograph, 1, "up"),

    Role_Front(TrainStateType.Role, 0, "front"),
    Role_Center(TrainStateType.Role, 1, "center"),
    Role_Back(TrainStateType.Role, 2, "back"),

    InteriorLight_Off(TrainStateType.InteriorLight, 0, "off"),
    InteriorLight_On(TrainStateType.InteriorLight, 1, "on_0"),
    InteriorLight_Rainbow(TrainStateType.InteriorLight, 2, "on_1"),
    ;

    // KaizPatchX behavior: 1.7.10 / KaizPatchX names of the Role states (KaizPatchX
    // TrainState.Direction_Front/Center/Back) for scripts
    public static final TrainState Direction_Front = Role_Front;
    public static final TrainState Direction_Center = Role_Center;
    public static final TrainState Direction_Back = Role_Back;

    public final TrainStateType type;
    /** 1.7.10 / KaizPatchX field (KaizPatchX TrainState#id): the TrainStateType id */
    public final int id;
    public final byte data;
    public final String stateName;

    private TrainState(TrainStateType par1, int par2, String par3) {
        this.type = par1;
        this.id = par1.id;
        this.data = (byte) par2;
        this.stateName = par3;
    }

    /** 1.7.10 / KaizPatchX signature (KaizPatchX TrainState#getState(int, byte)) */
    public static TrainState getState(int par1Id, byte par2Data) {
        for (TrainState state : TrainState.values()) {
            if (state.id == par1Id && state.data == par2Data) {
                return state;
            }
        }
        return Door_Close;
    }

    public static TrainState getState(TrainStateType par1, byte par2Data) {
        for (TrainState state : TrainState.values()) {
            if (state.type == par1 && state.data == par2Data) {
                return state;
            }
        }
        return Door_Close;
    }

    public static TrainStateType getStateType(int par1Id) {
        for (TrainStateType state : TrainStateType.values()) {
            if (state.id == par1Id) {
                return state;
            }
        }
        return TrainStateType.Door;
    }

    public enum TrainStateType {
        Direction(0, "train_dir", 0, 1),
        Notch(1, "notch", -8, 5) {
            @Override
            protected byte getMin0(EntityVehicleBase<?> train) {
                VehicleBaseConfig config = train.getResourceState().getResourceSet().getConfig();
                if (config instanceof TrainConfig)
                    return (byte) -(((TrainConfig) config).deccelerations.length - 1);
                return super.getMin0(train);
            }

            @Override
            protected byte getMax0(EntityVehicleBase<?> train) {
                VehicleBaseConfig config = train.getResourceState().getResourceSet().getConfig();
                if (config instanceof TrainConfig)
                    return (byte) ((TrainConfig) config).getPowerNotchCount(); // the same bound as the keys
                return super.getMax0(train);
            }
        },
        // KaizPatchX behavior: signal range -1..127 (KaizPatchX TrainState.java:48; -1 = ATS
        // confirmed). AppleExtended: 0..127
        Signal(2, "signal", -1, 127),
        Door(4, "door", 0, 3),
        Light(5, "light", 0, 2),
        Pantograph(6, "pantograph", 0, 1),
        ChunkLoader(7, "chunk_loader", 0, 8),
        Destination(8, "destination", 0, 127),
        Announcement(9, "announcement", 0, 127),
        Role(10, "direction", 0, 2),
        InteriorLight(11, "interior_light", 0, 2),
        FrontLight(12, "front_light", 0, 1),
        HighBeam(13, "high_beam", 0, 1);

        // KaizPatchX behavior: 1.7.10 / KaizPatchX constant names (KaizPatchX TrainState.java:45-59),
        // same ids, for scripts that use TrainStateType.State_*
        public static final TrainStateType State_TrainDir = Direction;
        public static final TrainStateType State_Notch = Notch;
        public static final TrainStateType State_Signal = Signal;
        public static final TrainStateType State_Door = Door;
        public static final TrainStateType State_Light = Light;
        public static final TrainStateType State_Pantograph = Pantograph;
        public static final TrainStateType State_ChunkLoader = ChunkLoader;
        public static final TrainStateType State_Destination = Destination;
        public static final TrainStateType State_Announcement = Announcement;
        public static final TrainStateType State_Direction = Role;
        public static final TrainStateType State_InteriorLight = InteriorLight;

        public final int id;
        public final String stateName;
        public final byte min;
        public final byte max;

        private TrainStateType(int par1, String par2, int par3, int par4) {
            this.id = par1;
            this.stateName = par2;
            this.min = (byte) par3;
            this.max = (byte) par4;
        }

        public static TrainStateType get(int id) {
            for (TrainStateType type : TrainStateType.values()) {
                if (type.id == id) {
                    return type;
                }
            }
            return Direction;
        }

        public byte clap(byte value, EntityVehicleBase<?> train) {
            byte min = getMin(train);
            byte max = getMax(train);
            return value < min ? min
                    : value > max ? max
                    : value;
        }

        public byte getMax(EntityVehicleBase<?> train) {
            try {
                return getMax0(train);
            } catch (Throwable t) {
                RepeatLog.error("TrainState max " + this + " " + t, "[RTM] cannot read the largest value of train state " + this, t);
                return max;
            }
        }

        protected byte getMax0(EntityVehicleBase<?> train) {
            return max;
        }

        public byte getMin(EntityVehicleBase<?> train) {
            try {
                return getMin0(train);
            } catch (Throwable t) {
                RepeatLog.error("TrainState min " + this + " " + t, "[RTM] cannot read the smallest value of train state " + this, t);
                return min;
            }
        }

        protected byte getMin0(EntityVehicleBase<?> train) {
            return min;
        }
    }
}