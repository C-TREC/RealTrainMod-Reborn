package tw.com.c_trec.rtmr.compat.gui;

import com.google.common.collect.Lists;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * 1.12 {@code net.minecraft.client.gui.GuiScreen} on a 1.20 {@link Screen}.
 * <ul>
 *   <li>1.20 {@code init()} = 1.12 setWorldAndResolution: mc / fontRenderer / itemRender set, buttonList cleared,
 *       {@link #initGui()} (also on resize and when the screen is shown again).</li>
 *   <li>{@code render} runs {@link #drawScreen} in a legacy GL section ({@link LegacyGui}); buttons are drawn by
 *       drawScreen, as in 1.12 (no 1.20 widgets).</li>
 *   <li>Input goes through LWJGL2-style events ({@link LegacyScreenInput}) to {@link #handleMouseInput()} /
 *       {@link #handleKeyboardInput()}, which dispatch like 1.12 (mouseClicked / mouseReleased / mouseClickMove /
 *       keyTyped with LWJGL2 key codes, Mouse.getEventDWheel for the wheel).</li>
 *   <li>tick = updateScreen, removed = onGuiClosed, isPauseScreen = doesGuiPauseGame.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public abstract class GuiScreen extends Screen implements LegacyScreenInput.Target, LegacyScreen {
    public Minecraft mc;
    protected RenderItem itemRender;
    protected List<GuiButton> buttonList = Lists.newArrayList();
    public boolean allowUserInput;
    protected FontRenderer fontRenderer;
    protected GuiButton selectedButton;
    private int eventButton;
    private long lastMouseEvent;
    private int touchValue;
    private boolean focused;
    public float zLevel;
    private final LegacyScreenInput input = new LegacyScreenInput(this);

    protected GuiScreen() {
        super(Component.empty());
        this.mc = Minecraft.getInstance();
        this.itemRender = RenderItem.get();
        this.fontRenderer = FontRenderer.get();
    }

    // ------------------------------------------------------------------------------------------- 1.20 bridge

    @Override
    protected void init() {
        this.mc = this.minecraft;
        this.itemRender = RenderItem.get();
        this.fontRenderer = FontRenderer.get();
        this.buttonList.clear();
        this.initGui();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        this.input.flush();
        LegacyGui.begin(g);
        try {
            this.func_73863_a(mouseX, mouseY, partialTicks);
        } finally {
            LegacyGui.end();
        }
    }

    @Override
    public void tick() {
        this.input.flush();
        this.func_73876_c();
    }

    @Override
    public void removed() {
        this.func_146281_b();
    }

    @Override
    public boolean isPauseScreen() {
        return this.func_73868_f();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        return this.input.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        return this.input.keyReleased(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return this.input.charTyped(c, mods);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.input.mouse(button, true, 0);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.input.mouse(button, false, 0);
        return true;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        this.input.mouse(-1, false, 0);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return true; // moves are delivered by mouseMoved (1.12 derives drags from the move events)
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        this.input.mouse(-1, false, (int) Math.round(scrollY * 120.0D));
        return true;
    }

    @Override
    public List<GuiButton> legacyButtons() {
        return this.buttonList;
    }

    // ------------------------------------------------------------------------------------------- 1.12 API

    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        for (int i = 0; i < this.buttonList.size(); ++i) {
            this.buttonList.get(i).drawButton(this.mc, mouseX, mouseY, partialTicks);
        }
    }

    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == 1) {
            this.mc.setScreen(null);
            if (this.mc.screen == null) {
                LegacyGui.setIngameFocus();
            }
        }
    }

    protected <T extends GuiButton> T addButton(T buttonIn) {
        this.buttonList.add(buttonIn);
        return buttonIn;
    }

    public static String getClipboardString() {
        String s = Minecraft.getInstance().keyboardHandler.getClipboard();
        return s == null ? "" : s;
    }

    public static void setClipboardString(String copyText) {
        if (!StringUtils.isEmpty(copyText)) {
            Minecraft.getInstance().keyboardHandler.setClipboard(copyText);
        }
    }

    protected void renderToolTip(ItemStack stack, int x, int y) {
        renderItemToolTip(stack, x, y);
    }

    /** item tooltips use the 1.20 tooltip renderer (vanilla look, tooltip components) */
    static void renderItemToolTip(ItemStack stack, int x, int y) {
        GuiGraphics g = LegacyGui.graphics();
        if (g == null || stack.isEmpty()) return;
        LegacyGui.withLegacyPose(() -> g.renderTooltip(Minecraft.getInstance().font, stack, x, y));
    }

    public List<String> getItemToolTip(ItemStack stack) {
        List<Component> lines = Screen.getTooltipFromItem(this.mc, stack);
        List<String> list = new ArrayList<>();
        for (int i = 0; i < lines.size(); ++i) {
            String s = lines.get(i).getString();
            if (i == 0) {
                list.add(stack.getRarity().color + s);
            } else {
                list.add(ChatFormatting.GRAY + s);
            }
        }
        return list;
    }

    public void drawHoveringText(String text, int x, int y) {
        this.drawHoveringText(Arrays.asList(text), x, y);
    }

    public void setFocused(boolean hasFocusedControlIn) {
        this.focused = hasFocusedControlIn;
    }

    public boolean isFocused() {
        return this.focused;
    }

    public void drawHoveringText(List<String> textLines, int x, int y) {
        drawHoveringText(textLines, x, y, this.width, this.height, z -> this.zLevel = z);
    }

    /** 1.12 GuiScreen#drawHoveringText body, shared with {@link GuiContainer} */
    static void drawHoveringText(List<String> textLines, int x, int y, int width, int height, Consumer<Float> zLevel) {
        if (textLines.isEmpty()) {
            return;
        }
        FontRenderer fontRenderer = FontRenderer.get();
        RenderItem itemRender = RenderItem.get();
        GL11.glDisable(0x803A);
        RenderHelper.disableStandardItemLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        int i = 0;
        for (String s : textLines) {
            int j = fontRenderer.getStringWidth(s);
            if (j > i) {
                i = j;
            }
        }
        int l1 = x + 12;
        int i2 = y - 12;
        int k = 8;
        if (textLines.size() > 1) {
            k += 2 + (textLines.size() - 1) * 10;
        }
        if (l1 + i > width) {
            l1 -= 28 + i;
        }
        if (i2 + k + 6 > height) {
            i2 = height - k - 6;
        }
        float z = 300.0F;
        zLevel.accept(z);
        itemRender.zLevel = 300.0F;
        Gui.drawGradientRectZ(l1 - 3, i2 - 4, l1 + i + 3, i2 - 3, -267386864, -267386864, z);
        Gui.drawGradientRectZ(l1 - 3, i2 + k + 3, l1 + i + 3, i2 + k + 4, -267386864, -267386864, z);
        Gui.drawGradientRectZ(l1 - 3, i2 - 3, l1 + i + 3, i2 + k + 3, -267386864, -267386864, z);
        Gui.drawGradientRectZ(l1 - 4, i2 - 3, l1 - 3, i2 + k + 3, -267386864, -267386864, z);
        Gui.drawGradientRectZ(l1 + i + 3, i2 - 3, l1 + i + 4, i2 + k + 3, -267386864, -267386864, z);
        Gui.drawGradientRectZ(l1 - 3, i2 - 3 + 1, l1 - 3 + 1, i2 + k + 3 - 1, 1347420415, 1344798847, z);
        Gui.drawGradientRectZ(l1 + i + 2, i2 - 3 + 1, l1 + i + 3, i2 + k + 3 - 1, 1347420415, 1344798847, z);
        Gui.drawGradientRectZ(l1 - 3, i2 - 3, l1 + i + 3, i2 - 3 + 1, 1347420415, 1347420415, z);
        Gui.drawGradientRectZ(l1 - 3, i2 + k + 2, l1 + i + 3, i2 + k + 3, 1344798847, 1344798847, z);
        for (int k1 = 0; k1 < textLines.size(); ++k1) {
            String s1 = textLines.get(k1);
            fontRenderer.drawStringWithShadow(s1, (float) l1, (float) i2, -1);
            if (k1 == 0) {
                i2 += 2;
            }
            i2 += 10;
        }
        zLevel.accept(0.0F);
        itemRender.zLevel = 0.0F;
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        RenderHelper.enableStandardItemLighting();
        GL11.glEnable(0x803A);
    }

    public void sendChatMessage(String msg) {
        this.sendChatMessage(msg, true);
    }

    public void sendChatMessage(String msg, boolean addToChat) {
        if (addToChat) {
            this.mc.gui.getChat().addRecentChat(msg);
        }
        if (msg.startsWith("/")) {
            this.mc.player.connection.sendCommand(msg.substring(1));
        } else {
            this.mc.player.connection.sendChat(msg);
        }
    }

    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton == 0) {
            for (int i = 0; i < this.buttonList.size(); ++i) {
                GuiButton guibutton = this.buttonList.get(i);
                if (guibutton.mousePressed(this.mc, mouseX, mouseY)) {
                    this.selectedButton = guibutton;
                    guibutton.playPressSound(this.mc.getSoundManager());
                    this.actionPerformed(guibutton);
                }
            }
        }
    }

    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (this.selectedButton != null && state == 0) {
            this.selectedButton.mouseReleased(mouseX, mouseY);
            this.selectedButton = null;
        }
    }

    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
    }

    protected void actionPerformed(GuiButton button) throws IOException {
    }

    /** 1.12: sets mc / size and re-runs initGui (1.20: Screen#init(Minecraft, int, int)) */
    public void setWorldAndResolution(Minecraft mc, int width, int height) {
        this.init(mc, width, height);
    }

    public void setGuiSize(int w, int h) {
        this.width = w;
        this.height = h;
    }

    public void initGui() {
    }

    public void handleInput() throws IOException {
    }

    public void handleMouseInput() throws IOException {
        int i = Mouse.getEventX() * this.width / LegacyGui.displayWidth();
        int j = this.height - Mouse.getEventY() * this.height / LegacyGui.displayHeight() - 1;
        int k = Mouse.getEventButton();
        if (Mouse.getEventButtonState()) {
            if (this.mc.options.touchscreen().get() && this.touchValue++ > 0) {
                return;
            }
            this.eventButton = k;
            this.lastMouseEvent = LegacyGui.systemTime();
            this.func_73864_a(i, j, this.eventButton);
        } else if (k != -1) {
            if (this.mc.options.touchscreen().get() && --this.touchValue > 0) {
                return;
            }
            this.eventButton = -1;
            this.mouseReleased(i, j, k);
        } else if (this.eventButton != -1 && this.lastMouseEvent > 0L) {
            long l = LegacyGui.systemTime() - this.lastMouseEvent;
            this.mouseClickMove(i, j, this.eventButton, l);
        }
    }

    public void handleKeyboardInput() throws IOException {
        char c0 = Keyboard.getEventCharacter();
        if (Keyboard.getEventKey() == 0 && c0 >= ' ' || Keyboard.getEventKeyState()) {
            this.func_73869_a(c0, Keyboard.getEventKey());
        }
    }

    public void updateScreen() {
    }

    public void onGuiClosed() {
    }

    public void drawDefaultBackground() {
        this.drawWorldBackground(0);
    }

    public void drawWorldBackground(int tint) {
        if (this.mc.level != null) {
            this.drawGradientRect(0, 0, this.width, this.height, -1072689136, -804253680);
        } else {
            this.drawBackground(tint);
        }
    }

    public void drawBackground(int tint) {
        drawOptionsBackground(this.width, this.height, tint);
    }

    static void drawOptionsBackground(int width, int height, int tint) {
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        LegacyGui.bindTexture(Gui.OPTIONS_BACKGROUND);
        LegacyGL.color(1.0F, 1.0F, 1.0F, 1.0F);
        LegacyGL.Mesh m = LegacyGL.begin(GL11.GL_QUADS);
        m.color(64, 64, 64, 255);
        m.tex(0.0F, (float) height / 32.0F + (float) tint);
        m.vertex(0.0D, height, 0.0D);
        m.tex((float) width / 32.0F, (float) height / 32.0F + (float) tint);
        m.vertex(width, height, 0.0D);
        m.tex((float) width / 32.0F, (float) tint);
        m.vertex(width, 0.0D, 0.0D);
        m.tex(0.0F, (float) tint);
        m.vertex(0.0D, 0.0D, 0.0D);
        m.end();
    }

    public boolean doesGuiPauseGame() {
        return true;
    }

    public void confirmClicked(boolean result, int id) {
    }

    public static boolean isCtrlKeyDown() {
        return Minecraft.ON_OSX ? Keyboard.isKeyDown(219) || Keyboard.isKeyDown(220) : Keyboard.isKeyDown(29) || Keyboard.isKeyDown(157);
    }

    public static boolean isShiftKeyDown() {
        return Keyboard.isKeyDown(42) || Keyboard.isKeyDown(54);
    }

    public static boolean isAltKeyDown() {
        return Keyboard.isKeyDown(56) || Keyboard.isKeyDown(184);
    }

    public static boolean isKeyComboCtrlX(int keyID) {
        return keyID == 45 && isCtrlKeyDown() && !isShiftKeyDown() && !isAltKeyDown();
    }

    public static boolean isKeyComboCtrlV(int keyID) {
        return keyID == 47 && isCtrlKeyDown() && !isShiftKeyDown() && !isAltKeyDown();
    }

    public static boolean isKeyComboCtrlC(int keyID) {
        return keyID == 46 && isCtrlKeyDown() && !isShiftKeyDown() && !isAltKeyDown();
    }

    public static boolean isKeyComboCtrlA(int keyID) {
        return keyID == 30 && isCtrlKeyDown() && !isShiftKeyDown() && !isAltKeyDown();
    }

    public void onResize(Minecraft mcIn, int w, int h) {
        this.setWorldAndResolution(mcIn, w, h);
    }

    // ------------------------------------------------------------------------------------------- 1.12 Gui (superclass)

    protected void drawHorizontalLine(int startX, int endX, int y, int color) {
        if (endX < startX) {
            int i = startX;
            startX = endX;
            endX = i;
        }
        Gui.drawRect(startX, y, endX + 1, y + 1, color);
    }

    protected void drawVerticalLine(int x, int startY, int endY, int color) {
        if (endY < startY) {
            int i = startY;
            startY = endY;
            endY = i;
        }
        Gui.drawRect(x, startY + 1, x + 1, endY, color);
    }

    public static void drawRect(int left, int top, int right, int bottom, int color) {
        Gui.drawRect(left, top, right, bottom, color);
    }

    protected void drawGradientRect(int left, int top, int right, int bottom, int startColor, int endColor) {
        Gui.drawGradientRectZ(left, top, right, bottom, startColor, endColor, this.zLevel);
    }

    public void drawCenteredString(FontRenderer fontRenderer, String text, int x, int y, int color) {
        fontRenderer.drawStringWithShadow(text, (float) (x - fontRenderer.getStringWidth(text) / 2), (float) y, color);
    }

    public void drawString(FontRenderer fontRenderer, String text, int x, int y, int color) {
        fontRenderer.drawStringWithShadow(text, (float) x, (float) y, color);
    }

    public void drawTexturedModalRect(int x, int y, int textureX, int textureY, int width, int height) {
        Gui.drawTexturedModalRectZ(x, y, textureX, textureY, width, height, this.zLevel);
    }

    public void drawTexturedModalRect(float xCoord, float yCoord, int minU, int minV, int maxU, int maxV) {
        Gui.drawTexturedModalRectZ(xCoord, yCoord, minU, minV, maxU, maxV, this.zLevel);
    }

    public void drawTexturedModalRect(int xCoord, int yCoord, TextureAtlasSprite sprite, int widthIn, int heightIn) {
        Gui.drawSpriteZ(xCoord, yCoord, sprite, widthIn, heightIn, this.zLevel);
    }

    public static void drawModalRectWithCustomSizedTexture(int x, int y, float u, float v, int width, int height, float textureWidth, float textureHeight) {
        Gui.drawModalRectWithCustomSizedTexture(x, y, u, v, width, height, textureWidth, textureHeight);
    }

    public static void drawScaledCustomSizeModalRect(int x, int y, float u, float v, int uWidth, int vHeight, int width, int height, float tileWidth, float tileHeight) {
        Gui.drawScaledCustomSizeModalRect(x, y, u, v, uWidth, vHeight, width, height, tileWidth, tileHeight);
    }

    // ------------------------------------------------------------------------------------------- SRG hooks
    // port: a pack script subclassing this with Java.extend overrides the 1.12 SRG names (SuperRailBuilderX:
    // func_73863_a, func_73869_a ...); Nashorn only overrides methods that exist, so the bridge calls these, which
    // fall through to the MCP-named methods that Java subclasses override

    public void func_73863_a(int mouseX, int mouseY, float partialTicks) {
        this.drawScreen(mouseX, mouseY, partialTicks);
    }

    public void func_73876_c() {
        this.updateScreen();
    }

    public void func_146281_b() {
        this.onGuiClosed();
    }

    public boolean func_73868_f() {
        return this.doesGuiPauseGame();
    }

    protected void func_73869_a(char typedChar, int keyCode) throws IOException {
        this.keyTyped(typedChar, keyCode);
    }

    protected void func_73864_a(int mouseX, int mouseY, int mouseButton) throws IOException {
        this.mouseClicked(mouseX, mouseY, mouseButton);
    }
}
