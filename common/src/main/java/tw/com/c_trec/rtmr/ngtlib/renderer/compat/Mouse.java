package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * LWJGL2 {@code org.lwjgl.input.Mouse} subset on GLFW. Coordinates follow LWJGL2: pixels in the framebuffer, Y measured
 * from the bottom of the window. The "event" accessors describe the GUI input event being dispatched by the 1.12 GUI
 * compat layer ({@code tw.com.c_trec.rtmr.compat.gui.GuiScreen#handleMouseInput}); the wheel delta is 120 per notch (LWJGL2 on
 * Windows).
 */
@Environment(EnvType.CLIENT)
public final class Mouse {
    private static int eventButton = -1;
    private static boolean eventButtonState;
    private static int eventDWheel;
    private static int eventX, eventY;
    private static int dWheel;
    private static int simulatedButtons;

    private Mouse() {
    }

    private static long window() {
        return Minecraft.getInstance().getWindow().getWindow();
    }

    public static boolean isCreated() {
        return true;
    }

    public static boolean isButtonDown(int button) {
        LegacyDrawRecorder.inputRead();
        return buttonDown(button);
    }

    /**
     * port: {@link #isButtonDown} for RTM's own ActionParts outline (its state is in the vehicle replay signature,
     * VehicleRenderCache#signature): not counted as a script reading the mouse (LegacyDrawRecorder#inputRead)
     */
    public static boolean buttonDown(int button) {
        return GLFW.glfwGetMouseButton(window(), button) == GLFW.GLFW_PRESS || (simulatedButtons & (1 << button)) != 0;
    }

    /** dev GUI test (-Drtm.guitest): a button held down for code that polls isButtonDown */
    public static void setSimulatedButton(int button, boolean down) {
        if (down) {
            simulatedButtons |= 1 << button;
        } else {
            simulatedButtons &= ~(1 << button);
        }
    }

    public static int getX() {
        LegacyDrawRecorder.inputRead();
        return (int) Minecraft.getInstance().mouseHandler.xpos();
    }

    public static int getY() {
        LegacyDrawRecorder.inputRead();
        return Minecraft.getInstance().getWindow().getHeight() - (int) Minecraft.getInstance().mouseHandler.ypos() - 1;
    }

    /** sets the event the GUI compat layer is about to dispatch (GLFW window coordinates) */
    public static void setEvent(int button, boolean state, int dWheelIn, double windowX, double windowY) {
        eventButton = button;
        eventButtonState = state;
        eventDWheel = dWheelIn;
        var w = Minecraft.getInstance().getWindow();
        // GLFW reports screen coordinates; on the platforms MC supports they equal framebuffer pixels unless HiDPI
        double sx = w.getScreenWidth() == 0 ? 1.0 : (double) w.getWidth() / (double) w.getScreenWidth();
        double sy = w.getScreenHeight() == 0 ? 1.0 : (double) w.getHeight() / (double) w.getScreenHeight();
        eventX = (int) (windowX * sx);
        eventY = w.getHeight() - (int) (windowY * sy) - 1;
        dWheel += dWheelIn;
    }

    public static int getEventButton() {
        LegacyDrawRecorder.inputRead();
        return eventButton;
    }

    public static boolean getEventButtonState() {
        LegacyDrawRecorder.inputRead();
        return eventButtonState;
    }

    public static int getEventDWheel() {
        LegacyDrawRecorder.inputRead();
        return eventDWheel;
    }

    public static int getEventX() {
        return eventX;
    }

    public static int getEventY() {
        return eventY;
    }

    /** LWJGL2: wheel movement since the last call */
    public static int getDWheel() {
        LegacyDrawRecorder.inputRead();
        int d = dWheel;
        dWheel = 0;
        return d;
    }

    /** the compat layer delivers events itself: there is never a queued event to poll */
    public static boolean next() {
        return false;
    }

    public static boolean isGrabbed() {
        return Minecraft.getInstance().mouseHandler.isMouseGrabbed();
    }

    public static void setGrabbed(boolean grab) {
        if (grab) {
            Minecraft.getInstance().mouseHandler.grabMouse();
        } else {
            Minecraft.getInstance().mouseHandler.releaseMouse();
        }
    }

    /** LWJGL2 coordinates (pixels, origin bottom left) */
    public static void setCursorPosition(int x, int y) {
        var w = Minecraft.getInstance().getWindow();
        double sx = w.getWidth() == 0 ? 1.0 : (double) w.getScreenWidth() / (double) w.getWidth();
        double sy = w.getHeight() == 0 ? 1.0 : (double) w.getScreenHeight() / (double) w.getHeight();
        GLFW.glfwSetCursorPos(w.getWindow(), x * sx, (w.getHeight() - y - 1) * sy);
    }
}
