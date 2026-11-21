package tw.com.c_trec.rtmr.compat.gui;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;

/**
 * Turns 1.20 screen input callbacks into LWJGL2-style events for the 1.12 GUI entry points
 * ({@code handleMouseInput} / {@code handleKeyboardInput}), see {@link GuiScreen}.
 * <p>
 * LWJGL2 delivered the key code and the typed character in one event; GLFW sends a key callback followed by a char
 * callback. A key that produces a character is held back until its char callback arrives (same poll) and both are
 * delivered together; keys without a character are delivered with the LWJGL2 control character (or 0). Key repeat
 * events are dropped unless {@code Keyboard.enableRepeatEvents(true)} (1.12 GUIs turn it on in initGui).
 */
@Environment(EnvType.CLIENT)
final class LegacyScreenInput {
    interface Target {
        void handleMouseInput() throws IOException;

        void handleKeyboardInput() throws IOException;
    }

    private final Target target;
    private final IntSet keysDown = new IntOpenHashSet();
    private int pendingKey = -1;
    private boolean pendingRepeat;
    /** the GLFW event being dispatched (vanilla container screens need it for hotbar / drop keys) */
    int glfwKey, glfwScan, glfwMods;

    LegacyScreenInput(Target target) {
        this.target = target;
    }

    void flush() {
        if (this.pendingKey >= 0) {
            int key = this.pendingKey;
            this.pendingKey = -1;
            this.dispatchKey(key, '\0', true, this.pendingRepeat);
        }
    }

    boolean keyPressed(int key, int scan, int mods) {
        this.flush();
        boolean repeat = !this.keysDown.add(key);
        if (repeat && !Keyboard.areRepeatEventsEnabled()) {
            return true;
        }
        this.glfwKey = key;
        this.glfwScan = scan;
        this.glfwMods = mods;
        int code = Keyboard.fromGlfw(key);
        if (producesCharacter(key, mods)) {
            this.pendingKey = code;
            this.pendingRepeat = repeat;
        } else {
            this.dispatchKey(code, controlCharacter(key, mods), true, repeat);
        }
        return true;
    }

    boolean charTyped(char c, int mods) {
        if (this.pendingKey >= 0) {
            int key = this.pendingKey;
            this.pendingKey = -1;
            this.dispatchKey(key, c, true, this.pendingRepeat);
        } else {
            // LWJGL2: characters without a key (IME input) came as key 0 events
            this.glfwKey = GLFW.GLFW_KEY_UNKNOWN;
            this.dispatchKey(Keyboard.KEY_NONE, c, true, false);
        }
        return true;
    }

    boolean keyReleased(int key, int scan, int mods) {
        this.flush();
        this.keysDown.remove(key);
        this.glfwKey = key;
        this.glfwScan = scan;
        this.glfwMods = mods;
        this.dispatchKey(Keyboard.fromGlfw(key), '\0', false, false);
        return true;
    }

    private void dispatchKey(int code, char c, boolean state, boolean repeat) {
        Keyboard.setEvent(code, c, state, repeat);
        try {
            this.target.handleKeyboardInput();
        } catch (IOException e) {
            RTMCore.LOGGER.error("[gui] keyboard input", e);
        }
    }

    void mouse(int button, boolean state, int dWheel) {
        this.flush();
        Minecraft mc = Minecraft.getInstance();
        Mouse.setEvent(button, state, dWheel, mc.mouseHandler.xpos(), mc.mouseHandler.ypos());
        try {
            this.target.handleMouseInput();
        } catch (IOException e) {
            RTMCore.LOGGER.error("[gui] mouse input", e);
        }
    }

    private static boolean producesCharacter(int key, int mods) {
        if ((mods & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER)) != 0) {
            return false;
        }
        return key == GLFW.GLFW_KEY_SPACE || (key >= GLFW.GLFW_KEY_APOSTROPHE && key <= GLFW.GLFW_KEY_GRAVE_ACCENT)
                || key == GLFW.GLFW_KEY_WORLD_1 || key == GLFW.GLFW_KEY_WORLD_2
                || (key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_ADD) || key == GLFW.GLFW_KEY_KP_EQUAL;
    }

    /** the character LWJGL2 reported with keys that do not type text */
    private static char controlCharacter(int key, int mods) {
        // LWJGL2 (Windows): Ctrl + letter came with the ASCII control character (Ctrl+A = 1 ...), which NGTLib text fields use
        if ((mods & GLFW.GLFW_MOD_CONTROL) != 0 && (mods & GLFW.GLFW_MOD_ALT) == 0 && key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
            return (char) (key - GLFW.GLFW_KEY_A + 1);
        }
        return switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> 27;
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> 13;
            case GLFW.GLFW_KEY_TAB -> 9;
            case GLFW.GLFW_KEY_BACKSPACE -> 8;
            case GLFW.GLFW_KEY_DELETE -> 127;
            default -> 0;
        };
    }
}
