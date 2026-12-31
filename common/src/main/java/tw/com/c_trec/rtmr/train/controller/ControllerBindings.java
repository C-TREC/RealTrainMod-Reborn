package tw.com.c_trec.rtmr.train.controller;

import jp.ngt.rtm.RTMCore;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Which button of the train controller does what: config {@code Train/trainControllerButtons}, "function=button" pairs
 * separated by commas. A button does one thing at most; functions that are not listed have no button.
 */
public final class ControllerBindings {
    public static final String CONFIG_KEY = "trainControllerButtons";
    public static final String DEFAULT_TEXT = defaults().toText();

    private final Map<ControllerAction, ControllerButton> buttons = new EnumMap<>(ControllerAction.class);

    private ControllerBindings() {
    }

    public static ControllerBindings defaults() {
        ControllerBindings bindings = new ControllerBindings();
        for (ControllerAction action : ControllerAction.values()) {
            bindings.set(action, action.defaultButton);
        }
        return bindings;
    }

    /** pairs that name no function or no usable button are reported and left out */
    public static ControllerBindings fromText(String text) {
        ControllerBindings bindings = new ControllerBindings();
        for (String pair : text.split(",")) {
            if (pair.isBlank()) {
                continue;
            }
            String[] names = pair.split("=", 2);
            ControllerAction action = ControllerAction.byId(names[0].trim());
            ControllerButton button = names.length == 2 ? ControllerButton.byId(names[1].trim()) : null;
            if (action == null || button == null || !button.isBindable()) {
                RTMCore.LOGGER.warn("[config] {}: \"{}\" is not a function and a button of the train controller, ignored", CONFIG_KEY, pair.trim());
            } else {
                bindings.set(action, button);
            }
        }
        return bindings;
    }

    public String toText() {
        StringJoiner text = new StringJoiner(",");
        this.buttons.forEach((action, button) -> text.add(action.id + "=" + button.id));
        return text.toString();
    }

    /** null: no button */
    @Nullable
    public ControllerButton get(ControllerAction action) {
        return this.buttons.get(action);
    }

    /** null: nothing is on this button */
    @Nullable
    public ControllerAction actionOf(ControllerButton button) {
        for (Map.Entry<ControllerAction, ControllerButton> entry : this.buttons.entrySet()) {
            if (entry.getValue() == button) {
                return entry.getKey();
            }
        }
        return null;
    }

    /** gives the button to this function, taking it from the one that had it; null = no button */
    public void set(ControllerAction action, @Nullable ControllerButton button) {
        if (button == null) {
            this.buttons.remove(action);
            return;
        }
        this.buttons.values().removeIf(b -> b == button);
        this.buttons.put(action, button);
    }
}
