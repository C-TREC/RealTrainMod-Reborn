package tw.com.c_trec.rtmr.item.flag.client;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import tw.com.c_trec.rtmr.item.flag.ItemSignalFlag;
import tw.com.c_trec.rtmr.item.flag.PacketSignalFlag;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The signal flag wheel: while a hand holds a signal flag, holding the pick block key (middle mouse) opens it in
 * place of picking a block; the entry the mouse points at is chosen when the key is let go (or by a click): unfurl /
 * furl each flag (both at once when each hand holds one) and the hand signals the flags held allow
 * ({@link SignalFlagSignals}; the one being given is left out, standby ends it).
 */
@Environment(EnvType.CLIENT)
public final class SignalFlagWheelScreen extends Screen {
    /** inner and outer radius of the ring, how far the pointed slice stands out (GUI pixels) */
    private static final float INNER = 26.0F, OUTER = 96.0F, POP = 5.0F, GAP_DEG = 1.2F;
    private static final int DEAD_ZONE = 14;
    private static final int RED = 0xFFD83030, GREEN = 0xFF30B040, NEUTRAL = 0xFFE0E0E0;

    private record Entry(Component label, PacketSignalFlag[] packets, SignalFlagWheelIcon icon, int accent) {
    }

    private final List<Entry> entries = new ArrayList<>();
    private int hovered = -1;

    private SignalFlagWheelScreen(List<Entry> entries) {
        super(Component.translatable("rtm.signal_flag.wheel"));
        this.entries.addAll(entries);
    }

    /** the pick block key was pressed: opens the wheel (true) when a hand holds a signal flag and no screen is open */
    public static boolean tryOpen(Minecraft mc) {
        if (mc.screen != null || mc.player == null) return false;
        List<Entry> entries = entries(mc.player);
        if (entries.isEmpty()) return false;
        mc.setScreen(new SignalFlagWheelScreen(entries));
        return true;
    }

    private static List<Entry> entries(Player player) {
        List<Entry> list = new ArrayList<>();
        ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
        boolean mainFlag = ItemSignalFlag.isFlag(main), offFlag = ItemSignalFlag.isFlag(off);
        if (mainFlag) list.add(single(main, InteractionHand.MAIN_HAND, offFlag));
        if (offFlag) list.add(single(off, InteractionHand.OFF_HAND, mainFlag));
        if (mainFlag && offFlag) {
            boolean unfurl = !ItemSignalFlag.isUnfurled(main) || !ItemSignalFlag.isUnfurled(off);
            list.add(new Entry(Component.translatable(unfurl ? "rtm.signal_flag.wheel.unfurl_both" : "rtm.signal_flag.wheel.furl_both"),
                    new PacketSignalFlag[]{new PacketSignalFlag(InteractionHand.MAIN_HAND, unfurl), new PacketSignalFlag(InteractionHand.OFF_HAND, unfurl)},
                    SignalFlagWheelIcon.of(List.of(shown(main, unfurl), shown(off, unfurl))), NEUTRAL));
        }
        // hand signals (signal_flag_actions of the packs): the one being given is left out; standby ends it
        String current = SignalFlagPoses.actionOf(player);
        if (!current.isEmpty()) {
            List<ItemStack> held = new ArrayList<>();
            if (mainFlag) held.add(main);
            if (offFlag) held.add(off);
            list.add(new Entry(Component.translatable("rtm.signal_flag.action.none"),
                    new PacketSignalFlag[]{new PacketSignalFlag("", PacketSignalFlag.KEEP, PacketSignalFlag.KEEP)},
                    SignalFlagWheelIcon.of(held), NEUTRAL));
        }
        for (SignalFlagSignals.Signal a : SignalFlagSignals.all()) {
            if (!a.possibleWith(player) || a.id().equals(current)) continue;
            int accent = a.red() == PacketSignalFlag.UNFURL ? RED : a.green() == PacketSignalFlag.UNFURL ? GREEN : NEUTRAL;
            SignalFlagWheelIcon icon = a.icon() != null ? a.icon() : signalIcon(player, a);
            list.add(new Entry(a.name(), new PacketSignalFlag[]{new PacketSignalFlag(a.id(), a.red(), a.green())}, icon, accent));
        }
        return list;
    }

    private static Entry single(ItemStack stack, InteractionHand hand, boolean bothHands) {
        boolean unfurl = !ItemSignalFlag.isUnfurled(stack);
        Component label = Component.translatable(unfurl ? "rtm.signal_flag.wheel.unfurl" : "rtm.signal_flag.wheel.furl", stack.getHoverName());
        if (bothHands) {
            label = Component.translatable(hand == InteractionHand.MAIN_HAND ? "rtm.signal_flag.wheel.main_hand" : "rtm.signal_flag.wheel.off_hand", label);
        }
        int accent = stack.getItem() instanceof ItemSignalFlag f && f.color == ItemSignalFlag.Color.RED ? RED : GREEN;
        return new Entry(label, new PacketSignalFlag[]{new PacketSignalFlag(hand, unfurl)}, SignalFlagWheelIcon.of(List.of(shown(stack, unfurl))), accent);
    }

    /** the default icon of a signal: the flags it needs (both held ones when it needs none) as it leaves them */
    private static SignalFlagWheelIcon signalIcon(Player player, SignalFlagSignals.Signal a) {
        ItemStack red = ItemSignalFlag.flagOf(player, ItemSignalFlag.Color.RED), green = ItemSignalFlag.flagOf(player, ItemSignalFlag.Color.GREEN);
        boolean any = a.needsRed() || a.needsGreen();
        List<ItemStack> list = new ArrayList<>();
        if (!red.isEmpty() && (a.needsRed() || !any)) list.add(after(red, a.red()));
        if (!green.isEmpty() && (a.needsGreen() || !any)) list.add(after(green, a.green()));
        return SignalFlagWheelIcon.of(list);
    }

    private static ItemStack after(ItemStack flag, byte state) {
        return state == PacketSignalFlag.KEEP ? flag : shown(flag, state == PacketSignalFlag.UNFURL);
    }

    /** a copy of the flag furled / unfurled, for an icon */
    private static ItemStack shown(ItemStack flag, boolean unfurled) {
        ItemStack copy = flag.copyWithCount(1);
        ItemSignalFlag.setUnfurled(copy, unfurled);
        return copy;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2, cy = this.height / 2;
        float dx = mouseX - cx, dy = mouseY - cy;
        this.hovered = -1;
        int n = this.entries.size();
        if (dx * dx + dy * dy >= DEAD_ZONE * DEAD_ZONE && n > 0) {
            // entry i is centred at -90° + i * 360° / n (the first one at the top); the slice under the mouse is hovered
            double a = Math.toDegrees(Math.atan2(dy, dx)) + 90.0D;
            this.hovered = Math.floorMod((int) Math.round(a * n / 360.0D), n);
        }
        // slices: dark see-through, the pointed one light and standing out, its outer edge in the signal's colour
        float half = 180.0F / Math.max(n, 1);
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < n; ++i) {
            boolean on = i == this.hovered;
            float mid = -90.0F + 360.0F * i / n, a0 = mid - half + GAP_DEG, a1 = mid + half - GAP_DEG;
            float outer = on ? OUTER + POP : OUTER;
            int accent = this.entries.get(i).accent();
            ring(b, m, cx, cy, INNER, outer - (on ? 3.0F : 1.5F), a0, a1, on ? 0xD8F4F4F4 : 0x90000000);
            ring(b, m, cx, cy, outer - (on ? 3.0F : 1.5F), outer, a0, a1, on ? accent : (accent & 0x00FFFFFF) | 0xA0000000);
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.disableBlend();
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xE0FFFFFF);
        // label (wrapped to the slice width, two lines at most, smaller when still too wide) with the icon under it
        for (int i = 0; i < n; ++i) {
            boolean on = i == this.hovered;
            Entry e = this.entries.get(i);
            float r = (INNER + OUTER) * 0.5F + (on ? POP * 0.5F : 0.0F);
            double a = Math.toRadians(-90.0D + 360.0D * i / n);
            int x = cx + Math.round((float) Math.cos(a) * r), y = cy + Math.round((float) Math.sin(a) * r);
            int maxW = n <= 2 ? 90 : Math.max(36, (int) (2.0D * r * Math.sin(Math.PI / n)) - 8);
            List<FormattedCharSequence> lines = this.lines(e.label(), maxW);
            int widest = 0;
            for (FormattedCharSequence l : lines) widest = Math.max(widest, this.font.width(l));
            float scale = Math.min(1.0F, Math.max(0.6F, (float) maxW / Math.max(widest, 1)));
            int textH = Math.round(lines.size() * 9 * scale), iconH = e.icon() == null ? 0 : SignalFlagWheelIcon.SIZE + 2;
            int top = y - (textH + iconH) / 2;
            int color = on ? 0xFF202020 : 0xFFFFFFFF;
            g.pose().pushPose();
            g.pose().translate(x, top, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            for (int k = 0; k < lines.size(); ++k) {
                FormattedCharSequence l = lines.get(k);
                g.drawString(this.font, l, -this.font.width(l) / 2, k * 9, color, !on);
            }
            g.pose().popPose();
            if (e.icon() != null) e.icon().draw(g, x, top + textH + 2);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    /**
     * the label in lines of at most {@code maxW}: broken before a bracket ("展開紅色手旗" / "（主手）") when there is
     * one, else where the font breaks it; two lines at most (longer labels are drawn smaller instead)
     */
    private List<FormattedCharSequence> lines(Component label, int maxW) {
        String text = label.getString();
        if (this.font.width(text) <= maxW) return List.of(label.getVisualOrderText());
        int cut = Math.max(text.lastIndexOf('（'), text.lastIndexOf(" ("));
        if (cut > 0) {
            return List.of(Component.literal(text.substring(0, cut).trim()).getVisualOrderText(),
                    Component.literal(text.substring(cut).trim()).getVisualOrderText());
        }
        List<FormattedCharSequence> lines = this.font.split(label, maxW);
        return lines.size() <= 2 ? lines : List.of(label.getVisualOrderText());
    }

    /** a slice of the ring between radii r0..r1 and angles a0..a1 (degrees, 0 = +x, clockwise on screen) */
    private static void ring(BufferBuilder b, Matrix4f m, float cx, float cy, float r0, float r1, float a0, float a1, int argb) {
        int steps = Math.max(2, (int) Math.ceil((a1 - a0) / 6.0F));
        for (int k = 0; k < steps; ++k) {
            double t0 = Math.toRadians(a0 + (a1 - a0) * k / steps), t1 = Math.toRadians(a0 + (a1 - a0) * (k + 1) / steps);
            float c0 = (float) Math.cos(t0), s0 = (float) Math.sin(t0), c1 = (float) Math.cos(t1), s1 = (float) Math.sin(t1);
            b.vertex(m, cx + c0 * r1, cy + s0 * r1, 0.0F).color(argb).endVertex();
            b.vertex(m, cx + c0 * r0, cy + s0 * r0, 0.0F).color(argb).endVertex();
            b.vertex(m, cx + c1 * r0, cy + s1 * r0, 0.0F).color(argb).endVertex();
            b.vertex(m, cx + c1 * r1, cy + s1 * r1, 0.0F).color(argb).endVertex();
        }
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (this.minecraft != null && this.minecraft.options.keyPickItem.matches(keyCode, scanCode)) {
            this.choose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.minecraft != null && this.minecraft.options.keyPickItem.matchesMouse(button)) {
            this.choose();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            this.choose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void choose() {
        if (this.hovered >= 0 && this.hovered < this.entries.size()) {
            for (PacketSignalFlag p : this.entries.get(this.hovered).packets()) {
                if (p.action != null) SignalFlagPoses.chosen();
                RTMCore.NETWORK_WRAPPER.sendToServer(p);
            }
        }
        this.onClose();
    }
}
