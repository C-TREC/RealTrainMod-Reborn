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
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;
import tw.com.c_trec.rtmr.compat.script.gui.KaizPatchXClient;
import tw.com.c_trec.rtmr.compat.script.gui.KaizPatchXScreen;
import tw.com.c_trec.rtmr.gui.config.ConfigGroup;
import tw.com.c_trec.rtmr.gui.config.ConfigScreenStyle;
import tw.com.c_trec.rtmr.gui.config.ConfigSearch;
import tw.com.c_trec.rtmr.train.controller.ControllerBindings;
import tw.com.c_trec.rtmr.train.controller.TrainControllerScreen;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * KaizPatchX {@code RTMConfigGuiFactory}: the mod's config screen, a Forge
 * {@code GuiConfig} over the properties of the RTM config (title "RealTrainMod"), here reimplemented on the compat screens
 * with the groups ({@link ConfigGroup}) listed on the left and the options of the chosen one beside them in GuiConfig's
 * columns: label, value control (boolean button "true"/"false" in green/red, text field for numbers / strings), undo (↶)
 * and reset-to-default (☄) buttons on the rows where they do something. The same two for the whole group, or for all
 * groups, are at the bottom with "Done", which writes config/rtm.cfg and re-syncs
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
        private static final String TITLE = "RealTrainMod";
        private static final String UNDO_CHAR = "↶";
        private static final String RESET_CHAR = "☄";
        private static final int SLOT_HEIGHT = 22;
        private static final String RESTART_MARK = " §c*";
        private static final String ELLIPSIS = "…";
        private static final String HANGING = "。，、；：）」”";
        private static final int HEADER_HEIGHT = 24;
        private static final int FOOTER_HEIGHT = 32;
        /** the line for the restart legend above the buttons */
        private static final int LEGEND_HEIGHT = 12;
        /** free space beside the rows; the scroll bar is in the right one */
        private static final int MARGIN = 10;
        private static final int MAX_ROW_WIDTH = 420;
        private static final int MAX_SEARCH_WIDTH = 140;
        private static final int MIN_CONTROL_WIDTH = 72;
        private static final int MAX_CONTROL_WIDTH = 140;
        /** the undo and default buttons at the end of a row */
        private static final int ROW_BUTTONS_WIDTH = 42;
        /** properties edited on a screen of their own (a button instead of a text field), by name */
        private static final Map<String, OwnScreen> OWN_SCREENS = Map.of(
                "kaizPatchXPersonaPacks", new OwnScreen(KaizPatchXScreen::new, KaizPatchXClient::save),
                ControllerBindings.CONFIG_KEY, new OwnScreen(TrainControllerScreen::new, TrainControllerScreen::save));

        /** height of a group name in the list on the left; less where the screen has no room for all of them */
        private static final int GROUP_HEIGHT = 18;

        private final Screen parentScreen;
        /** the options of every group */
        private final List<Entry> entries = new ArrayList<>();
        /** the groups that have options */
        private final List<ConfigGroup> groups;
        private ConfigGroup group;
        private final ConfigSearch search = new ConfigSearch();
        /** the rows on the screen: the options of the chosen group, or those found while something is in the search box */
        private List<Entry> shown = List.of();
        private int scroll;
        private boolean draggingScrollbar;
        private int top, bottom;
        private int groupWidth, groupHeight;
        private int labelX, labelWidth, controlX, controlWidth, resetX;
        private GuiCheckBox chkAllGroups;

        public RTMConfigGui(Screen parentScreen) {
            this.parentScreen = parentScreen;
            this.addRtmOptions(RTMConfig.cfg);
            MainConfig.configScreenRows().forEach(p -> this.entries.add(new Entry(p, ConfigGroup.FIX_RTM)));
            // the AppleExtended options on this screen instead of their own screen from a pause menu button; the
            // "security" category (block change log) stays file only, as the 1.12 AppleExtended screen left it out
            LegacyConfiguration ae = AppleConfig.getConfig();
            if (ae != null) {
                ae.getCategories().stream()
                        .filter(c -> !AppleConfig.CATEGORY_SECURITY.equals(c.name))
                        .sorted(Comparator.comparing(c -> c.name))
                        .forEach(c -> c.getProperties().forEach(p -> this.entries.add(new Entry(p, ConfigGroup.APPLE_EXTENDED))));
            }
            this.groups = Arrays.stream(ConfigGroup.values()).filter(g -> this.entries.stream().anyMatch(e -> e.group == g)).toList();
            this.group = this.groups.get(0);
        }

        /** the options of config/rtm.cfg; the switch of the redesigned model screen is the first row, where players look first */
        private void addRtmOptions(LegacyConfiguration cfg) {
            if (cfg == null) {
                return;
            }
            for (LegacyConfiguration.Category c : cfg.getCategories()) {
                for (LegacyConfiguration.Property p : c.getProperties()) {
                    // written by the mod, not a setting
                    if (RTMConfig.SETTINGS_VERSION_KEY.equals(p.name)) continue;
                    Entry e = new Entry(p, ConfigGroup.of(c.name, p.name));
                    if (RTMConfig.NEW_MODEL_SCREEN_KEY.equals(p.name)) {
                        this.entries.add(0, e);
                    } else {
                        this.entries.add(e);
                    }
                }
            }
        }

        /** Done with changed values: the config files are read into the mod's fields and saved (Forge OnConfigChangedEvent) */
        private static void sync() {
            RTMConfig.syncConfig();
            FixRtmConfigClient.apply();
            AppleConfigHandler.onConfigChanged();
        }

        /** shows the options of a group from the top; values changed in the other groups are kept until Done */
        public void showGroup(ConfigGroup group) {
            this.group = group;
            this.search.clear();
            this.scroll = 0;
            this.initGui();
        }

        private List<Entry> findShown() {
            if (this.search.isActive()) {
                return this.entries.stream().filter(this.search::matches).sorted(Comparator.comparing(e -> e.group)).toList();
            }
            return this.entries.stream().filter(e -> e.group == this.group).toList();
        }

        /**
         * the text width that keeps the box on the screen at any GUI scale / window size: at most half the screen
         * (320 px at most), and no wider than the room right of the mouse (1.12 drawHoveringText puts the box right of
         * the mouse, or left of it when it does not fit). The detailed text is longer, so it may be as wide as the screen
         */
        private int tooltipWidth(int mouseX, boolean detailed) {
            if (detailed) {
                return Math.min(320, this.width - 32);
            }
            int room = Math.max(this.width - mouseX - 24, mouseX - 24);
            return Math.max(100, Math.min(Math.min(320, this.width / 2), room));
        }

        /** a Chinese or Japanese full stop or comma does not start a line: it hangs over the end of the one before */
        private List<String> wrapTooltip(List<String> lines, int max) {
            List<String> out = new ArrayList<>();
            for (String line : lines) {
                if (line.isEmpty()) {
                    out.add(line);
                } else {
                    int first = out.size();
                    for (String part : this.fontRenderer.listFormattedStringToWidth(line, max)) {
                        boolean hang = out.size() > first && !part.isEmpty() && HANGING.indexOf(part.charAt(0)) >= 0;
                        if (hang) {
                            out.set(out.size() - 1, out.get(out.size() - 1) + part.charAt(0));
                        }
                        if (!hang || part.length() > 1) {
                            out.add(hang ? part.substring(1) : part);
                        }
                    }
                }
            }
            return out;
        }

        /** the short description of an option ("rtm.config.<name>.tooltip"); an option without one is left over in the file from an older version */
        private static List<String> shortDescription(LegacyConfiguration.Property p) {
            String key = "rtm.config." + p.name + ".tooltip";
            return lines(I18n.exists(key) ? key : "rtm.config.unused");
        }

        /** what is shown under the short description while Shift is held ("rtm.config.<name>.detail"); empty for none */
        private static List<String> detail(LegacyConfiguration.Property p) {
            String key = "rtm.config." + p.name + ".detail";
            return I18n.exists(key) ? lines(key) : List.of();
        }

        private static List<String> lines(String key) {
            return Arrays.asList(I18n.get(key).split("\n"));
        }

        @Override
        public void initGui() {
            this.buttonList.clear();
            FontRenderer fr = this.fontRenderer;
            this.top = HEADER_HEIGHT;
            this.shown = this.findShown();
            boolean legend = this.shown.stream().anyMatch(e -> e.prop.requiresMcRestart());
            this.bottom = this.height - FOOTER_HEIGHT - (legend ? LEGEND_HEIGHT : 0);

            // as if the legend was there, so the names stay where they are when another group is chosen
            this.groupHeight = Math.min(GROUP_HEIGHT, (this.height - FOOTER_HEIGHT - LEGEND_HEIGHT - this.top) / this.groups.size());
            int groupNames = this.groups.stream().mapToInt(g -> fr.getStringWidth(g.title())).max().orElse(0);
            this.groupWidth = Math.min(Math.max(groupNames + 20, fr.getStringWidth(TITLE) + 16), this.width / 4);
            // the columns do not depend on the names, so they are at the same place in every group; names too long for
            // theirs are cut (fittedLabel)
            int area = this.width - this.groupWidth;
            int viewWidth = Math.min(area - 2 * MARGIN, MAX_ROW_WIDTH);
            this.labelX = this.groupWidth + (area - viewWidth) / 2;
            this.resetX = this.labelX + viewWidth - ROW_BUTTONS_WIDTH;
            this.controlWidth = Math.max(MIN_CONTROL_WIDTH, Math.min(viewWidth / 3, MAX_CONTROL_WIDTH));
            this.controlX = this.resetX - 5 - this.controlWidth;
            this.labelWidth = this.controlX - 8 - this.labelX;
            int searchWidth = Math.min(area / 3, MAX_SEARCH_WIDTH);
            this.search.place(fr, this.width - MARGIN - searchWidth, 5, searchWidth);
            for (Entry e : this.entries) {
                e.init();
            }

            this.addBottomButtons(fr);
            this.clampScroll();
        }

        /** the box beside the two buttons it is for, and Done last */
        private void addBottomButtons(FontRenderer fr) {
            String all = I18n.get("rtm.config.all_groups"), done = I18n.get("gui.done");
            int allWidth = fr.getStringWidth(all) + 13, doneWidth = Math.max(fr.getStringWidth(done) + 14, 80);
            String undo = UNDO_CHAR + " " + I18n.get("rtm.config.undo"), reset = RESET_CHAR + " " + I18n.get("rtm.config.reset");
            if (allWidth + fr.getStringWidth(undo + reset) + 28 + doneWidth + 24 > this.width) {
                // the signs alone on a small screen, as on the rows
                undo = UNDO_CHAR;
                reset = RESET_CHAR;
            }
            int undoWidth = fr.getStringWidth(undo) + 14, resetWidth = fr.getStringWidth(reset) + 14;
            boolean checked = this.chkAllGroups != null && this.chkAllGroups.isChecked();
            int x = Math.max(2, (this.width - allWidth - undoWidth - resetWidth - doneWidth - 20) / 2);
            int y = this.height - FOOTER_HEIGHT + 7;
            this.chkAllGroups = new GuiCheckBox(2003, x, y + 5, all, checked);
            this.buttonList.add(this.chkAllGroups);
            x += allWidth + 8;
            this.buttonList.add(new GuiButton(2002, x, y, undoWidth, 20, undo));
            x += undoWidth + 4;
            this.buttonList.add(new GuiButton(2001, x, y, resetWidth, 20, reset));
            x += resetWidth + 8;
            this.buttonList.add(new GuiButton(2000, x, y, doneWidth, 20, done));
        }

        private int contentHeight() {
            return this.shown.size() * SLOT_HEIGHT + 8;
        }

        private boolean scrollable() {
            return this.contentHeight() > this.bottom - this.top;
        }

        private void clampScroll() {
            int max = Math.max(0, this.contentHeight() - (this.bottom - this.top));
            this.scroll = Math.max(0, Math.min(this.scroll, max));
        }

        /** the options of every group */
        public List<Entry> getEntries() {
            return this.entries;
        }

        private int rowY(int index) {
            return this.top + 4 + index * SLOT_HEIGHT - this.scroll;
        }

        private boolean rowVisible(int y) {
            return y + SLOT_HEIGHT > this.top && y < this.bottom;
        }

        private boolean inList(int mouseX, int mouseY) {
            return mouseX >= this.groupWidth && mouseY >= this.top && mouseY < this.bottom;
        }

        private boolean onScrollbar(int mouseX, int mouseY) {
            return this.scrollable() && this.inList(mouseX, mouseY) && mouseX >= this.width - ConfigScreenStyle.SCROLLBAR_WIDTH - 2;
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            this.drawDefaultBackground();
            ConfigScreenStyle.panels(this.width, this.height, this.top, this.bottom, this.groupWidth);
            this.drawGroups(mouseX, mouseY);
            this.drawRows(mouseX, mouseY);
            this.drawString(this.fontRenderer, TITLE, 8, 8, ConfigScreenStyle.TEXT);
            this.drawHeading();
            this.search.draw();
            // legend for settings that only apply after a restart
            if (this.shown.stream().anyMatch(e -> e.prop.requiresMcRestart())) {
                this.drawString(this.fontRenderer, I18n.get("rtm.config.restart_note"), this.labelX, this.bottom + 5, ConfigScreenStyle.TEXT_DIM);
            }
            super.drawScreen(mouseX, mouseY, partialTicks);
            if (this.inList(mouseX, mouseY) && !this.draggingScrollbar) {
                List<String> lines = this.shown.stream().filter(e -> mouseY >= e.y && mouseY < e.y + SLOT_HEIGHT)
                        .findFirst().map(e -> e.hoverLines(mouseX)).orElse(null);
                if (lines != null) {
                    boolean detailed = isShiftKeyDown();
                    int width = this.tooltipWidth(mouseX, detailed);
                    // the wide box may cover the mouse instead of leaving the screen
                    this.drawHoveringText(this.wrapTooltip(lines, width), detailed ? Math.min(mouseX, this.width - width - 28) : mouseX, mouseY);
                }
            }
        }

        /** the chosen group and its file where there is room beside the search box, or how many options were found */
        private void drawHeading() {
            boolean searching = this.search.isActive();
            String heading = searching ? I18n.get("rtm.config.search.found", this.shown.size()) : this.group.title();
            int end = this.fontRenderer.drawStringWithShadow(heading, this.labelX, 8, ConfigScreenStyle.TEXT) + 8;
            if (!searching && end + this.fontRenderer.getStringWidth(this.group.file) + 8 <= this.search.left()) {
                this.drawString(this.fontRenderer, this.group.file, end, 8, ConfigScreenStyle.TEXT_DIM);
            }
        }

        /** the rows; those partly outside the list are cut at its edge */
        private void drawRows(int mouseX, int mouseY) {
            GuiGraphics graphics = LegacyGui.graphics();
            boolean inList = this.inList(mouseX, mouseY);
            graphics.flush();
            graphics.enableScissor(this.groupWidth, this.top, this.width, this.bottom);
            for (int i = 0; i < this.shown.size(); ++i) {
                Entry e = this.shown.get(i);
                e.setY(this.rowY(i));
                if (this.rowVisible(e.y)) {
                    if (inList && mouseY >= e.y && mouseY < e.y + SLOT_HEIGHT) {
                        ConfigScreenStyle.hoveredRow(this.labelX - 6, e.y, this.resetX + ROW_BUTTONS_WIDTH + 2, SLOT_HEIGHT);
                    }
                    e.draw(mouseX, inList ? mouseY : -1);
                }
            }
            if (this.scrollable()) {
                ConfigScreenStyle.scrollbar(this.width - ConfigScreenStyle.SCROLLBAR_WIDTH - 1, this.top, this.bottom, this.scroll, this.contentHeight());
            }
            graphics.flush();
            graphics.disableScissor();
        }

        /** the group names down the left side, with a mark beside those with a changed value; while searching, those without a found option are dim */
        private void drawGroups(int mouseX, int mouseY) {
            ConfigGroup hovered = this.groupAt(mouseX, mouseY);
            boolean searching = this.search.isActive();
            for (int i = 0; i < this.groups.size(); ++i) {
                ConfigGroup g = this.groups.get(i);
                int y = this.top + i * this.groupHeight;
                if (i > 0 && !g.file.equals(this.groups.get(i - 1).file)) {
                    ConfigScreenStyle.groupLine(y, this.groupWidth);
                }
                boolean chosen = !searching && g == this.group;
                int color = chosen || g == hovered ? ConfigScreenStyle.TEXT
                        : searching && this.shown.stream().noneMatch(e -> e.group == g) ? ConfigScreenStyle.TEXT_OFF : ConfigScreenStyle.TEXT_GROUP;
                ConfigScreenStyle.group(y, this.groupWidth, this.groupHeight, chosen, g == hovered);
                this.drawString(this.fontRenderer, this.fontRenderer.trimStringToWidth(g.title(), this.groupWidth - 18), 8,
                        y + (this.groupHeight - this.fontRenderer.FONT_HEIGHT) / 2 + 1, color);
                if (this.entries.stream().anyMatch(e -> e.group == g && e.isChanged())) {
                    ConfigScreenStyle.changedMark(this.groupWidth - 8, y + this.groupHeight / 2);
                }
            }
        }

        private ConfigGroup groupAt(int mouseX, int mouseY) {
            if (mouseX < 0 || mouseX >= this.groupWidth || mouseY < this.top) {
                return null;
            }
            int i = (mouseY - this.top) / this.groupHeight;
            return i < this.groups.size() ? this.groups.get(i) : null;
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            this.search.mouseClicked(mouseX, mouseY, mouseButton);
            ConfigGroup clicked = mouseButton == 0 ? this.groupAt(mouseX, mouseY) : null;
            if (clicked != null) {
                if (clicked != this.group || this.search.isActive()) {
                    this.mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    this.showGroup(clicked);
                }
                return;
            }
            if (mouseButton == 0 && this.onScrollbar(mouseX, mouseY)) {
                this.draggingScrollbar = true;
                this.scrollToMouse(mouseY);
                return;
            }
            boolean inList = this.inList(mouseX, mouseY);
            for (Entry e : this.shown) {
                if (inList && this.rowVisible(e.y)) {
                    e.mouseClicked(mouseX, mouseY, mouseButton);
                } else if (e.field != null) {
                    e.field.setFocused(false);
                }
            }
        }

        private void scrollToMouse(int mouseY) {
            this.scroll = ConfigScreenStyle.scrollAt(mouseY, this.top, this.bottom, this.contentHeight());
            this.clampScroll();
        }

        @Override
        protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
            if (this.draggingScrollbar) {
                this.scrollToMouse(mouseY);
            }
        }

        @Override
        protected void mouseReleased(int mouseX, int mouseY, int state) {
            super.mouseReleased(mouseX, mouseY, state);
            this.draggingScrollbar = false;
        }

        @Override
        protected void keyTyped(char typedChar, int keyCode) throws IOException {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                if (this.search.isActive()) {
                    this.showGroup(this.group);
                } else {
                    this.mc.setScreen(this.parentScreen);
                }
                return;
            }
            if (keyCode == Keyboard.KEY_F && isCtrlKeyDown()) {
                this.entries.stream().filter(e -> e.field != null).forEach(e -> e.field.setFocused(false));
                this.search.focus();
                return;
            }
            if (this.search.isFocused()) {
                if (this.search.type(typedChar, keyCode)) {
                    this.scroll = 0;
                    this.initGui();
                }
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
            this.search.tick();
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
                for (Entry e : this.chosenEntries()) {
                    e.setValue(e.prop.getDefault());
                }
            } else if (button.id == 2002) {
                for (Entry e : this.chosenEntries()) {
                    e.setValue(e.initial);
                }
            }
        }

        /** what "Undo changes" and "Reset to default" work on: the options listed, or every group with the box ticked */
        private List<Entry> chosenEntries() {
            return this.chkAllGroups.isChecked() ? this.entries : this.shown;
        }

        /** property name, with a red * when it only takes effect after a restart  */
        static boolean isScreenButton(LegacyConfiguration.Property p) {
            return OWN_SCREENS.containsKey(p.name);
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

        /** hover text of a row label: its description, under the whole name when the label is cut */
        private List<String> hoverLines(LegacyConfiguration.Property p, boolean detailed) {
            List<String> lines = new ArrayList<>();
            if (!this.labelFits(p)) {
                lines.add(p.name);
            }
            lines.addAll(shortDescription(p));
            List<String> detail = detail(p);
            if (!detail.isEmpty()) {
                lines.add("");
                lines.addAll(detailed ? detail : lines("rtm.config.hold_shift"));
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
            if (changed) {
                sync();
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

        /** opens the screen over this one; saves a value of the property at once, as that screen does */
        private record OwnScreen(UnaryOperator<Screen> open, Consumer<String> save) {
        }

        /** one property row (Forge GuiConfigEntries.BooleanEntry / NumberSliderEntry-less IntegerEntry / StringEntry) */
        public final class Entry {
            public final LegacyConfiguration.Property prop;
            public final ConfigGroup group;
            final String initial;
            public String value;
            public GuiTextField field;
            GuiButton valueButton;
            GuiButton undoButton;
            GuiButton defaultButton;
            int y;

            Entry(LegacyConfiguration.Property prop, ConfigGroup group) {
                this.prop = prop;
                this.group = group;
                this.initial = prop.getString();
                this.value = this.initial;
            }

            void init() {
                if (isScreenButton(this.prop)) { // a button opening its own screen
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
                int controlY = y + (SLOT_HEIGHT - 18) / 2;
                if (this.valueButton != null) this.valueButton.y = controlY;
                if (this.field != null) this.field.y = controlY + 1;
                this.undoButton.y = controlY;
                this.defaultButton.y = controlY;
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
                    this.valueButton.packedFGColour = Boolean.parseBoolean(this.value) ? ConfigScreenStyle.VALUE_ON : ConfigScreenStyle.VALUE_OFF;
                }
                this.undoButton.enabled = this.isChanged();
                this.defaultButton.enabled = !this.value.equals(this.prop.getDefault());
            }

            boolean isChanged() {
                return !this.value.equals(this.initial);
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
                int center = this.y + SLOT_HEIGHT / 2;
                if (this.isChanged()) {
                    ConfigScreenStyle.changedMark(RTMConfigGui.this.labelX - 5, center);
                }
                RTMConfigGui.this.fontRenderer.drawStringWithShadow(RTMConfigGui.this.fittedLabel(this.prop), RTMConfigGui.this.labelX,
                        center - RTMConfigGui.this.fontRenderer.FONT_HEIGHT / 2, isValid() ? ConfigScreenStyle.TEXT : 0xFF5555);
                if (this.valueButton != null) {
                    this.valueButton.drawButton(RTMConfigGui.this.mc, mouseX, mouseY, 0.0F);
                } else {
                    this.field.drawTextBox();
                }
                if (this.undoButton.enabled) this.undoButton.drawButton(RTMConfigGui.this.mc, mouseX, mouseY, 0.0F);
                if (this.defaultButton.enabled) this.defaultButton.drawButton(RTMConfigGui.this.mc, mouseX, mouseY, 0.0F);
            }

            /** the whole text about it, with what only shows while Shift is held */
            public List<String> description() {
                List<String> text = new ArrayList<>(shortDescription(this.prop));
                text.addAll(detail(this.prop));
                return text;
            }

            /** what the mouse is over in this row: the description of the option or what the button does; null for nothing */
            List<String> hoverLines(int mouseX) {
                if (mouseX >= RTMConfigGui.this.labelX && mouseX < RTMConfigGui.this.controlX) {
                    return RTMConfigGui.this.hoverLines(this.prop, isShiftKeyDown());
                }
                if (this.undoButton.enabled && mouseX >= this.undoButton.x && mouseX < this.undoButton.x + this.undoButton.width) {
                    return List.of(I18n.get("rtm.config.undo"));
                }
                if (this.defaultButton.enabled && mouseX >= this.defaultButton.x && mouseX < this.defaultButton.x + this.defaultButton.width) {
                    return List.of(I18n.get("rtm.config.reset"));
                }
                return null;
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
                        RTMConfigGui.this.mc.setScreen(OWN_SCREENS.get(this.prop.name).open().apply(RTMConfigGui.this));
                    } else if (this.defaultButton.mousePressed(RTMConfigGui.this.mc, mouseX, mouseY)) {
                        this.defaultButton.playPressSound(RTMConfigGui.this.mc.getSoundManager());
                        OWN_SCREENS.get(this.prop.name).save().accept(this.prop.getDefault());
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
