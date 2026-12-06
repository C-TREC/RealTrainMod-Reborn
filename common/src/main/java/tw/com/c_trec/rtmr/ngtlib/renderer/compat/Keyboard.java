package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * LWJGL2 {@code org.lwjgl.input.Keyboard} subset on GLFW (polling): the LWJGL2 key codes (KEY_*, as pack scripts
 * use them, also as plain numbers) and {@link #isKeyDown}. Event queue methods (next / getEventKey) are not
 * emulated.
 */
@Environment(EnvType.CLIENT)
public final class Keyboard {
    public static final int KEY_NONE = 0x00;
    public static final int KEY_ESCAPE = 0x01;
    public static final int KEY_1 = 0x02;
    public static final int KEY_2 = 0x03;
    public static final int KEY_3 = 0x04;
    public static final int KEY_4 = 0x05;
    public static final int KEY_5 = 0x06;
    public static final int KEY_6 = 0x07;
    public static final int KEY_7 = 0x08;
    public static final int KEY_8 = 0x09;
    public static final int KEY_9 = 0x0A;
    public static final int KEY_0 = 0x0B;
    public static final int KEY_MINUS = 0x0C;
    public static final int KEY_EQUALS = 0x0D;
    public static final int KEY_BACK = 0x0E;
    public static final int KEY_TAB = 0x0F;
    public static final int KEY_Q = 0x10;
    public static final int KEY_W = 0x11;
    public static final int KEY_E = 0x12;
    public static final int KEY_R = 0x13;
    public static final int KEY_T = 0x14;
    public static final int KEY_Y = 0x15;
    public static final int KEY_U = 0x16;
    public static final int KEY_I = 0x17;
    public static final int KEY_O = 0x18;
    public static final int KEY_P = 0x19;
    public static final int KEY_LBRACKET = 0x1A;
    public static final int KEY_RBRACKET = 0x1B;
    public static final int KEY_RETURN = 0x1C;
    public static final int KEY_LCONTROL = 0x1D;
    public static final int KEY_A = 0x1E;
    public static final int KEY_S = 0x1F;
    public static final int KEY_D = 0x20;
    public static final int KEY_F = 0x21;
    public static final int KEY_G = 0x22;
    public static final int KEY_H = 0x23;
    public static final int KEY_J = 0x24;
    public static final int KEY_K = 0x25;
    public static final int KEY_L = 0x26;
    public static final int KEY_SEMICOLON = 0x27;
    public static final int KEY_APOSTROPHE = 0x28;
    public static final int KEY_GRAVE = 0x29;
    public static final int KEY_LSHIFT = 0x2A;
    public static final int KEY_BACKSLASH = 0x2B;
    public static final int KEY_Z = 0x2C;
    public static final int KEY_X = 0x2D;
    public static final int KEY_C = 0x2E;
    public static final int KEY_V = 0x2F;
    public static final int KEY_B = 0x30;
    public static final int KEY_N = 0x31;
    public static final int KEY_M = 0x32;
    public static final int KEY_COMMA = 0x33;
    public static final int KEY_PERIOD = 0x34;
    public static final int KEY_SLASH = 0x35;
    public static final int KEY_RSHIFT = 0x36;
    public static final int KEY_MULTIPLY = 0x37;
    public static final int KEY_LMENU = 0x38;
    public static final int KEY_SPACE = 0x39;
    public static final int KEY_CAPITAL = 0x3A;
    public static final int KEY_F1 = 0x3B;
    public static final int KEY_F2 = 0x3C;
    public static final int KEY_F3 = 0x3D;
    public static final int KEY_F4 = 0x3E;
    public static final int KEY_F5 = 0x3F;
    public static final int KEY_F6 = 0x40;
    public static final int KEY_F7 = 0x41;
    public static final int KEY_F8 = 0x42;
    public static final int KEY_F9 = 0x43;
    public static final int KEY_F10 = 0x44;
    public static final int KEY_NUMLOCK = 0x45;
    public static final int KEY_SCROLL = 0x46;
    public static final int KEY_NUMPAD7 = 0x47;
    public static final int KEY_NUMPAD8 = 0x48;
    public static final int KEY_NUMPAD9 = 0x49;
    public static final int KEY_SUBTRACT = 0x4A;
    public static final int KEY_NUMPAD4 = 0x4B;
    public static final int KEY_NUMPAD5 = 0x4C;
    public static final int KEY_NUMPAD6 = 0x4D;
    public static final int KEY_ADD = 0x4E;
    public static final int KEY_NUMPAD1 = 0x4F;
    public static final int KEY_NUMPAD2 = 0x50;
    public static final int KEY_NUMPAD3 = 0x51;
    public static final int KEY_NUMPAD0 = 0x52;
    public static final int KEY_DECIMAL = 0x53;
    public static final int KEY_F11 = 0x57;
    public static final int KEY_F12 = 0x58;
    public static final int KEY_F13 = 0x64;
    public static final int KEY_F14 = 0x65;
    public static final int KEY_F15 = 0x66;
    public static final int KEY_NUMPADEQUALS = 0x8D;
    public static final int KEY_NUMPADENTER = 0x9C;
    public static final int KEY_RCONTROL = 0x9D;
    public static final int KEY_NUMPADCOMMA = 0xB3;
    public static final int KEY_DIVIDE = 0xB5;
    public static final int KEY_SYSRQ = 0xB7;
    public static final int KEY_RMENU = 0xB8;
    public static final int KEY_PAUSE = 0xC5;
    public static final int KEY_HOME = 0xC7;
    public static final int KEY_UP = 0xC8;
    public static final int KEY_PRIOR = 0xC9;
    public static final int KEY_LEFT = 0xCB;
    public static final int KEY_RIGHT = 0xCD;
    public static final int KEY_END = 0xCF;
    public static final int KEY_DOWN = 0xD0;
    public static final int KEY_NEXT = 0xD1;
    public static final int KEY_INSERT = 0xD2;
    public static final int KEY_DELETE = 0xD3;
    public static final int KEY_LMETA = 0xDB;
    public static final int KEY_RMETA = 0xDC;
    public static final int KEY_APPS = 0xDD;
    public static final int KEYBOARD_SIZE = 256;

    /** LWJGL2 key code -> GLFW key (-1: no GLFW key) */
    private static final int[] TO_GLFW = new int[KEYBOARD_SIZE];
    private static final int[] FROM_GLFW = new int[GLFW.GLFW_KEY_LAST + 1];

    static {
        java.util.Arrays.fill(TO_GLFW, -1);
        map(KEY_ESCAPE, GLFW.GLFW_KEY_ESCAPE);
        int[] digits = {KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_9};
        for (int i = 0; i < digits.length; ++i) map(digits[i], GLFW.GLFW_KEY_1 + i);
        map(KEY_0, GLFW.GLFW_KEY_0);
        map(KEY_MINUS, GLFW.GLFW_KEY_MINUS);
        map(KEY_EQUALS, GLFW.GLFW_KEY_EQUAL);
        map(KEY_BACK, GLFW.GLFW_KEY_BACKSPACE);
        map(KEY_TAB, GLFW.GLFW_KEY_TAB);
        String row1 = "QWERTYUIOP";
        int[] row1c = {KEY_Q, KEY_W, KEY_E, KEY_R, KEY_T, KEY_Y, KEY_U, KEY_I, KEY_O, KEY_P};
        for (int i = 0; i < row1c.length; ++i) map(row1c[i], GLFW.GLFW_KEY_A + (row1.charAt(i) - 'A'));
        map(KEY_LBRACKET, GLFW.GLFW_KEY_LEFT_BRACKET);
        map(KEY_RBRACKET, GLFW.GLFW_KEY_RIGHT_BRACKET);
        map(KEY_RETURN, GLFW.GLFW_KEY_ENTER);
        map(KEY_LCONTROL, GLFW.GLFW_KEY_LEFT_CONTROL);
        String row2 = "ASDFGHJKL";
        int[] row2c = {KEY_A, KEY_S, KEY_D, KEY_F, KEY_G, KEY_H, KEY_J, KEY_K, KEY_L};
        for (int i = 0; i < row2c.length; ++i) map(row2c[i], GLFW.GLFW_KEY_A + (row2.charAt(i) - 'A'));
        map(KEY_SEMICOLON, GLFW.GLFW_KEY_SEMICOLON);
        map(KEY_APOSTROPHE, GLFW.GLFW_KEY_APOSTROPHE);
        map(KEY_GRAVE, GLFW.GLFW_KEY_GRAVE_ACCENT);
        map(KEY_LSHIFT, GLFW.GLFW_KEY_LEFT_SHIFT);
        map(KEY_BACKSLASH, GLFW.GLFW_KEY_BACKSLASH);
        String row3 = "ZXCVBNM";
        int[] row3c = {KEY_Z, KEY_X, KEY_C, KEY_V, KEY_B, KEY_N, KEY_M};
        for (int i = 0; i < row3c.length; ++i) map(row3c[i], GLFW.GLFW_KEY_A + (row3.charAt(i) - 'A'));
        map(KEY_COMMA, GLFW.GLFW_KEY_COMMA);
        map(KEY_PERIOD, GLFW.GLFW_KEY_PERIOD);
        map(KEY_SLASH, GLFW.GLFW_KEY_SLASH);
        map(KEY_RSHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT);
        map(KEY_MULTIPLY, GLFW.GLFW_KEY_KP_MULTIPLY);
        map(KEY_LMENU, GLFW.GLFW_KEY_LEFT_ALT);
        map(KEY_SPACE, GLFW.GLFW_KEY_SPACE);
        map(KEY_CAPITAL, GLFW.GLFW_KEY_CAPS_LOCK);
        int[] f = {KEY_F1, KEY_F2, KEY_F3, KEY_F4, KEY_F5, KEY_F6, KEY_F7, KEY_F8, KEY_F9, KEY_F10};
        for (int i = 0; i < f.length; ++i) map(f[i], GLFW.GLFW_KEY_F1 + i);
        map(KEY_NUMLOCK, GLFW.GLFW_KEY_NUM_LOCK);
        map(KEY_SCROLL, GLFW.GLFW_KEY_SCROLL_LOCK);
        map(KEY_NUMPAD7, GLFW.GLFW_KEY_KP_7);
        map(KEY_NUMPAD8, GLFW.GLFW_KEY_KP_8);
        map(KEY_NUMPAD9, GLFW.GLFW_KEY_KP_9);
        map(KEY_SUBTRACT, GLFW.GLFW_KEY_KP_SUBTRACT);
        map(KEY_NUMPAD4, GLFW.GLFW_KEY_KP_4);
        map(KEY_NUMPAD5, GLFW.GLFW_KEY_KP_5);
        map(KEY_NUMPAD6, GLFW.GLFW_KEY_KP_6);
        map(KEY_ADD, GLFW.GLFW_KEY_KP_ADD);
        map(KEY_NUMPAD1, GLFW.GLFW_KEY_KP_1);
        map(KEY_NUMPAD2, GLFW.GLFW_KEY_KP_2);
        map(KEY_NUMPAD3, GLFW.GLFW_KEY_KP_3);
        map(KEY_NUMPAD0, GLFW.GLFW_KEY_KP_0);
        map(KEY_DECIMAL, GLFW.GLFW_KEY_KP_DECIMAL);
        map(KEY_F11, GLFW.GLFW_KEY_F11);
        map(KEY_F12, GLFW.GLFW_KEY_F12);
        map(KEY_F13, GLFW.GLFW_KEY_F13);
        map(KEY_F14, GLFW.GLFW_KEY_F14);
        map(KEY_F15, GLFW.GLFW_KEY_F15);
        map(KEY_NUMPADEQUALS, GLFW.GLFW_KEY_KP_EQUAL);
        map(KEY_NUMPADENTER, GLFW.GLFW_KEY_KP_ENTER);
        map(KEY_RCONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL);
        map(KEY_DIVIDE, GLFW.GLFW_KEY_KP_DIVIDE);
        map(KEY_SYSRQ, GLFW.GLFW_KEY_PRINT_SCREEN);
        map(KEY_RMENU, GLFW.GLFW_KEY_RIGHT_ALT);
        map(KEY_PAUSE, GLFW.GLFW_KEY_PAUSE);
        map(KEY_HOME, GLFW.GLFW_KEY_HOME);
        map(KEY_UP, GLFW.GLFW_KEY_UP);
        map(KEY_PRIOR, GLFW.GLFW_KEY_PAGE_UP);
        map(KEY_LEFT, GLFW.GLFW_KEY_LEFT);
        map(KEY_RIGHT, GLFW.GLFW_KEY_RIGHT);
        map(KEY_END, GLFW.GLFW_KEY_END);
        map(KEY_DOWN, GLFW.GLFW_KEY_DOWN);
        map(KEY_NEXT, GLFW.GLFW_KEY_PAGE_DOWN);
        map(KEY_INSERT, GLFW.GLFW_KEY_INSERT);
        map(KEY_DELETE, GLFW.GLFW_KEY_DELETE);
        map(KEY_LMETA, GLFW.GLFW_KEY_LEFT_SUPER);
        map(KEY_RMETA, GLFW.GLFW_KEY_RIGHT_SUPER);
        map(KEY_APPS, GLFW.GLFW_KEY_MENU);
    }

    private Keyboard() {
    }

    private static void map(int lwjgl2, int glfw) {
        TO_GLFW[lwjgl2] = glfw;
        if (glfw >= 0 && glfw < FROM_GLFW.length && FROM_GLFW[glfw] == 0) FROM_GLFW[glfw] = lwjgl2;
    }

    private static boolean repeatEvents;
    private static int eventKey;
    private static char eventCharacter;
    private static boolean eventKeyState;
    private static boolean eventRepeat;

    /** the LWJGL2 key code of a GLFW key, KEY_NONE (0) if there is none */
    public static int fromGlfw(int glfw) {
        return (glfw >= 0 && glfw < FROM_GLFW.length) ? FROM_GLFW[glfw] : KEY_NONE;
    }

    /** LWJGL2: whether key repeat events are delivered (GUIs turn it on in initGui) */
    public static void enableRepeatEvents(boolean enable) {
        repeatEvents = enable;
    }

    public static boolean areRepeatEventsEnabled() {
        return repeatEvents;
    }

    /** sets the key event the GUI compat layer is about to dispatch */
    public static void setEvent(int key, char character, boolean state, boolean repeat) {
        eventKey = key;
        eventCharacter = character;
        eventKeyState = state;
        eventRepeat = repeat;
    }

    public static int getEventKey() {
        LegacyDrawRecorder.inputRead();
        return eventKey;
    }

    public static char getEventCharacter() {
        return eventCharacter;
    }

    public static boolean getEventKeyState() {
        LegacyDrawRecorder.inputRead();
        return eventKeyState;
    }

    public static boolean isRepeatEvent() {
        return eventRepeat;
    }

    /** the compat layer delivers events itself: there is never a queued event to poll */
    public static boolean next() {
        return false;
    }

    /** the GLFW key of a LWJGL2 key code, -1 if there is none */
    public static int toGlfw(int key) {
        return (key >= 0 && key < KEYBOARD_SIZE) ? TO_GLFW[key] : -1;
    }

    public static boolean isKeyDown(int key) {
        LegacyDrawRecorder.inputRead();
        if (key >= 0 && key < KEYBOARD_SIZE && SIMULATED[key]) {
            return true;
        }
        int glfw = toGlfw(key);
        if (glfw < 0) {
            return false;
        }
        return GLFW.glfwGetKey(Minecraft.getInstance().getWindow().getWindow(), glfw) == GLFW.GLFW_PRESS;
    }

    private static final boolean[] SIMULATED = new boolean[KEYBOARD_SIZE];

    /** dev self tests (pack tools driven by keys): a key held down for code that polls isKeyDown, like {@link Mouse#setSimulatedButton} */
    public static void setSimulatedKey(int key, boolean down) {
        if (key >= 0 && key < KEYBOARD_SIZE) {
            SIMULATED[key] = down;
        }
    }

    public static boolean isCreated() {
        return true;
    }

    // KaizPatchX behavior (user decision 2026-11-11): LWJGL2 Keyboard#getKeyName / getKeyIndex (NGTOBuilder uses
    // getKeyName 39 times), built like LWJGL2: the KEY_* field names without the prefix
    private static final String[] KEY_NAME = new String[255];
    private static final java.util.Map<String, Integer> KEY_MAP = new java.util.HashMap<>(253);

    static {
        for (java.lang.reflect.Field field : Keyboard.class.getFields()) {
            int mod = field.getModifiers();
            if (java.lang.reflect.Modifier.isStatic(mod) && java.lang.reflect.Modifier.isPublic(mod)
                    && java.lang.reflect.Modifier.isFinal(mod) && field.getType().equals(int.class)
                    && field.getName().startsWith("KEY_") && !field.getName().endsWith("WIN")) {
                try {
                    int key = field.getInt(null);
                    String name = field.getName().substring(4);
                    KEY_NAME[key] = name;
                    KEY_MAP.put(name, key);
                } catch (IllegalAccessException ignored) {
                }
            }
        }
    }

    /** LWJGL2: the key name (KEY_ field name without the prefix), null if there is none */
    public static synchronized String getKeyName(int key) {
        return KEY_NAME[key];
    }

    /** LWJGL2: the key code of a key name, KEY_NONE if there is none */
    public static synchronized int getKeyIndex(String keyName) {
        Integer ret = KEY_MAP.get(keyName);
        return ret == null ? KEY_NONE : ret;
    }
}
