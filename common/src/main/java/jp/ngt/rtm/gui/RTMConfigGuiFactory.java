/*
 *
 *  * RealTrainMod
 *  *
 *  * Original code (c) NGT-5479 (RealTrainMod), distributed with permission; see LICENSE.txt.
 *  * Modifications (c) 2021 Kaiz_JP and other contributors (KaizPatchX).
 *  * Modifications (c) 2026 Applepie and other contributors (AppleExtended).
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): rewritten for Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * The KaizPatchX, AppleExtended and RealTrainMod:Reborn changes are licensed under the GNU Lesser
 *  * General Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.gui;

import com.anatawa12.fixRtm.asm.config.MainConfig;
import jp.apple.appleextended.config.AppleConfig;
import jp.apple.appleextended.config.AppleConfigHandler;
import tw.com.c_trec.rtmr.client.FixRtmConfigClient;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;
import jp.ngt.rtm.RTMConfig;
import tw.com.c_trec.rtmr.compat.config.LegacyConfiguration;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiCheckBox;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;
import tw.com.c_trec.rtmr.compat.gui.GuiTextField;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * KaizPatchX {@code RTMConfigGuiFactory}: the mod's config screen, a Forge
 * {@code GuiConfig} listing every property of every category of the RTM config in one list (title "RealTrainMod"),
 * here reimplemented on the compat screens with GuiConfig's layout: label column, value control (boolean button
 * "true"/"false" in green/red, text field for numbers / strings), per-row undo (↶) and reset-to-default (☄) buttons, and
 * "Done" / "Undo changes" / "Reset to default" / "Apply globally" at the bottom. Done writes config/rtm.cfg and re-syncs
 * the values (KaizPatchX: OnConfigChangedEvent -> RTMConfig.syncConfig). The properties are the port's RTM config (the
 * 1.12.2 RTM.cfg set, see {@link RTMConfig}); KaizPatchX's own RTM.cfg had other 1.7.10 properties.
 * Opened from Mod Menu's config button (KaizPatchX: Forge's mod list "Config"), see tw.com.c_trec.rtmr.client.RTMModMenu.
 */
@Environment(EnvType.CLIENT)
public final class RTMConfigGuiFactory {
    private RTMConfigGuiFactory() {
    }

    public static Screen createConfigGui(Screen parent) {
        return new RTMConfigGui(parent);
    }

    public static class RTMConfigGui extends GuiScreen {
        private static final String UNDO_CHAR = "↶";
        private static final String RESET_CHAR = "☄";
        private static final int SLOT_HEIGHT = 20;
        private static final String RESTART_MARK = " §c*";
        private static final String ELLIPSIS = "…";
        /** free space kept at the left and right edge of the screen */
        private static final int MARGIN = 4;

        private final Screen parentScreen;
        private final String title;
        /** Forge GuiConfig#titleLine2 (category path of a child screen), null for none */
        private final String titleLine2;
        /** Done with changed values: re-reads the config into the mod's fields and saves it (Forge OnConfigChangedEvent) */
        private final Runnable sync;
        /** hover text of a row label, null for none */
        private final java.util.function.Function<LegacyConfiguration.Property, List<String>> tooltip;
        private final List<Entry> entries = new ArrayList<>();
        /** the heading rows: fixRTM's and AppleExtended's options follow the RTM ones, each under its own */
        private final List<Header> headers = new ArrayList<>();
        private int scroll;
        private int top, bottom;
        private int labelX, labelWidth, controlX, controlWidth, resetX;
        private GuiCheckBox chkApplyGlobally;

        public RTMConfigGui(Screen parentScreen) {
            this(parentScreen, "RealTrainMod", null, modelScreenFirst(allProperties(RTMConfig.cfg)), () -> {
                RTMConfig.syncConfig();
                FixRtmConfigClient.apply();
                AppleConfigHandler.onConfigChanged();
            }, RTMConfigGui::rtmTooltip);
            this.addSection("fixRTM (config/fix-rtm.cfg)", MainConfig.configScreenRows());
            // the AppleExtended options on this screen instead of their own screen from a pause menu button; the
            // "security" category (block change log) stays file only, as the 1.12 AppleExtended screen left it out
            LegacyConfiguration ae = AppleConfig.getConfig();
            if (ae != null) {
                List<LegacyConfiguration.Property> rows = new ArrayList<>();
                ae.getCategories().stream()
                        .filter(c -> !AppleConfig.CATEGORY_SECURITY.equals(c.name))
                        .sorted(Comparator.comparing(c -> c.name))
                        .forEach(c -> rows.addAll(c.getProperties()));
                this.addSection("AppleExtended (config/appleextended.cfg)", rows);
            }
        }

        /** the options of another config file after the rows so far, under a heading; nothing without options */
        private void addSection(String heading, Collection<LegacyConfiguration.Property> properties) {
            if (properties.isEmpty()) {
                return;
            }
            this.headers.add(new Header(this.entries.size(), heading));
            for (LegacyConfiguration.Property p : properties) {
                this.entries.add(new Entry(p));
            }
        }

        /**
         * the screen over any list of properties (title line 2 = Forge GuiConfig#titleLine2 of a child screen);
         * Done with changed values sets them and runs {@code sync}
         */
        public RTMConfigGui(Screen parentScreen, String title, String titleLine2, java.util.Collection<LegacyConfiguration.Property> properties,
                            Runnable sync, java.util.function.Function<LegacyConfiguration.Property, List<String>> tooltip) {
            this.parentScreen = parentScreen;
            this.title = title;
            this.titleLine2 = titleLine2;
            this.sync = sync;
            this.tooltip = tooltip;
            for (LegacyConfiguration.Property p : properties) {
                this.entries.add(new Entry(p));
            }
        }

        /** the switch of the redesigned model screen is the first row, where players look first */
        private static List<LegacyConfiguration.Property> modelScreenFirst(List<LegacyConfiguration.Property> list) {
            for (int i = 0; i < list.size(); ++i) {
                if (RTMConfig.NEW_MODEL_SCREEN_KEY.equals(list.get(i).name)) {
                    list.add(0, list.remove(i));
                    break;
                }
            }
            return list;
        }

        private static List<LegacyConfiguration.Property> allProperties(LegacyConfiguration cfg) {
            List<LegacyConfiguration.Property> list = new ArrayList<>();
            if (cfg != null) {
                for (LegacyConfiguration.Category c : cfg.getCategories()) {
                    for (LegacyConfiguration.Property p : c.getProperties()) {
                        // written by the mod, not a setting
                        if (!RTMConfig.SETTINGS_VERSION_KEY.equals(p.name)) list.add(p);
                    }
                }
            }
            return list;
        }

        /**
         * the description lines wrapped so the box stays on the screen at any GUI scale / window size: at most half the
         * screen wide (320 px at most), and no wider than the room right of the mouse (1.12 drawHoveringText puts the
         * box right of the mouse, or left of it when it does not fit)
         */
        private List<String> wrapTooltip(List<String> lines, int mouseX) {
            int room = Math.max(this.width - mouseX - 24, mouseX - 24);
            int max = Math.max(100, Math.min(Math.min(320, this.width / 2), room));
            List<String> out = new ArrayList<>();
            for (String line : lines) {
                if (line.isEmpty()) {
                    out.add(line);
                } else {
                    out.addAll(this.fontRenderer.listFormattedStringToWidth(line, max));
                }
            }
            return out;
        }

        /** translated description of the port's own properties ("rtm.config.<name>.tooltip") */
        private static List<String> rtmTooltip(LegacyConfiguration.Property p) {
            String key = "rtm.config." + p.name + ".tooltip";
            return I18n.exists(key) ? java.util.Arrays.asList(I18n.get(key).split("\n")) : null;
        }

        @Override
        public void initGui() {
            this.buttonList.clear();
            FontRenderer fr = this.fontRenderer;
            this.top = this.titleLine2 != null ? 33 : 23;
            this.bottom = this.height - 44; // one line kept free for the restart legend

            int maxLabel = 0;
            for (Entry e : this.entries) {
                maxLabel = Math.max(maxLabel, fr.getStringWidth(label(e.prop)));
            }
            // the rows stay on the screen whatever the longest name is: the names take at most three fifths of it,
            // longer ones are cut (fittedLabel), and the controls get what is left
            int room = this.width - 2 * MARGIN;
            this.labelWidth = Math.min(maxLabel, room * 3 / 5);
            int viewWidth = Math.min(this.labelWidth + 8 + (this.width / 2), room);
            this.labelX = (this.width / 2) - (viewWidth / 2);
            this.controlX = this.labelX + this.labelWidth + 8;
            this.resetX = (this.width / 2) + (viewWidth / 2) - 45;
            this.controlWidth = this.resetX - this.controlX - 5;
            for (Entry e : this.entries) {
                e.init();
            }

            int undoGlyphWidth = fr.getStringWidth(UNDO_CHAR) * 2;
            int resetGlyphWidth = fr.getStringWidth(RESET_CHAR) * 2;
            int doneWidth = Math.max(fr.getStringWidth(I18n.get("gui.done")) + 20, 100);
            int undoWidth = fr.getStringWidth(" Undo changes") + undoGlyphWidth + 20;
            int resetWidth = fr.getStringWidth(" Reset to default") + resetGlyphWidth + 20;
            int checkWidth = fr.getStringWidth("Apply globally") + 13;
            int buttonWidthHalf = (doneWidth + 5 + undoWidth + 5 + resetWidth + 5 + checkWidth) / 2;
            this.buttonList.add(new GuiButton(2000, this.width / 2 - buttonWidthHalf, this.height - 29, doneWidth, 20, I18n.get("gui.done")));
            this.buttonList.add(new GuiButton(2001, this.width / 2 - buttonWidthHalf + doneWidth + 5 + undoWidth + 5, this.height - 29, resetWidth, 20, RESET_CHAR + " Reset to default"));
            this.buttonList.add(new GuiButton(2002, this.width / 2 - buttonWidthHalf + doneWidth + 5, this.height - 29, undoWidth, 20, UNDO_CHAR + " Undo changes"));
            this.chkApplyGlobally = new GuiCheckBox(2003, this.width / 2 - buttonWidthHalf + doneWidth + 5 + undoWidth + 5 + resetWidth + 5, this.height - 24, "Apply globally", false);
            this.buttonList.add(this.chkApplyGlobally);
            this.clampScroll();
        }

        private void clampScroll() {
            int rows = this.entries.size() + this.headers.size();
            int max = Math.max(0, rows * SLOT_HEIGHT - (this.bottom - this.top - 4));
            this.scroll = Math.max(0, Math.min(this.scroll, max));
        }

        /** the value controls of the rows, positioned for the current scroll */
        public List<Entry> getEntries() {
            return this.entries;
        }

        private int rowY(int index) {
            int row = index;
            for (Header h : this.headers) {
                if (index >= h.index()) {
                    ++row;
                }
            }
            return this.top + 4 + row * SLOT_HEIGHT - this.scroll;
        }

        private boolean rowVisible(int y) {
            return y >= this.top && y + 18 <= this.bottom;
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            this.drawDefaultBackground();
            drawRect(0, this.top, this.width, this.bottom, 0x80000000);
            for (int i = 0; i < this.entries.size(); ++i) {
                Entry e = this.entries.get(i);
                int y = this.rowY(i);
                e.setY(y);
                if (this.rowVisible(y)) {
                    e.draw(mouseX, mouseY);
                }
            }
            for (Header h : this.headers) {
                int y = this.rowY(h.index()) - SLOT_HEIGHT;
                if (this.rowVisible(y)) {
                    this.drawString(this.fontRenderer, "§e§l" + h.text(), this.labelX,
                            y + SLOT_HEIGHT / 2 - this.fontRenderer.FONT_HEIGHT / 2 - 1, 0xFFFFFF);
                }
            }
            this.drawCenteredString(this.fontRenderer, this.title, this.width / 2, 8, 16777215);
            if (this.titleLine2 != null) {
                this.drawCenteredString(this.fontRenderer, this.titleLine2, this.width / 2, 18, 16777215);
            }
            // legend for settings that only apply after a restart
            if (this.entries.stream().anyMatch(e -> e.prop.requiresMcRestart())) {
                this.drawString(this.fontRenderer, net.minecraft.client.resources.language.I18n.get("rtm.config.restart_note"), this.labelX, this.height - 40, 0xAAAAAA);
            }
            super.drawScreen(mouseX, mouseY, partialTicks);
            for (Entry e : this.entries) {
                if (this.rowVisible(e.y) && mouseX >= this.labelX && mouseX < this.controlX && mouseY >= e.y && mouseY < e.y + SLOT_HEIGHT) {
                    List<String> lines = this.hoverLines(e.prop);
                    if (lines != null) {
                        this.drawHoveringText(this.wrapTooltip(lines, mouseX), mouseX, mouseY);
                    }
                }
            }
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            for (Entry e : this.entries) {
                if (this.rowVisible(e.y)) {
                    e.mouseClicked(mouseX, mouseY, mouseButton);
                } else if (e.field != null) {
                    e.field.setFocused(false);
                }
            }
        }

        @Override
        protected void keyTyped(char typedChar, int keyCode) throws IOException {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                this.mc.setScreen(this.parentScreen);
                return;
            }
            for (Entry e : this.entries) {
                if (e.field != null && e.field.isFocused()) {
                    e.field.textboxKeyTyped(typedChar, keyCode);
                    e.value = e.field.getText();
                    return;
                }
            }
        }

        @Override
        public void handleMouseInput() throws IOException {
            super.handleMouseInput();
            int wheel = Mouse.getEventDWheel();
            if (wheel != 0) {
                this.scroll -= Integer.signum(wheel) * SLOT_HEIGHT;
                this.clampScroll();
            }
        }

        @Override
        public void updateScreen() {
            for (Entry e : this.entries) {
                if (e.field != null) {
                    e.field.updateCursorCounter();
                }
            }
        }

        @Override
        protected void actionPerformed(GuiButton button) {
            if (button.id == 2000) {
                this.saveAll();
                this.mc.setScreen(this.parentScreen);
            } else if (button.id == 2001) {
                for (Entry e : this.entries) {
                    e.setValue(e.prop.getDefault());
                }
            } else if (button.id == 2002) {
                for (Entry e : this.entries) {
                    e.setValue(e.initial);
                }
            }
        }

        /** property name, with a red * when it only takes effect after a restart  */
        /** properties edited on a screen of their own (a button instead of a text field) */
        static boolean isScreenButton(LegacyConfiguration.Property p) {
            return "kaizPatchXPersonaPacks".equals(p.name);
        }

        static String label(tw.com.c_trec.rtmr.compat.config.LegacyConfiguration.Property p) {
            return p.requiresMcRestart() ? p.name + RESTART_MARK : p.name;
        }

        private boolean labelFits(LegacyConfiguration.Property p) {
            return this.fontRenderer.getStringWidth(label(p)) <= this.labelWidth;
        }

        /** the label as drawn: a name wider than the label column ends in an ellipsis, before its restart mark */
        private String fittedLabel(LegacyConfiguration.Property p) {
            if (this.labelFits(p)) {
                return label(p);
            }
            String end = p.requiresMcRestart() ? ELLIPSIS + RESTART_MARK : ELLIPSIS;
            return this.fontRenderer.trimStringToWidth(p.name, this.labelWidth - this.fontRenderer.getStringWidth(end)) + end;
        }

        /** hover text of a row label: its description, under the whole name when the label is cut; null for none */
        private List<String> hoverLines(LegacyConfiguration.Property p) {
            List<String> description = this.tooltip == null ? null : this.tooltip.apply(p);
            if (this.labelFits(p)) {
                return description;
            }
            List<String> lines = new ArrayList<>();
            lines.add(p.name);
            if (description != null) {
                lines.addAll(description);
            }
            return lines;
        }

        /** Done: changed values into the config, save, sync (KaizPatchX: GuiConfig + OnConfigChangedEvent) */
        public void saveAll() {
            boolean changed = false;
            boolean restart = false;
            for (Entry e : this.entries) {
                if (e.isValid() && !e.value.equals(e.prop.getString())) {
                    e.prop.set(e.value);
                    restart |= e.prop.requiresMcRestart();
                    changed = true;
                }
            }
            if (changed && this.sync != null) {
                this.sync.run();
            }
            if (restart) {
                // tell the player that some changed values need a restart
                net.minecraft.client.gui.components.toasts.SystemToast.add(this.mc.getToasts(),
                        net.minecraft.client.gui.components.toasts.SystemToast.SystemToastIds.PERIODIC_NOTIFICATION,
                        net.minecraft.network.chat.Component.translatable("rtm.config.restart_required.title"),
                        net.minecraft.network.chat.Component.translatable("rtm.config.restart_required"));
            }
        }

        @Override
        public boolean doesGuiPauseGame() {
            return true;
        }

        /** a heading row, drawn above the row of entries[index] */
        private record Header(int index, String text) {
        }

        /** one property row (Forge GuiConfigEntries.BooleanEntry / NumberSliderEntry-less IntegerEntry / StringEntry) */
        public final class Entry {
            public final LegacyConfiguration.Property prop;
            final String initial;
            public String value;
            public GuiTextField field;
            GuiButton valueButton;
            GuiButton undoButton;
            GuiButton defaultButton;
            int y;

            Entry(LegacyConfiguration.Property prop) {
                this.prop = prop;
                this.initial = prop.getString();
                this.value = this.initial;
            }

            void init() {
                if (isScreenButton(this.prop)) { // a button opening its own screen (KaizPatchX compatibility)
                    this.valueButton = new GuiButton(0, RTMConfigGui.this.controlX, 0, RTMConfigGui.this.controlWidth, 18, I18n.get("rtm.kpx.open"));
                    this.field = null;
                } else if (this.prop.getType() == 'B' || this.prop.getValidValues() != null) { // valid values = cycle button
                    this.valueButton = new GuiButton(0, RTMConfigGui.this.controlX, 0, RTMConfigGui.this.controlWidth, 18, this.value);
                    this.field = null;
                } else {
                    this.field = new GuiTextField(10, RTMConfigGui.this.fontRenderer, RTMConfigGui.this.controlX + 1, 0, RTMConfigGui.this.controlWidth - 3, 16);
                    this.field.setMaxStringLength(10000);
                    this.field.setText(this.value);
                    this.valueButton = null;
                }
                this.undoButton = new GuiButton(0, RTMConfigGui.this.resetX, 0, 20, 18, UNDO_CHAR);
                this.defaultButton = new GuiButton(0, RTMConfigGui.this.resetX + 22, 0, 20, 18, RESET_CHAR);
                this.refresh();
            }

            void setY(int y) {
                this.y = y;
                if (this.valueButton != null) this.valueButton.y = y;
                if (this.field != null) this.field.y = y + 1;
                this.undoButton.y = y;
                this.defaultButton.y = y;
            }

            void setValue(String v) {
                this.value = v;
                if (this.field != null) this.field.setText(v);
                this.refresh();
            }

            void refresh() {
                if (isScreenButton(this.prop)) {
                    // the screen saves the value itself: follow it, so Done never writes an old one back
                    this.value = this.prop.getString();
                    this.valueButton.displayString = I18n.get("rtm.kpx.open");
                    this.undoButton.enabled = false;
                    this.defaultButton.enabled = !this.value.equals(this.prop.getDefault());
                    return;
                }
                if (this.valueButton != null) {
                    this.valueButton.displayString = this.value;
                    if (this.prop.getValidValues() == null)
                    // Forge BooleanEntry: dark green / dark red
                    this.valueButton.packedFGColour = Boolean.parseBoolean(this.value) ? 0x00AA00 : 0xAA0000;
                }
                this.undoButton.enabled = !this.value.equals(this.initial);
                this.defaultButton.enabled = !this.value.equals(this.prop.getDefault());
            }

            boolean isValid() {
                try {
                    switch (this.prop.getType()) {
                        case 'I':
                            Integer.parseInt(this.value);
                            return true;
                        case 'D':
                            Double.parseDouble(this.value);
                            return true;
                        default:
                            return true;
                    }
                } catch (NumberFormatException e) {
                    return false;
                }
            }

            void draw(int mouseX, int mouseY) {
                this.refresh();
                boolean changed = !this.value.equals(this.initial);
                RTMConfigGui.this.fontRenderer.drawString((changed ? "§f§o" : "") + RTMConfigGui.this.fittedLabel(this.prop), RTMConfigGui.this.labelX,
                        this.y + SLOT_HEIGHT / 2 - RTMConfigGui.this.fontRenderer.FONT_HEIGHT / 2 - 1, isValid() ? 16777215 : 0xFF5555);
                if (this.valueButton != null) {
                    this.valueButton.drawButton(RTMConfigGui.this.mc, mouseX, mouseY, 0.0F);
                } else {
                    this.field.drawTextBox();
                }
                this.undoButton.drawButton(RTMConfigGui.this.mc, mouseX, mouseY, 0.0F);
                this.defaultButton.drawButton(RTMConfigGui.this.mc, mouseX, mouseY, 0.0F);
            }

            void mouseClicked(int mouseX, int mouseY, int mouseButton) {
                if (this.field != null) {
                    this.field.mouseClicked(mouseX, mouseY, mouseButton);
                }
                if (mouseButton != 0) {
                    return;
                }
                if (isScreenButton(this.prop)) {
                    if (this.valueButton.mousePressed(RTMConfigGui.this.mc, mouseX, mouseY)) {
                        this.valueButton.playPressSound(RTMConfigGui.this.mc.getSoundManager());
                        RTMConfigGui.this.mc.setScreen(new tw.com.c_trec.rtmr.compat.script.gui.KaizPatchXScreen(RTMConfigGui.this));
                    } else if (this.defaultButton.mousePressed(RTMConfigGui.this.mc, mouseX, mouseY)) {
                        this.defaultButton.playPressSound(RTMConfigGui.this.mc.getSoundManager());
                        tw.com.c_trec.rtmr.compat.script.gui.KaizPatchXClient.save(this.prop.getDefault());
                    }
                    return;
                }
                if (this.valueButton != null && this.valueButton.mousePressed(RTMConfigGui.this.mc, mouseX, mouseY)) {
                    this.valueButton.playPressSound(RTMConfigGui.this.mc.getSoundManager());
                    String[] valid = this.prop.getValidValues();
                    if (valid != null) {
                        int idx = java.util.Arrays.asList(valid).indexOf(this.value);
                        this.setValue(valid[(idx + 1) % valid.length]);
                    } else
                        this.setValue(String.valueOf(!Boolean.parseBoolean(this.value)));
                } else if (this.undoButton.mousePressed(RTMConfigGui.this.mc, mouseX, mouseY)) {
                    this.undoButton.playPressSound(RTMConfigGui.this.mc.getSoundManager());
                    this.setValue(this.initial);
                } else if (this.defaultButton.mousePressed(RTMConfigGui.this.mc, mouseX, mouseY)) {
                    this.defaultButton.playPressSound(RTMConfigGui.this.mc.getSoundManager());
                    this.setValue(this.prop.getDefault());
                }
            }
        }
    }
}
