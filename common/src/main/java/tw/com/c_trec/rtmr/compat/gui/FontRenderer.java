package tw.com.c_trec.rtmr.compat.gui;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 1.12 {@code net.minecraft.client.gui.FontRenderer} on the 1.20 {@link Font}. Text is drawn immediately at the
 * current legacy modelview (glTranslate / glScale apply, like 1.12) and ignores the depth buffer when the legacy
 * GL_DEPTH_TEST is off. As in 1.12, drawing leaves the GL colour set to the text colour and enables the alpha test.
 * Width / wrapping helpers are the 1.12 algorithms with 1.20 glyph widths.
 */
@Environment(EnvType.CLIENT)
public class FontRenderer {
    private static FontRenderer instance;

    public int FONT_HEIGHT = 9;
    public Random fontRandom = new Random();
    private boolean bidiFlag;

    protected FontRenderer() {
    }

    /** 1.12 {@code Minecraft#fontRenderer} */
    public static FontRenderer get() {
        if (instance == null) {
            instance = new FontRenderer();
        }
        return instance;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    public int drawStringWithShadow(String text, float x, float y, int color) {
        return this.drawString(text, x, y, color, true);
    }

    public int drawString(String text, int x, int y, int color) {
        return this.drawString(text, (float) x, (float) y, color, false);
    }

    public int drawString(String text, float x, float y, int color, boolean dropShadow) {
        if (text == null) {
            return 0;
        }
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        Matrix4f m = new Matrix4f(LegacyGL.modelView());
        Font.DisplayMode mode = LegacyGL.depthTestEnabled() ? Font.DisplayMode.NORMAL : Font.DisplayMode.SEE_THROUGH;
        // a projection set by the 1.12 code (SuperRailBuilderX's tool GUI: glOrtho without a push): 1.12 drew the text
        // with the current GL matrices, like the legacy draws (LegacyGL#customProjection): its projection, the legacy
        // modelview alone. Drawn with vanilla's, the text landed behind what the GUI had drawn (depth) and vanished.
        boolean own = LegacyGL.customProjection();
        Matrix4f prevProj = null;
        com.mojang.blaze3d.vertex.VertexSorting prevSort = null;
        if (own) {
            prevProj = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
            prevSort = com.mojang.blaze3d.systems.RenderSystem.getVertexSorting();
            com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(new Matrix4f(LegacyGL.projection()), prevSort);
            com.mojang.blaze3d.vertex.PoseStack mvs = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
            mvs.pushPose();
            mvs.setIdentity();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
        int end;
        try {
            end = font().drawInBatch(text, x, y, color, dropShadow, m, buf, mode, 0, 0xF000F0);
            buf.endBatch();
        } finally {
            if (own) {
                com.mojang.blaze3d.systems.RenderSystem.getModelViewStack().popPose();
                com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
                com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(prevProj, prevSort);
            }
        }
        // 1.12 FontRenderer#renderString leaves GlStateManager.color at the text colour and the alpha test enabled
        if ((color & 0xFC000000) == 0) {
            color |= 0xFF000000;
        }
        LegacyGL.color((float) (color >> 16 & 255) / 255.0F, (float) (color >> 8 & 255) / 255.0F,
                (float) (color & 255) / 255.0F, (float) (color >> 24 & 255) / 255.0F);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        return end;
    }

    public int getStringWidth(String text) {
        if (text == null) {
            return 0;
        }
        int width = 0;
        boolean bold = false;
        for (int i = 0; i < text.length(); ++i) {
            char c = text.charAt(i);
            int w = this.getCharWidth(c);
            if (w < 0 && i < text.length() - 1) {
                ++i;
                c = text.charAt(i);
                if (c != 'l' && c != 'L') {
                    if (c == 'r' || c == 'R') {
                        bold = false;
                    }
                } else {
                    bold = true;
                }
                w = 0;
            }
            width += w;
            if (bold && w > 0) {
                ++width;
            }
        }
        return width;
    }

    public int getCharWidth(char c) {
        if (c == 167) {
            return -1;
        } else if (c == 32) {
            return 4;
        }
        return Math.round(font().getSplitter().stringWidth(String.valueOf(c)));
    }

    public String trimStringToWidth(String text, int width) {
        return this.trimStringToWidth(text, width, false);
    }

    public String trimStringToWidth(String text, int width, boolean reverse) {
        StringBuilder sb = new StringBuilder();
        int w = 0;
        int start = reverse ? text.length() - 1 : 0;
        int step = reverse ? -1 : 1;
        boolean format = false;
        boolean bold = false;
        for (int i = start; i >= 0 && i < text.length() && w < width; i += step) {
            char c = text.charAt(i);
            int cw = this.getCharWidth(c);
            if (format) {
                format = false;
                if (c != 'l' && c != 'L') {
                    if (c == 'r' || c == 'R') {
                        bold = false;
                    }
                } else {
                    bold = true;
                }
            } else if (cw < 0) {
                format = true;
            } else {
                w += cw;
                if (bold) {
                    ++w;
                }
            }
            if (w > width) {
                break;
            }
            if (reverse) {
                sb.insert(0, c);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public void drawSplitString(String text, int x, int y, int wrapWidth, int textColor) {
        while (text != null && text.endsWith("\n")) {
            text = text.substring(0, text.length() - 1);
        }
        for (String line : this.listFormattedStringToWidth(text, wrapWidth)) {
            this.drawString(line, (float) x, (float) y, textColor, false);
            y += this.FONT_HEIGHT;
        }
    }

    public int getWordWrappedHeight(String str, int maxLength) {
        return this.FONT_HEIGHT * this.listFormattedStringToWidth(str, maxLength).size();
    }

    public void setUnicodeFlag(boolean unicodeFlagIn) {
        // 1.20: the "force unicode font" option is owned by the options screen
    }

    public boolean getUnicodeFlag() {
        return Minecraft.getInstance().options.forceUnicodeFont().get();
    }

    public void setBidiFlag(boolean bidiFlagIn) {
        this.bidiFlag = bidiFlagIn;
    }

    public boolean getBidiFlag() {
        return this.bidiFlag;
    }

    public List<String> listFormattedStringToWidth(String str, int wrapWidth) {
        return Arrays.asList(this.wrapFormattedStringToWidth(str, wrapWidth).split("\n"));
    }

    String wrapFormattedStringToWidth(String str, int wrapWidth) {
        int i = this.sizeStringToWidth(str, wrapWidth);
        if (str.length() <= i) {
            return str;
        }
        String s = str.substring(0, i);
        char c0 = str.charAt(i);
        boolean flag = c0 == 32 || c0 == 10;
        String s1 = getFormatFromString(s) + str.substring(i + (flag ? 1 : 0));
        return s + "\n" + this.wrapFormattedStringToWidth(s1, wrapWidth);
    }

    private int sizeStringToWidth(String str, int wrapWidth) {
        int i = str.length();
        int j = 0;
        int k = 0;
        int l = -1;
        for (boolean flag = false; k < i; ++k) {
            char c0 = str.charAt(k);
            switch (c0) {
                case 10:
                    --k;
                    break;
                case 32:
                    l = k;
                case 167:
                    if (k < i - 1) {
                        ++k;
                        char c1 = str.charAt(k);
                        if (c1 != 'l' && c1 != 'L') {
                            if (c1 == 'r' || c1 == 'R' || isFormatColor(c1)) {
                                flag = false;
                            }
                        } else {
                            flag = true;
                        }
                    }
                    break;
                default:
                    j += this.getCharWidth(c0);
                    if (flag) {
                        ++j;
                    }
            }
            if (c0 == 10) {
                ++k;
                l = k;
                break;
            }
            if (j > wrapWidth) {
                break;
            }
        }
        return k != i && l != -1 && l < k ? l : k;
    }

    private static boolean isFormatColor(char c) {
        return c >= '0' && c <= '9' || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F';
    }

    private static boolean isFormatSpecial(char c) {
        return c >= 'k' && c <= 'o' || c >= 'K' && c <= 'O' || c == 'r' || c == 'R';
    }

    public static String getFormatFromString(String text) {
        String s = "";
        int i = -1;
        int j = text.length();
        while ((i = text.indexOf(167, i + 1)) != -1) {
            if (i < j - 1) {
                char c0 = text.charAt(i + 1);
                if (isFormatColor(c0)) {
                    s = "§" + c0;
                } else if (isFormatSpecial(c0)) {
                    s = s + "§" + c0;
                }
            }
        }
        return s;
    }

    public int getColorCode(char character) {
        net.minecraft.ChatFormatting f = net.minecraft.ChatFormatting.getByCode(character);
        return f != null && f.getColor() != null ? f.getColor() : -1;
    }
}
