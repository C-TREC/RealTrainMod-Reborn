package tw.com.c_trec.rtmr.compat.pack.gui;

import tw.com.c_trec.rtmr.compat.pack.PackLoadReport;
import tw.com.c_trec.rtmr.compat.pack.RtmPackManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** port addition (pack manager): the models of one pack that failed to load, with the reason (PackLoadReport) */
@Environment(EnvType.CLIENT)
public class FailedModelsScreen extends Screen {
    private final Screen parent;
    private final RtmPackManager.PackInfo pack;

    public FailedModelsScreen(Screen parent, RtmPackManager.PackInfo pack) {
        super(Component.translatable("rtm.packmgr.failed_models", pack.displayName()));
        this.parent = parent;
        this.pack = pack;
    }

    @Override
    protected void init() {
        Lines lines = new Lines();
        for (PackLoadReport.Failure f : this.pack.failedModels()) {
            lines.text(Component.literal("§e" + f.model() + "§7 (" + f.type() + ")  " + f.file()));
            for (FormattedCharSequence s : this.font.split(Component.literal("§c  " + f.reason()), this.width - 60)) {
                lines.line(s);
            }
        }
        this.addRenderableWidget(lines);
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> this.onClose())
                .bounds(this.width / 2 - 50, this.height - 28, 100, 20).build());
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g); // port (1.20.1): Screen#render does not draw the background
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);
    }

    private final class Lines extends ObjectSelectionList<Lines.Line> {
        Lines() {
            // port (1.20.1): (width, height, y0, y1, itemHeight); no dirt bands above / below (1.20.4 lists have none)
            super(FailedModelsScreen.this.minecraft, FailedModelsScreen.this.width, FailedModelsScreen.this.height - 64, 28,
                    FailedModelsScreen.this.height - 36, 11);
            this.setRenderTopAndBottom(false);
        }

        void text(Component c) {
            this.line(c.getVisualOrderText());
        }

        void line(FormattedCharSequence s) {
            this.addEntry(new Line(s));
        }

        @Override
        public int getRowWidth() {
            return this.width - 40;
        }

        final class Line extends ObjectSelectionList.Entry<Line> {
            private final FormattedCharSequence text;

            Line(FormattedCharSequence text) {
                this.text = text;
            }

            @Override
            public Component getNarration() {
                return Component.empty();
            }

            @Override
            public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
                g.drawString(FailedModelsScreen.this.font, this.text, left, top, 0xFFFFFF, false);
            }
        }
    }
}
