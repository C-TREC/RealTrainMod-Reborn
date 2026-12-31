package tw.com.c_trec.rtmr.train.controller;

import org.jetbrains.annotations.Nullable;

/** The buttons of the ZUIKI one handle controllers, in the order of their button numbers; the d-pad is reported as a hat */
public enum ControllerButton {
    Y("y", 0, 0), B("b", 1, 0), A("a", 2, 0), X("x", 3, 0), L("l", 4, 0), R("r", 5, 0),
    /** the controller also reports this one as pressed for as long as the lever is at EB */
    ZL("zl", 6, 0),
    ZR("zr", 7, 0), MINUS("minus", 8, 0), PLUS("plus", 9, 0), HOME("home", 12, 0), CAPTURE("capture", 13, 0),
    UP("up", -1, 1), RIGHT("right", -1, 2), DOWN("down", -1, 4), LEFT("left", -1, 8);

    /** name in the config file and in the language key */
    public final String id;
    /** button number, -1 for the d-pad */
    final int index;
    /** bit of the hat, 0 for the other buttons */
    final int hatBit;

    ControllerButton(String id, int index, int hatBit) {
        this.id = id;
        this.index = index;
        this.hatBit = hatBit;
    }

    /** ZL cannot be told from the EB position, so nothing can be put on it */
    public boolean isBindable() {
        return this != ZL;
    }

    /** null for an unknown name */
    @Nullable
    static ControllerButton byId(String id) {
        for (ControllerButton button : values()) {
            if (button.id.equals(id)) {
                return button;
            }
        }
        return null;
    }
}
