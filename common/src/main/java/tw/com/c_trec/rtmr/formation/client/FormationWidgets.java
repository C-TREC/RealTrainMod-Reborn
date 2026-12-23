package tw.com.c_trec.rtmr.formation.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import tw.com.c_trec.rtmr.gui.DropdownList;
import tw.com.c_trec.rtmr.gui.GuiTextures;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

/**
 * Formation tool, client side: the screen's textures and widgets. Everything is drawn from the one texture
 * rtm:textures/gui/formation.png (resource packs replace it).
 */
@Environment(EnvType.CLIENT)
public final class FormationWidgets {
    private FormationWidgets() {
    }

    public static final ResourceLocation ATLAS = new ResourceLocation("rtm", "textures/gui/formation.png");
    private static final int ATLAS_W = 256, ATLAS_H = 256;

    /** a part of {@link #ATLAS} */
    public record Sprite(int u, int v, int w, int h) {
    }

    /** the main window drawn as it is: the preview frame and the bar's groove are painted where FormationScreen puts them */
    public static final Sprite BACKGROUND = new Sprite(0, 0, 248, 204);
    // below the main window: the frame of the other windows, small parts, the button states, then the 16x16 icons
    public static final Sprite WINDOW = new Sprite(0, 208, 32, 32);
    public static final Sprite FADE = new Sprite(32, 208, 16, 16);
    public static final Sprite BAR_HANDLE = new Sprite(48, 208, 16, 8);
    public static final Sprite BAR_MISSING = new Sprite(48, 216, 4, 4);
    public static final Sprite BUTTON = new Sprite(64, 208, 20, 20);
    public static final Sprite BUTTON_HOVER = new Sprite(84, 208, 20, 20);
    public static final Sprite BUTTON_DISABLED = new Sprite(104, 208, 20, 20);
    private static final int BUTTON_BORDER = 3;
    public static final Sprite ICON_FIRST = icon(0);
    public static final Sprite ICON_PREV = icon(1);
    public static final Sprite ICON_NEXT = icon(2);
    public static final Sprite ICON_LAST = icon(3);
    public static final Sprite ICON_ZOOM_IN = icon(4);
    public static final Sprite ICON_ZOOM_OUT = icon(5);
    public static final Sprite ICON_DATA_ALL = icon(6);
    public static final Sprite ICON_PLUS = icon(7);
    public static final Sprite ICON_DELETE = icon(8);
    public static final Sprite ICON_COPY = icon(9);
    public static final Sprite ICON_FLIP = icon(10);
    public static final Sprite ICON_APPLY_ALL = icon(11);
    public static final Sprite ICON_SAVE = icon(12);
    public static final Sprite ICON_LOAD = icon(13);
    public static final Sprite ICON_INFO = icon(14);

    /**
     * the list a {@link DropdownButton} opens: drawn in plain colours over everything, a light frame, the current value
     * yellow
     */
    public static final DropdownList.Style DROPDOWN_LIST = new DropdownList.Style(500.0F, 4, 8, 0xE0E0E0, 0xFFFFA0, 2, 2, 4,
            (g, x, y, w, h) -> {
                g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFFA0A0A0);
                g.fill(x, y, x + w, y + h, 0xF0101010);
            },
            (g, x, y, w, h) -> g.fill(x, y, x + w, y + h, 0xFF505050),
            (g, x, y, w, h) -> g.fill(x, y, x + w, y + h, 0xFF909090));

    private static Sprite icon(int index) {
        return new Sprite(128 + index % 8 * 16, 208 + index / 8 * 16, 16, 16);
    }

    /** the sprite at its own size */
    public static void blit(GuiGraphics g, Sprite sprite, int x, int y) {
        blit(g, sprite, x, y, sprite.w(), sprite.h());
    }

    /** the sprite stretched to {@code w} x {@code h} */
    public static void blit(GuiGraphics g, Sprite sprite, int x, int y, int w, int h) {
        g.blit(ATLAS, x, y, w, h, sprite.u(), sprite.v(), sprite.w(), sprite.h(), ATLAS_W, ATLAS_H);
    }

    /**
     * text's alpha for a widget's {@code alpha}: Minecraft draws text with an alpha under 4 fully opaque, so almost
     * faded text would flash at the end of a fade; 0 = do not draw it
     */
    public static int textAlpha(float alpha) {
        int a = Mth.ceil(alpha * 255.0F);
        return a < 4 ? 0 : a;
    }

    /** a nine-slice of the sprite with the same border on every side */
    public static void nine(GuiGraphics g, Sprite sprite, int x, int y, int w, int h, int border) {
        GuiTextures.nine(g, new GuiTextures.Part(ATLAS, ATLAS_W, ATLAS_H, sprite.u(), sprite.v(), sprite.w(), sprite.h()), x, y, w, h, border);
    }

    /** a button drawn with the button sprites of {@link #ATLAS} instead of the vanilla button texture */
    public static class FramedButton extends Button {
        public FramedButton(int x, int y, int w, int h, Component message, OnPress onPress) {
            super(x, y, w, h, message, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
            Sprite bg = !this.active ? BUTTON_DISABLED : this.isHoveredOrFocused() ? BUTTON_HOVER : BUTTON;
            g.setColor(1.0F, 1.0F, 1.0F, this.alpha);
            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            nine(g, bg, this.getX(), this.getY(), this.width, this.height, BUTTON_BORDER);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            // black on the light button art; the disabled art is dark, so its text stays vanilla's light grey
            int color = this.active ? 0x000000 : 0xA0A0A0;
            int textAlpha = textAlpha(this.alpha);
            if (textAlpha > 0) this.renderString(g, Minecraft.getInstance().font, color | textAlpha << 24);
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            plainScrollingString(g, font, this.getMessage(), this.getX() + 2, this.getY(), this.getX() + this.width - 2, this.getY() + this.height, color);
        }
    }

    /** vanilla's renderScrollingString (centred, sliding to and fro when too long) without its text shadow */
    static void plainScrollingString(GuiGraphics g, Font font, Component text, int minX, int minY, int maxX, int maxY, int color) {
        int textW = font.width(text);
        int y = (minY + maxY - font.lineHeight) / 2 + 1;
        int room = maxX - minX;
        if (textW <= room) {
            g.drawString(font, text, (minX + maxX) / 2 - textW / 2, y, color, false);
            return;
        }
        int over = textW - room;
        double seconds = Util.getMillis() / 1000.0D;
        double period = Math.max(over * 0.5D, 3.0D);
        double t = Math.sin(Math.PI / 2.0D * Math.cos(Math.PI * 2.0D * seconds / period)) / 2.0D + 0.5D;
        g.enableScissor(minX, minY, maxX, maxY);
        g.drawString(font, text, minX - (int) Mth.lerp(t, 0.0D, over), y, color, false);
        g.disableScissor();
    }

    /**
     * a {@link Button.Builder}'s button drawn as a {@link FramedButton} (1.20.1's Button has no constructor taking the
     * builder); its OnPress is handed the built button, not the framed one
     */
    public static Button framed(Button.Builder builder) {
        Button built = builder.build();
        FramedButton framed = new FramedButton(built.getX(), built.getY(), built.getWidth(), built.getHeight(), built.getMessage(), b -> built.onPress());
        framed.setTooltip(built.getTooltip());
        return framed;
    }

    /** a button with a 16x16 icon instead of text */
    public static class IconButton extends FramedButton {
        private final Sprite icon;

        public IconButton(int x, int y, int w, int h, Sprite icon, Component tip, OnPress onPress) {
            super(x, y, w, h, Component.empty(), onPress);
            this.icon = icon;
            if (tip != null) this.setTooltip(Tooltip.create(tip));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
            super.renderWidget(g, mouseX, mouseY, partialTicks);
            // disabled: the icon light grey on the dark button, as the vanilla disabled text (icons are drawn dark grey)
            float shade = this.active ? 1.0F : 2.9F;
            RenderSystem.setShaderColor(shade, shade, shade, this.alpha);
            RenderSystem.enableBlend();
            blit(g, this.icon, this.getX() + (this.width - 16) / 2, this.getY() + (this.height - 16) / 2);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /**
     * a vanilla button showing a value; a click opens the list of all values under it (as KaizPatchX's
     * GuiButtonWithScrollingListBox), the mouse wheel does not change it. {@code get} -1 = the cars differ ("mixed").
     */
    public static class DropdownButton extends FramedButton {
        private final IntSupplier get;
        private final IntConsumer set;
        private final IntSupplier count;
        private final IntFunction<Component> label;

        public DropdownButton(int x, int y, int w, int h, IntSupplier count, IntSupplier get, IntConsumer set, IntFunction<Component> label,
                              Consumer<DropdownButton> open) {
            super(x, y, w, h, Component.empty(), b -> open.accept((DropdownButton) b));
            this.get = get;
            this.set = set;
            this.count = count;
            this.label = label;
            this.refresh();
        }

        public int count() {
            return Math.max(0, this.count.getAsInt());
        }

        /** the current value, -1 when the cars it stands for differ */
        public int value() {
            return this.get.getAsInt();
        }

        public Component labelOf(int value) {
            return this.label.apply(value);
        }

        public void choose(int value) {
            if (value < 0 || value >= this.count()) return;
            this.set.accept(value);
            this.refresh();
        }

        public void refresh() {
            int value = this.value();
            this.setMessage(value < 0 ? Component.translatable("rtmr.formation.panel.mixed") : this.label.apply(value));
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            plainScrollingString(g, font, this.getMessage(), this.getX() + 3, this.getY(), this.getX() + this.width - 11, this.getY() + this.height, color);
            g.drawString(font, "\u25BE", this.getX() + this.width - 9, this.getY() + (this.height - 8) / 2, color, false);
        }
    }

    /** a group title of the data panel: a click folds / unfolds the group's rows */
    public static class GroupHeader extends Button {
        private final BooleanSupplier folded;

        public GroupHeader(Component title, BooleanSupplier folded, OnPress toggle) {
            super(0, 0, 10, 12, title, toggle, DEFAULT_NARRATION);
            this.folded = folded;
            this.setTooltip(Tooltip.create(title));
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
            Font font = Minecraft.getInstance().font;
            int textAlpha = textAlpha(this.alpha);
            if (textAlpha == 0) return;
            int color = (this.isHoveredOrFocused() ? 0x2040A0 : 0x404040) | textAlpha << 24;
            String arrow = this.folded.getAsBoolean() ? "\u25B8 " : "\u25BE ";
            int arrowW = font.width(arrow);
            g.drawString(font, arrow, this.getX(), this.getY() + 2, color, false);
            g.drawString(font, font.plainSubstrByWidth(this.getMessage().getString(), this.width - arrowW), this.getX() + arrowW, this.getY() + 2, color, false);
        }
    }
}
