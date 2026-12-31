package tw.com.c_trec.rtmr.train.controller;

import jp.ngt.rtm.RTMConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The buttons of the train controller: one row per function, set like Minecraft's own keys (click the row, then press the
 * controller's button). Also shows whether a controller is connected and where its lever is. Opened from the RTM config
 * screen; Done writes rtm.cfg.
 */
@Environment(EnvType.CLIENT)
public final class TrainControllerScreen extends Screen {
    private static final int LIST_TOP = 48;
    private static final int ROW_HEIGHT = 22;
    private static final int FOOTER_HEIGHT = 36;
    private static final int BINDING_WIDTH = 90;
    private static final int CLEAR_WIDTH = 50;
    private static final int GAP = 4;

    private final Screen parent;
    private final ControllerBindings bindings = ControllerBindings.fromText(RTMConfig.trainControllerButtons.toText());
    /** the function that gets the next button pressed */
    @Nullable
    ControllerAction waiting;

    public TrainControllerScreen(Screen parent) {
        super(Component.translatable("rtm.controller.title"));
        this.parent = parent;
    }

    /** the text form of the bindings into rtm.cfg */
    public static void save(String text) {
        RTMConfig.cfg.get("Train", ControllerBindings.CONFIG_KEY, ControllerBindings.DEFAULT_TEXT).set(text);
        RTMConfig.syncConfig();
    }

    static Component buttonName(@Nullable ControllerButton button) {
        return button == null ? Component.translatable("key.keyboard.unknown") : Component.translatable("rtm.controller.button." + button.id);
    }

    @Override
    protected void init() {
        this.addRenderableWidget(new ActionList());
        int y = this.height - 28;
        int width = 100;
        int x = this.width / 2 - width / 2;
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
            save(this.bindings.toText());
            this.onClose();
        }).bounds(x - width - GAP, y, width, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("controls.reset"), b -> {
            ControllerBindings defaults = ControllerBindings.defaults();
            for (ControllerAction action : ControllerAction.values()) {
                this.bindings.set(action, defaults.get(action));
            }
            this.waiting = null;
        }).bounds(x, y, width, 20).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose()).bounds(x + width + GAP, y, width, 20).build());
    }

    @Override
    public void tick() {
        if (this.waiting == null) {
            return;
        }
        for (ControllerButton button : TrainControllerClient.pressedNow()) {
            if (button.isBindable()) {
                this.bindings.set(this.waiting, button);
                this.waiting = null;
                return;
            }
        }
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (this.waiting != null && key == GLFW.GLFW_KEY_ESCAPE) {
            this.waiting = null;
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFFFFF);
        ControllerState state = TrainControllerClient.state();
        Component status = state == null ? Component.translatable("rtm.controller.none").withStyle(ChatFormatting.GRAY)
                : Component.translatable("rtm.controller.connected", state.name(), state.lever().name()).withStyle(ChatFormatting.GREEN);
        g.drawCenteredString(this.font, status, this.width / 2, 20, 0xFFFFFF);
        g.drawCenteredString(this.font, Component.translatable("rtm.controller.note"), this.width / 2, 33, 0xAAAAAA);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    private final class ActionList extends ContainerObjectSelectionList<ActionRow> {
        ActionList() {
            super(TrainControllerScreen.this.minecraft, TrainControllerScreen.this.width, TrainControllerScreen.this.height, LIST_TOP,
                    TrainControllerScreen.this.height - FOOTER_HEIGHT, ROW_HEIGHT);
            for (ControllerAction action : ControllerAction.values()) {
                this.addEntry(new ActionRow(action));
            }
        }

        @Override
        public int getRowWidth() {
            return Math.min(320, this.width - 24);
        }

        @Override
        protected int getScrollbarPosition() {
            return this.width / 2 + this.getRowWidth() / 2 + 6;
        }
    }

    private final class ActionRow extends ContainerObjectSelectionList.Entry<ActionRow> {
        private final ControllerAction action;
        private final Button binding;
        private final Button clear;

        ActionRow(ControllerAction action) {
            this.action = action;
            this.binding = Button.builder(CommonComponents.EMPTY, b -> TrainControllerScreen.this.waiting = action).size(BINDING_WIDTH, 20).build();
            this.clear = Button.builder(Component.translatable("rtm.controller.clear"), b -> {
                TrainControllerScreen.this.bindings.set(action, null);
                TrainControllerScreen.this.waiting = null;
            }).size(CLEAR_WIDTH, 20).build();
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
            ControllerButton button = TrainControllerScreen.this.bindings.get(this.action);
            Component name = buttonName(button);
            this.binding.setMessage(TrainControllerScreen.this.waiting != this.action ? name
                    : Component.literal("> ").append(name.copy().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE)).append(" <").withStyle(ChatFormatting.YELLOW));
            this.clear.active = button != null;
            this.clear.setPosition(left + width - CLEAR_WIDTH - GAP, top);
            this.binding.setPosition(this.clear.getX() - GAP - BINDING_WIDTH, top);
            g.drawString(TrainControllerScreen.this.font, Component.translatable("rtm.controller.action." + this.action.id), left, top + 6, 0xFFFFFF);
            this.binding.render(g, mouseX, mouseY, partialTick);
            this.clear.render(g, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.binding, this.clear);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.binding, this.clear);
        }
    }
}
