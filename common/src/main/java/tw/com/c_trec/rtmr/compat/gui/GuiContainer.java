package tw.com.c_trec.rtmr.compat.gui;

import com.google.common.collect.Lists;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * 1.12 {@code net.minecraft.client.gui.inventory.GuiContainer} on a 1.20 {@link AbstractContainerScreen}: the 1.12
 * drawing / input entry points as in {@link GuiScreen}, slot drawing and slot clicking (drag splitting, double click,
 * hotbar keys, ...) by the vanilla container screen.
 * <p>
 * 1.12 drawScreen order is kept: {@link #drawScreen} runs the vanilla container render, whose background hook draws
 * {@link #drawGuiContainerBackgroundLayer} + the buttons, then the slots, then the label hook draws
 * {@link #drawGuiContainerForegroundLayer} (translated by guiLeft / guiTop), then the held item. xSize / ySize /
 * guiLeft / guiTop are the 1.12 fields and are copied to the vanilla layout before vanilla code runs.
 */
@Environment(EnvType.CLIENT)
public abstract class GuiContainer extends AbstractContainerScreen<AbstractContainerMenu> implements LegacyScreenInput.Target, LegacyScreen {
    public static final ResourceLocation INVENTORY_BACKGROUND = new ResourceLocation("textures/gui/container/inventory.png");

    public Minecraft mc;
    protected RenderItem itemRender;
    protected List<GuiButton> buttonList = Lists.newArrayList();
    public boolean allowUserInput;
    protected FontRenderer fontRenderer;
    protected GuiButton selectedButton;
    public float zLevel;

    protected int xSize = 176;
    protected int ySize = 166;
    public AbstractContainerMenu inventorySlots;
    protected int guiLeft;
    protected int guiTop;
    /** 1.12 dragSplittingSlots = the vanilla quick craft slot set */
    protected final Set<Slot> dragSplittingSlots;

    private int eventButton;
    private long lastMouseEvent;
    private int touchValue;
    private boolean focused;
    private final LegacyScreenInput input = new LegacyScreenInput(this);

    public GuiContainer(AbstractContainerMenu inventorySlotsIn) {
        super(inventorySlotsIn, Minecraft.getInstance().player.getInventory(), Component.empty());
        this.inventorySlots = inventorySlotsIn;
        this.dragSplittingSlots = this.quickCraftSlots;
        this.mc = Minecraft.getInstance();
        this.itemRender = RenderItem.get();
        this.fontRenderer = FontRenderer.get();
    }

    private void syncLayout() {
        this.imageWidth = this.xSize;
        this.imageHeight = this.ySize;
        this.leftPos = this.guiLeft;
        this.topPos = this.guiTop;
    }

    // ------------------------------------------------------------------------------------------- 1.20 bridge

    @Override
    protected void init() {
        this.mc = this.minecraft;
        this.itemRender = RenderItem.get();
        this.fontRenderer = FontRenderer.get();
        this.buttonList.clear();
        this.initGui();
        this.syncLayout();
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

    // port (1.20.1): AbstractContainerScreen#render calls renderBg itself (hooks after it run, e.g. REI's item list via
    // architectury RENDER_CONTAINER_BACKGROUND) and never renderBackground: no vanilla dimming to skip. 1.12 GUIs dim
    // themselves (drawDefaultBackground in their drawScreen).

    /** vanilla render: background hook = 1.12 background layer + buttons (GuiScreen#drawScreen) */
    @Override
    protected void renderBg(GuiGraphics g, float partialTicks, int mouseX, int mouseY) {
        LegacyGui.begin(g);
        try {
            this.drawGuiContainerBackgroundLayer(partialTicks, mouseX, mouseY);
            GL11.glDisable(0x803A);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            for (int i = 0; i < this.buttonList.size(); ++i) {
                this.buttonList.get(i).drawButton(this.mc, mouseX, mouseY, partialTicks);
            }
            RenderHelper.enableGUIStandardItemLighting();
        } finally {
            LegacyGui.end();
        }
    }

    /** vanilla render: label hook (pose translated by leftPos / topPos) = 1.12 foreground layer */
    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        LegacyGui.begin(g);
        try {
            RenderHelper.disableStandardItemLighting();
            this.drawGuiContainerForegroundLayer(mouseX, mouseY);
            RenderHelper.enableGUIStandardItemLighting();
        } finally {
            LegacyGui.end();
        }
    }

    @Override
    protected void containerTick() {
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
    protected void slotClicked(Slot slot, int slotId, int mouseButton, ClickType type) {
        this.handleMouseClick(slot, slotId, mouseButton, type);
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
        return true;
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

    // ------------------------------------------------------------------------------------------- 1.12 GuiContainer

    /** 1.12: sets mc / size and re-runs initGui (1.20: Screen#init(Minecraft, int, int)) */
    public void setWorldAndResolution(Minecraft mc, int width, int height) {
        this.init(mc, width, height);
    }

    public void onResize(Minecraft mcIn, int w, int h) {
        this.setWorldAndResolution(mcIn, w, h);
    }

    public void initGui() {
        this.mc.player.containerMenu = this.inventorySlots;
        this.guiLeft = (this.width - this.xSize) / 2;
        this.guiTop = (this.height - this.ySize) / 2;
    }

    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        GuiGraphics g = LegacyGui.graphics();
        if (g == null) return;
        this.syncLayout();
        super.render(g, mouseX, mouseY, partialTicks);
    }

    protected void renderHoveredToolTip(int x, int y) {
        GuiGraphics g = LegacyGui.graphics();
        if (g != null && this.menu.getCarried().isEmpty() && this.hoveredSlot != null && this.hoveredSlot.hasItem()) {
            GuiScreen.renderItemToolTip(this.hoveredSlot.getItem(), x, y);
        }
    }

    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
    }

    protected abstract void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY);

    public Slot getSlotUnderMouse() {
        return this.hoveredSlot;
    }

    public int getGuiLeft() {
        return this.guiLeft;
    }

    public int getGuiTop() {
        return this.guiTop;
    }

    public int getXSize() {
        return this.xSize;
    }

    public int getYSize() {
        return this.ySize;
    }

    protected boolean isPointInRegion(int rectX, int rectY, int rectWidth, int rectHeight, int pointX, int pointY) {
        int i = this.guiLeft;
        int j = this.guiTop;
        pointX = pointX - i;
        pointY = pointY - j;
        return pointX >= rectX - 1 && pointX < rectX + rectWidth + 1 && pointY >= rectY - 1 && pointY < rectY + rectHeight + 1;
    }

    protected void handleMouseClick(Slot slotIn, int slotId, int mouseButton, ClickType type) {
        super.slotClicked(slotIn, slotId, mouseButton, type);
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
        this.syncLayout();
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (this.selectedButton != null && state == 0) {
            this.selectedButton.mouseReleased(mouseX, mouseY);
            this.selectedButton = null;
        }
        this.syncLayout();
        super.mouseReleased(mouseX, mouseY, state);
    }

    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        this.syncLayout();
        super.mouseDragged(mouseX, mouseY, clickedMouseButton, 0.0D, 0.0D);
    }

    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        int key;
        int scan;
        int mods;
        if (keyCode != 0 && Keyboard.fromGlfw(this.input.glfwKey) == keyCode) {
            key = this.input.glfwKey;
            scan = this.input.glfwScan;
            mods = this.input.glfwMods;
        } else {
            key = Keyboard.toGlfw(keyCode);
            scan = 0;
            mods = 0;
        }
        if (key >= 0) {
            this.syncLayout();
            super.keyPressed(key, scan, mods);
        }
    }

    /** 1.12: vanilla hotbar number keys on the hovered slot (done by the vanilla key handling here) */
    protected boolean checkHotbarKeys(int keyCode) {
        int key = Keyboard.toGlfw(keyCode);
        return key >= 0 && super.checkHotbarKeyPressed(key, 0);
    }

    public void onGuiClosed() {
        super.removed();
    }

    public boolean doesGuiPauseGame() {
        return false;
    }

    public void updateScreen() {
    }

    protected void actionPerformed(GuiButton button) throws IOException {
    }

    // ------------------------------------------------------------------------------------------- 1.12 GuiScreen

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

    protected <T extends GuiButton> T addButton(T buttonIn) {
        this.buttonList.add(buttonIn);
        return buttonIn;
    }

    public void drawDefaultBackground() {
        this.drawWorldBackground(0);
    }

    public void drawWorldBackground(int tint) {
        if (this.mc.level != null) {
            this.drawGradientRect(0, 0, this.width, this.height, -1072689136, -804253680);
        } else {
            GuiScreen.drawOptionsBackground(this.width, this.height, tint);
        }
    }

    protected void renderToolTip(net.minecraft.world.item.ItemStack stack, int x, int y) {
        GuiScreen.renderItemToolTip(stack, x, y);
    }

    public void drawHoveringText(String text, int x, int y) {
        this.drawHoveringText(Arrays.asList(text), x, y);
    }

    public void drawHoveringText(List<String> textLines, int x, int y) {
        GuiScreen.drawHoveringText(textLines, x, y, this.width, this.height, z -> this.zLevel = z);
    }

    public void setFocused(boolean hasFocusedControlIn) {
        this.focused = hasFocusedControlIn;
    }

    public boolean isFocused() {
        return this.focused;
    }

    // ------------------------------------------------------------------------------------------- 1.12 Gui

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
