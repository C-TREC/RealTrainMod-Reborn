package tw.com.c_trec.rtmr.serverpack;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Server packs: asked when joining a server with packs the player has not agreed to (or that changed): the server's
 * terms, its packs (with their scripts) and what scripts can do, and the packs' own documents (readme / terms
 * of use, {@link PackDocs}): by default one page per pack after the first, each accepted in turn; with the server's
 * config consentDocs = list, one line per pack on the first page that opens its document when clicked. Declined on any
 * page: nothing is downloaded and the models of the packs are missing as when a pack is not installed.
 */
@Environment(EnvType.CLIENT)
public class ServerPackConsentScreen extends Screen {
    private final Screen parent;
    private final ClientServerPacks.Consent consent;
    private final Consumer<Boolean> answer;
    /** the packs with a document */
    private final List<ClientServerPacks.ConsentPack> docs = new ArrayList<>();
    /** the page shown: 0 the server's terms and packs, k the document of docs[k - 1] (kept by the caller: [0]) */
    private final int[] page;
    /** list mode: the packs whose document is open */
    private final Set<String> open = new HashSet<>();
    private Lines lines;
    private boolean answered;

    public ServerPackConsentScreen(Screen parent, ClientServerPacks.Consent consent, Consumer<Boolean> answer) {
        this(parent, consent, answer, new int[1]);
    }

    /** @param page the page to show, updated as the player goes on (a screen shown again starts there) */
    public ServerPackConsentScreen(Screen parent, ClientServerPacks.Consent consent, Consumer<Boolean> answer, int[] page) {
        super(Component.translatable("rtmr.serverpack.consent.title"));
        this.parent = parent;
        this.consent = consent;
        this.answer = answer;
        this.page = page;
        for (ClientServerPacks.ConsentPack p : consent.packs()) {
            if (!p.doc().isEmpty()) {
                this.docs.add(p);
            }
        }
    }

    /** the pages with a document come after the first (per-pack mode) */
    private int pages() {
        return this.consent.docsPerPack() ? 1 + this.docs.size() : 1;
    }

    @Override
    protected void init() {
        this.page[0] = Math.max(0, Math.min(this.page[0], this.pages() - 1));
        Lines lines = new Lines();
        this.lines = lines;
        int w = this.width - 60;
        if (this.page[0] > 0) {
            this.docPage(lines, this.docs.get(this.page[0] - 1), w);
        } else {
            this.firstPage(lines, w);
        }
        this.addRenderableWidget(lines);
        boolean last = this.page[0] >= this.pages() - 1;
        this.addRenderableWidget(Button.builder(Component.translatable(last ? "rtmr.serverpack.consent.accept" : "rtmr.serverpack.consent.next"),
                b -> {
                    if (last) {
                        this.answer(true);
                    } else {
                        this.page[0]++;
                        this.rebuildWidgets();
                    }
                }).bounds(this.width / 2 - 154, this.height - 28, 150, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("rtmr.serverpack.consent.decline"), b -> this.answer(false))
                .bounds(this.width / 2 + 4, this.height - 28, 150, 20).build());
    }

    private void docPage(Lines lines, ClientServerPacks.ConsentPack p, int w) {
        lines.wrap(Component.literal(p.name()).withStyle(ChatFormatting.YELLOW), w);
        lines.wrap(Component.literal(p.docName()).withStyle(ChatFormatting.GRAY), w);
        lines.blank();
        text(lines, p.doc(), w, 0);
    }

    private static void text(Lines lines, String text, int w, int indent) {
        for (String t : text.split("\\n", -1)) {
            lines.wrap(Component.literal(t), w, indent);
        }
    }

    private void firstPage(Lines lines, int w) {
        lines.wrap(Component.translatable("rtmr.serverpack.consent.intro", this.consent.address(), this.consent.packs().size(),
                String.format("%.1f", this.consent.downloadBytes() / 1048576.0)), w);
        int scripts = this.consent.scripts();
        if (scripts > 0) {
            lines.blank();
            lines.wrap(Component.translatable("rtmr.serverpack.consent.scripts", scripts).withStyle(ChatFormatting.GOLD), w);
        }
        lines.blank();
        for (ClientServerPacks.ConsentPack p : this.consent.packs()) {
            lines.wrap(Component.literal("- ").append(Component.literal(p.name()).withStyle(ChatFormatting.YELLOW)).append(p.scripts() > 0
                    ? Component.literal("  ").append(Component.translatable("rtmr.serverpack.consent.pack_scripts", p.scripts())
                    .withStyle(ChatFormatting.GOLD)) : Component.empty()), w);
        }
        if (!this.consent.terms().isEmpty()) {
            lines.blank();
            lines.wrap(Component.translatable("rtmr.serverpack.consent.terms").withStyle(ChatFormatting.AQUA), w);
            for (String t : this.consent.terms().split("\\R", -1)) {
                lines.wrap(Component.literal(t), w);
            }
        }
        if (!this.docs.isEmpty()) {
            lines.blank();
            if (this.consent.docsPerPack()) {
                lines.wrap(Component.translatable("rtmr.serverpack.consent.docs_next", this.docs.size()).withStyle(ChatFormatting.AQUA), w);
            } else {
                lines.wrap(Component.translatable("rtmr.serverpack.consent.docs").withStyle(ChatFormatting.AQUA), w);
                for (ClientServerPacks.ConsentPack p : this.docs) {
                    boolean shown = this.open.contains(p.name());
                    lines.toggle(Component.literal((shown ? "▾ " : "▸ ") + p.name() + "  ").append(Component.literal(p.docName())
                            .withStyle(ChatFormatting.GRAY)), w, () -> {
                        if (!this.open.remove(p.name())) {
                            this.open.add(p.name());
                        }
                        double scroll = this.lines.getScrollAmount();
                        this.rebuildWidgets();
                        this.lines.setScrollAmount(scroll);
                    });
                    if (shown) {
                        text(lines, p.doc(), w - 12, 12);
                        lines.blank();
                    }
                }
            }
        }
    }

    private void answer(boolean ok) {
        if (!this.answered) {
            this.answered = true;
            this.minecraft.setScreen(this.parent);
            this.answer.accept(ok);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false; // the game goes on behind it (multiplayer anyway)
    }

    @Override
    public void onClose() {
        this.answer(false); // Esc: declined
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g); // 1.20.1: Screen#render does not draw the background
        super.render(g, mouseX, mouseY, partialTick);
        Component title = this.page[0] > 0 ? Component.translatable("rtmr.serverpack.consent.doc_title", this.page[0], this.docs.size())
                : this.title;
        g.drawCenteredString(this.font, title, this.width / 2, 10, 0xFFFFFF);
    }

    private final class Lines extends ObjectSelectionList<Lines.Line> {
        Lines() {
            super(ServerPackConsentScreen.this.minecraft, ServerPackConsentScreen.this.width, ServerPackConsentScreen.this.height - 64, 28,
                    ServerPackConsentScreen.this.height - 36, 11);
            this.setRenderTopAndBottom(false);
        }

        void wrap(Component c, int width) {
            this.wrap(c, width, 0);
        }

        void wrap(Component c, int width, int indent) {
            List<FormattedCharSequence> split = ServerPackConsentScreen.this.font.split(c, width);
            if (split.isEmpty()) {
                this.blank();
            }
            for (FormattedCharSequence s : split) {
                this.addEntry(new Line(s, indent, null));
            }
        }

        /** a line that does something when clicked */
        void toggle(Component c, int width, Runnable onClick) {
            for (FormattedCharSequence s : ServerPackConsentScreen.this.font.split(c, width)) {
                this.addEntry(new Line(s, 0, onClick));
            }
        }

        void blank() {
            this.addEntry(new Line(FormattedCharSequence.EMPTY, 0, null));
        }

        @Override
        public int getRowWidth() {
            return this.width - 40;
        }

        @Override
        protected int getScrollbarPosition() {
            return this.width - 10; // at the right edge, not over the text (the default is the middle + 124)
        }

        final class Line extends ObjectSelectionList.Entry<Line> {
            private final FormattedCharSequence text;
            private final int indent;
            private final Runnable onClick;

            Line(FormattedCharSequence text, int indent, Runnable onClick) {
                this.text = text;
                this.indent = indent;
                this.onClick = onClick;
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (this.onClick != null && button == 0) {
                    this.onClick.run();
                    return true;
                }
                return false;
            }

            @Override
            public Component getNarration() {
                return Component.empty();
            }

            @Override
            public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
                int color = this.onClick == null ? 0xFFFFFF : hovered ? 0xFFFF55 : 0x55FFFF;
                g.drawString(ServerPackConsentScreen.this.font, this.text, left + this.indent, top, color, false);
            }
        }
    }
}
