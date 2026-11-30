package tw.com.c_trec.rtmr.compat.script.gui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import tw.com.c_trec.rtmr.compat.script.KaizPatchXPacks;
import tw.com.c_trec.rtmr.compat.script.PackPersona;

import java.util.List;

/**
 * "KaizPatchX compatibility" (user decision 2026-11-30): the installed packs whose scripts check for KaizPatchX (only
 * those, KaizPatchXPacks), one row each with a "1.12 / KaizPatchX" toggle (PackPersona) and a "recommended" marker for
 * packs verified to benefit. Done writes rtm.cfg; the change applies the next time the packs load. Opened from the RTM
 * config screen (Script category) and the pack manager has the same toggle per pack.
 */
@Environment(EnvType.CLIENT)
public final class KaizPatchXScreen extends Screen {
    private static final int ROW = 22;
    private final Screen parent;
    private List<KaizPatchXPacks.Entry> packs;
    private String list;
    private int scroll;

    public KaizPatchXScreen(Screen parent) {
        super(Component.translatable("rtm.kpx.title"));
        this.parent = parent;
        this.list = PackPersona.packs();
    }

    private int top() {
        return 52;
    }

    private int rowsVisible() {
        return Math.max(1, (this.height - this.top() - 36) / ROW);
    }

    @Override
    protected void init() {
        if (this.packs == null) this.packs = KaizPatchXPacks.withChecks();
        this.scroll = Math.max(0, Math.min(this.scroll, this.packs.size() - this.rowsVisible()));
        int bw = 90, x = this.width / 2 + 60;
        for (int i = 0; i < this.rowsVisible() && this.scroll + i < this.packs.size(); i++) {
            KaizPatchXPacks.Entry e = this.packs.get(this.scroll + i);
            this.addRenderableWidget(Button.builder(label(e), b -> {
                this.list = PackPersona.withPack(this.list, e.fileName(), !PackPersona.isPersonaPack(this.list, e.fileName()));
                b.setMessage(label(e));
            }).bounds(x, this.top() + i * ROW, bw, 20).build());
        }
        int y = this.height - 28;
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
            KaizPatchXClient.save(this.list);
            this.onClose();
        }).bounds(this.width / 2 - 154, y, 150, 20).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose()).bounds(this.width / 2 + 4, y, 150, 20).build());
    }

    private Component label(KaizPatchXPacks.Entry e) {
        return PackPersona.isPersonaPack(this.list, e.fileName())
                ? Component.translatable("rtm.kpx.mode.kpx").withStyle(net.minecraft.ChatFormatting.GREEN)
                : Component.translatable("rtm.kpx.mode.112");
    }

    /** dev self-test: toggles a pack's row like a click and returns the working list */
    public String toggleForTest(String fileName) {
        this.list = PackPersona.withPack(this.list, fileName, !PackPersona.isPersonaPack(this.list, fileName));
        return this.list;
    }

    public List<KaizPatchXPacks.Entry> packsForTest() {
        if (this.packs == null) this.packs = KaizPatchXPacks.withChecks();
        return this.packs;
    }

    public void doneForTest() {
        KaizPatchXClient.save(this.list);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int max = Math.max(0, this.packs.size() - this.rowsVisible());
        int s = Math.max(0, Math.min(max, this.scroll - (int) Math.signum(delta)));
        if (s != this.scroll) {
            this.scroll = s;
            this.rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFFFFF);
        g.drawCenteredString(this.font, Component.translatable("rtm.kpx.note1"), this.width / 2, 22, 0xAAAAAA);
        g.drawCenteredString(this.font, Component.translatable("rtm.kpx.note2"), this.width / 2, 34, 0xFFFF55);
        if (PackPersona.serverPacks() != null && !this.minecraft.hasSingleplayerServer()) {
            g.drawCenteredString(this.font, Component.translatable("rtm.kpx.on_server"), this.width / 2, this.height - 42, 0xFF8855);
        }
        if (this.packs.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("rtm.kpx.none"), this.width / 2, this.top() + 6, 0xFFFFFF);
        }
        int textRight = this.width / 2 + 54;
        for (int i = 0; i < this.rowsVisible() && this.scroll + i < this.packs.size(); i++) {
            KaizPatchXPacks.Entry e = this.packs.get(this.scroll + i);
            int y = this.top() + i * ROW + 6;
            String name = e.displayName();
            int left = this.width / 2 - 200;
            if (PackPersona.isRecommended(e.fileName())) {
                Component rec = Component.translatable("rtm.kpx.recommended");
                g.drawString(this.font, rec, textRight - this.font.width(rec), y, 0x55FF55);
                textRight -= this.font.width(rec) + 4;
            }
            g.drawString(this.font, this.font.plainSubstrByWidth(name, Math.max(10, textRight - left)), left, y, 0xFFFFFF);
            textRight = this.width / 2 + 54;
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}
