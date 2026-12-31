package tw.com.c_trec.rtmr.train.controller;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.EnumSet;
import java.util.Set;

/**
 * A ZUIKI one handle controller among the joysticks of GLFW, Minecraft's own window library. They are told by their USB
 * ids, as other game controllers have a stick where these have the lever. GLFW allows this on the render thread only.
 */
@Environment(EnvType.CLIENT)
final class GlfwControllerSource implements ControllerSource {
    /** USB vendor and product: ZKNS-001, then the other editions */
    private static final Set<String> USB_IDS = Set.of("0f0d:00c1", "33dd:0001", "33dd:0002", "33dd:0003", "33dd:0004");
    private static final int LEVER_AXIS = 1;
    private static final int SEARCH_INTERVAL_TICKS = 20;
    private static final int NONE = -1;

    private int joystick = NONE;
    private int ticksToSearch;

    @Override
    @Nullable
    public ControllerState read() {
        if (this.joystick == NONE && --this.ticksToSearch <= 0) {
            this.ticksToSearch = SEARCH_INTERVAL_TICKS;
            this.joystick = search();
        }
        if (this.joystick == NONE) {
            return null;
        }
        String name = GLFW.glfwGetJoystickName(this.joystick);
        FloatBuffer axes = GLFW.glfwGetJoystickAxes(this.joystick);
        ByteBuffer buttons = GLFW.glfwGetJoystickButtons(this.joystick);
        ByteBuffer hats = GLFW.glfwGetJoystickHats(this.joystick);
        if (name == null || axes == null || buttons == null || hats == null || axes.limit() <= LEVER_AXIS) {
            this.joystick = NONE; // unplugged
            return null;
        }
        Set<ControllerButton> pressed = EnumSet.noneOf(ControllerButton.class);
        for (ControllerButton button : ControllerButton.values()) {
            boolean down = button.hatBit == 0 ? button.index < buttons.limit() && buttons.get(button.index) == GLFW.GLFW_PRESS
                    : hats.limit() > 0 && (hats.get(0) & button.hatBit) != 0;
            if (down) {
                pressed.add(button);
            }
        }
        return new ControllerState(name, LeverPosition.fromAxis(axes.get(LEVER_AXIS)), pressed);
    }

    private static int search() {
        for (int id = GLFW.GLFW_JOYSTICK_1; id <= GLFW.GLFW_JOYSTICK_LAST; id++) {
            if (GLFW.glfwJoystickPresent(id) && isTrainController(GLFW.glfwGetJoystickGUID(id))) {
                return id;
            }
        }
        return NONE;
    }

    /** the GUID is that of SDL: bus, vendor, product and version, each as four hexadecimal digits, low byte first, and four zeros */
    static boolean isTrainController(@Nullable String guid) {
        return guid != null && guid.length() >= 20 && USB_IDS.contains(word(guid, 8) + ":" + word(guid, 16));
    }

    private static String word(String guid, int start) {
        return guid.substring(start + 2, start + 4) + guid.substring(start, start + 2);
    }
}
