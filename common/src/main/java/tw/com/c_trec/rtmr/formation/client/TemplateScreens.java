package tw.com.c_trec.rtmr.formation.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import tw.com.c_trec.rtmr.formation.FormationPlan;

import java.util.ArrayList;
import java.util.List;

/** Formation tool, client side: saving the formation as a template and loading one */
@Environment(EnvType.CLIENT)
public final class TemplateScreens {
    private static final int W = 220;

    private TemplateScreens() {
    }

    /** the name of the new template; an existing name is replaced */
    public static final class Save extends Screen {
        private final FormationScreen parent;
        private EditBox name;
        private Button save;

        public Save(FormationScreen parent) {
            super(Component.translatable("rtmr.formation.template.save_title"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int x = (this.width - W) / 2, y = this.height / 2 - 40;
            this.name = this.addRenderableWidget(new EditBox(this.font, x + 8, y + 26, W - 16, 20, Component.translatable("rtmr.formation.template.name")));
            this.name.setMaxLength(64);
            this.name.setResponder(s -> this.updateSave());
            this.save = this.addRenderableWidget(FormationWidgets.framed(Button.builder(Component.translatable("rtmr.formation.template.save"), b -> {
                FormationTemplates.put(this.name.getValue().trim(), this.parent.plan);
                this.minecraft.setScreen(this.parent);
            }).bounds(x + 8, y + 58, (W - 20) / 2, 20)));
            this.addRenderableWidget(FormationWidgets.framed(Button.builder(Component.translatable("gui.cancel"), b -> this.minecraft.setScreen(this.parent))
                    .bounds(x + 12 + (W - 20) / 2, y + 58, (W - 20) / 2, 20)));
            this.setInitialFocus(this.name);
            this.updateSave();
        }

        private void updateSave() {
            this.save.active = !this.name.getValue().trim().isEmpty();
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            this.renderBackground(g);
            int x = (this.width - W) / 2, y = this.height / 2 - 40;
            FormationWidgets.nine(g, FormationWidgets.WINDOW, x, y, W, 88, 4);
            g.drawString(this.font, this.title, x + 8, y + 10, 0x404040, false);
            String n = this.name.getValue().trim();
            if (!n.isEmpty() && FormationTemplates.exists(n)) {
                g.drawString(this.font, Component.translatable("rtmr.formation.template.replace").withStyle(ChatFormatting.DARK_RED), x + 8, y + 48, 0x800000, false);
            }
            super.render(g, mx, my, pt);
        }

        @Override
        public void onClose() {
            this.minecraft.setScreen(this.parent);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    /** the templates, newest first: click one to load it; the cross deletes it (click twice) */
    public static final class Load extends Screen {
        private int rows() {
            return Math.max(2, Math.min(7, (this.height - 76) / 24));
        }
        private final FormationScreen parent;
        private int scroll;
        private String confirmDelete;
        private final List<Button> rowButtons = new ArrayList<>();

        public Load(FormationScreen parent) {
            super(Component.translatable("rtmr.formation.template.load_title"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            this.rowButtons.clear();
            int x = (this.width - W) / 2, y = Math.max(4, (this.height - (24 + this.rows() * 24 + 34)) / 2);
            List<FormationTemplates.Template> all = FormationTemplates.all();
            this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, all.size() - this.rows())));
            for (int k = 0; k < this.rows() && this.scroll + k < all.size(); ++k) {
                FormationTemplates.Template t = all.get(this.scroll + k);
                boolean missing = false;
                for (FormationPlan.Car c : t.plan().cars) if (FormationPlan.trainSet(c.model) == null) missing = true;
                MutableComponent label = Component.translatable("rtmr.formation.template.entry", t.name(), t.plan().cars.size());
                if (missing) label.withStyle(ChatFormatting.RED);
                this.addRenderableWidget(FormationWidgets.framed(Button.builder(label, b -> {
                    this.parent.load(t.plan());
                    this.minecraft.setScreen(this.parent);
                }).bounds(x + 8, y + 24 + k * 24, W - 40, 20)));
                boolean confirm = t.name().equals(this.confirmDelete);
                this.addRenderableWidget(FormationWidgets.framed(Button.builder(confirm ? Component.literal("?").withStyle(ChatFormatting.RED) : Component.literal("×"), b -> {
                    if (t.name().equals(this.confirmDelete)) {
                        FormationTemplates.remove(t.name());
                        this.confirmDelete = null;
                    } else {
                        this.confirmDelete = t.name();
                    }
                    this.rebuildWidgets();
                }).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(confirm ? "rtmr.formation.template.delete_confirm" : "rtmr.formation.template.delete")))
                        .bounds(x + W - 28, y + 24 + k * 24, 20, 20)));
            }
            this.addRenderableWidget(FormationWidgets.framed(Button.builder(Component.translatable("gui.cancel"), b -> this.minecraft.setScreen(this.parent))
                    .bounds(x + 8, y + 24 + this.rows() * 24 + 6, W - 16, 20)));
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double delta) {
            this.scroll -= (int) Math.signum(delta);
            this.rebuildWidgets();
            return true;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            this.renderBackground(g);
            int x = (this.width - W) / 2, y = Math.max(4, (this.height - (24 + this.rows() * 24 + 34)) / 2);
            FormationWidgets.nine(g, FormationWidgets.WINDOW, x, y, W, 24 + this.rows() * 24 + 34, 4);
            g.drawString(this.font, this.title, x + 8, y + 9, 0x404040, false);
            if (FormationTemplates.all().isEmpty()) {
                g.drawCenteredString(this.font, Component.translatable("rtmr.formation.template.none"), this.width / 2, y + 60, 0x808080);
            }
            super.render(g, mx, my, pt);
        }

        @Override
        public void onClose() {
            this.minecraft.setScreen(this.parent);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
