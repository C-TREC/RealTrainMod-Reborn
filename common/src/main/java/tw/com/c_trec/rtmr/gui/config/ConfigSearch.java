package tw.com.c_trec.rtmr.gui.config;

import jp.ngt.rtm.gui.RTMConfigGuiFactory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.language.I18n;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiTextField;

import java.util.Arrays;
import java.util.Locale;

/** The search box of the RTM config screen: finds options of every group by name, description and group name. */
@Environment(EnvType.CLIENT)
public final class ConfigSearch {
    private static final int HEIGHT = 14;
    private static final int MAX_LENGTH = 100;

    private FontRenderer font;
    private GuiTextField field;

    /** puts the box at its place, with the text typed so far */
    public void place(FontRenderer font, int x, int y, int width) {
        GuiTextField old = this.field;
        this.font = font;
        this.field = new GuiTextField(11, font, x, y, width, HEIGHT);
        this.field.setMaxStringLength(MAX_LENGTH);
        if (old != null) {
            this.field.setText(old.getText());
            this.field.setCursorPosition(old.getCursorPosition());
            this.field.setFocused(old.isFocused());
        }
    }

    public boolean isActive() {
        return this.field != null && !this.field.getText().isBlank();
    }

    public boolean isFocused() {
        return this.field.isFocused();
    }

    public void focus() {
        this.field.setFocused(true);
    }

    public void clear() {
        if (this.field != null) {
            this.field.setText("");
            this.field.setFocused(false);
        }
    }

    /** true when the text changed */
    public boolean type(char typedChar, int keyCode) {
        String before = this.field.getText();
        this.field.textboxKeyTyped(typedChar, keyCode);
        return !before.equals(this.field.getText());
    }

    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        this.field.mouseClicked(mouseX, mouseY, mouseButton);
    }

    public void tick() {
        this.field.updateCursorCounter();
    }

    public void draw() {
        this.field.drawTextBox();
        if (this.field.getText().isEmpty() && !this.field.isFocused()) {
            this.font.drawStringWithShadow(I18n.get("rtm.config.search"), this.field.x + 4, this.field.y + 3, ConfigScreenStyle.TEXT_DIM);
        }
    }

    public int left() {
        return this.field.x;
    }

    /** every word typed is in the name, the description or the group name of the option */
    public boolean matches(RTMConfigGuiFactory.RTMConfigGui.Entry entry) {
        String text = (entry.prop.name + "\n" + entry.group.title() + "\n" + String.join("\n", entry.description()))
                .toLowerCase(Locale.ROOT);
        return Arrays.stream(this.field.getText().toLowerCase(Locale.ROOT).trim().split("\\s+")).allMatch(text::contains);
    }
}
