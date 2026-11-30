/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.config;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.compat.config.LegacyConfiguration;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;
import jp.ngt.rtm.gui.RTMConfigGuiFactory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12: a Forge {@code GuiConfig} titled "AppleExtended Config" with one {@code ConfigElement} per category except
 * "security" (category buttons, each opening a child GuiConfig with that category's properties).
 * port: the top screen lists the category buttons (Forge's CategoryEntry button style, full width) and "Done"; a
 * category opens the port's GuiConfig look-alike ({@link RTMConfigGuiFactory.RTMConfigGui}) with the category as
 * title line 2. Done there writes config/appleextended.cfg and re-syncs (1.12 AppleConfigHandler on
 * OnConfigChangedEvent -> AppleConfig.sync(false)). Hover text = Forge's (name in green, comment in yellow,
 * "[default: x]" in aqua).
 */
@Environment(EnvType.CLIENT)
public class AppleConfigGui extends GuiScreen {
    public static final String TITLE = "AppleExtended Config";

    private final Screen parent;
    private final List<String> categories = new ArrayList<>();

    public AppleConfigGui(Screen parent) {
        this.parent = parent;
        LegacyConfiguration cfg = AppleConfig.getConfig();
        if (cfg != null) {
            for (LegacyConfiguration.Category c : cfg.getCategories()) {
                if (AppleConfig.CATEGORY_SECURITY.equals(c.name)) {
                    continue;
                }
                this.categories.add(c.name);
            }
        }
    }

    public List<String> getCategories() {
        return this.categories;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        int w = Math.min(300, this.width - 40);
        for (int i = 0; i < this.categories.size(); ++i) {
            this.buttonList.add(new GuiButton(i, this.width / 2 - w / 2, 27 + i * 22, w, 20, this.categories.get(i)));
        }
        this.buttonList.add(new GuiButton(2000, this.width / 2 - 50, this.height - 29, 100, 20, I18n.get("gui.done")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 2000) {
            this.mc.setScreen(this.parent);
        } else if (button.id >= 0 && button.id < this.categories.size()) {
            this.mc.setScreen(createCategoryScreen(this, this.categories.get(button.id)));
        }
    }

    /** the child GuiConfig of one category */
    public static Screen createCategoryScreen(Screen parent, String category) {
        LegacyConfiguration cfg = AppleConfig.getConfig();
        return new RTMConfigGuiFactory.RTMConfigGui(parent, TITLE, category, cfg.getCategory(category).getProperties(),
                AppleConfigHandler::onConfigChanged, AppleConfigGui::forgeTooltip);
    }

    /** Forge GuiConfigEntries.ListEntryBase tool tip without a language key */
    private static List<String> forgeTooltip(LegacyConfiguration.Property p) {
        List<String> list = new ArrayList<>();
        list.add(ChatFormatting.GREEN + p.name);
        String comment = p.getComment();
        if (comment == null || comment.isEmpty()) {
            list.add(ChatFormatting.YELLOW + "No tooltip defined.");
        } else {
            // Forge splits the comment at its "[default: ...]" / "[range: ...]" suffix: shown in aqua below
            int idx = comment.lastIndexOf(" [");
            String text = idx >= 0 ? comment.substring(0, idx) : comment;
            for (String line : text.split("\n")) {
                list.add(ChatFormatting.YELLOW + line);
            }
            if (idx >= 0) {
                list.add(ChatFormatting.AQUA + comment.substring(idx + 1));
            }
        }
        return list;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.setScreen(this.parent);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        this.drawCenteredString(this.fontRenderer, TITLE, this.width / 2, 8, 16777215);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }
}
