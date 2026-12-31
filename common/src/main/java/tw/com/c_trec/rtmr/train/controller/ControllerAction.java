package tw.com.c_trec.rtmr.train.controller;

import org.jetbrains.annotations.Nullable;

/** What a button of the train controller can do, in the order of the settings screen, with the button it has at first */
public enum ControllerAction {
    HORN("horn", ControllerButton.A),
    ATS("ats", ControllerButton.B),
    CHIME("chime", ControllerButton.X),
    CHIME_PREV("chimePrev", ControllerButton.LEFT),
    CHIME_NEXT("chimeNext", ControllerButton.RIGHT),
    PANEL("panel", ControllerButton.Y),
    DOOR_LEFT("doorLeft", ControllerButton.L),
    DOOR_RIGHT("doorRight", ControllerButton.R),
    ROLE_UP("reverserUp", ControllerButton.UP),
    ROLE_DOWN("reverserDown", ControllerButton.DOWN),
    LIGHT("light", ControllerButton.ZR),
    BEAM("beam", ControllerButton.PLUS),
    PANTOGRAPH("pantograph", ControllerButton.MINUS);

    /** name in the config file and in the language key */
    public final String id;
    final ControllerButton defaultButton;

    ControllerAction(String id, ControllerButton defaultButton) {
        this.id = id;
        this.defaultButton = defaultButton;
    }

    /** null for an unknown name */
    @Nullable
    static ControllerAction byId(String id) {
        for (ControllerAction action : values()) {
            if (action.id.equals(id)) {
                return action;
            }
        }
        return null;
    }
}
