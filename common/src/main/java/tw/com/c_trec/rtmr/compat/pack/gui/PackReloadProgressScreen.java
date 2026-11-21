package tw.com.c_trec.rtmr.compat.pack.gui;

import tw.com.c_trec.rtmr.compat.pack.RtmPackManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;

/**
 * port addition (pack manager): progress of a pack reload. Reads {@link RtmPackManager#currentStatus()} on the render
 * thread (the reload thread only publishes an immutable status), shows the result when the reload finished, Done returns
 * to the parent screen (closes to the game when the parent is null).
 */
@Environment(EnvType.CLIENT)
public class PackReloadProgressScreen extends Screen {
    private final Screen parent;
    /** null: wait for whatever reload runs (mode switch) */
    private final CompletableFuture<RtmPackManager.Result> future;
    private RtmPackManager.Result result;
    private Button doneButton;
    private int idleTicks;

    public PackReloadProgressScreen(Screen parent, CompletableFuture<RtmPackManager.Result> future) {
        super(Component.translatable("rtm.packmgr.reloading"));
        this.parent = parent;
        this.future = future;
    }

    @Override
    protected void init() {
        this.doneButton = this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
                .bounds(this.width / 2 - 50, this.height / 2 + 50, 100, 20).build());
        this.doneButton.visible = this.result != null;
    }

    @Override
    public void tick() {
        if (this.result != null) return;
        if (this.future != null) {
            if (this.future.isDone()) this.result = this.future.getNow(null);
        } else if (!RtmPackManager.isReloading() && ++this.idleTicks > 10) {
            this.result = RtmPackManager.lastResult();
        }
        if (this.result != null && this.doneButton != null) this.doneButton.visible = true;
    }

    public RtmPackManager.Result result() {
        return this.result;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return this.result != null;
    }

    @Override
    public boolean isPauseScreen() {
        return false; // the integrated server keeps running: the commit waits for its thread
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g); // port (1.20.1): Screen#render does not draw the background
        super.render(g, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        int cy = this.height / 2;
        g.drawCenteredString(this.font, this.title, cx, cy - 50, 0xFFFFFF);
        if (this.result == null) {
            RtmPackManager.Status s = RtmPackManager.currentStatus();
            String label = s == null || s.label() == null ? "" : s.label().startsWith("rtm.packmgr.") ? Component.translatable(s.label()).getString() : s.label();
            g.drawCenteredString(this.font, PackManagerScreen.fit(this.font, label, this.width - 40), cx, cy - 20, 0xC0C0C0);
            int w = 200, x = cx - w / 2, y = cy;
            g.fill(x - 1, y - 1, x + w + 1, y + 7, 0xFF808080);
            g.fill(x, y, x + w, y + 6, 0xFF000000);
            if (s != null && s.max() > 0 && s.value() >= 0) {
                g.fill(x, y, x + (int) (w * Math.min(1.0, s.value() / (double) s.max())), y + 6, 0xFF40C040);
                g.drawCenteredString(this.font, s.value() + " / " + s.max(), cx, y + 12, 0xA0A0A0);
            }
        } else if (this.result.success()) {
            g.drawCenteredString(this.font, PackManagerScreen.fit(this.font, Component.translatable("rtm.packmgr.done", this.result.packFiles(), this.result.modelSets(), this.result.millis()).getString(), this.width - 20),
                    cx, cy - 20, 0x80FF80);
            if (this.result.failedModels() > 0) {
                g.drawCenteredString(this.font, PackManagerScreen.fit(this.font, Component.translatable("rtm.packmgr.done_skipped", this.result.failedModels()).getString(), this.width - 20), cx, cy, 0xFFFF60);
            }
        } else {
            g.drawCenteredString(this.font, Component.translatable("rtm.packmgr.failed"), cx, cy - 20, 0xFF6060);
            g.drawCenteredString(this.font, PackManagerScreen.fit(this.font, this.result.message(), this.width - 40), cx, cy, 0xC0C0C0);
        }
    }
}
