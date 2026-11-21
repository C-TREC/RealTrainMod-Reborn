package tw.com.c_trec.rtmr.compat.gui;

import com.google.common.collect.Ordering;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.Collection;

/**
 * 1.12 {@code net.minecraft.client.renderer.InventoryEffectRenderer}: shifts the GUI right and lists the active
 * potion effects on its left with the 1.12 layout (140x32 rows at guiLeft - 124). The row background and the effect
 * icons are the 1.20.4 sprites (the 1.12 inventory.png regions no longer exist).
 */
@Environment(EnvType.CLIENT)
public abstract class InventoryEffectRenderer extends GuiContainer {
    private static final ResourceLocation EFFECT_BACKGROUND = new ResourceLocation("container/inventory/effect_background_large");
    protected boolean hasActivePotionEffects;

    public InventoryEffectRenderer(AbstractContainerMenu inventorySlotsIn) {
        super(inventorySlotsIn);
    }

    @Override
    public void initGui() {
        super.initGui();
        this.updateActivePotionEffects();
    }

    protected void updateActivePotionEffects() {
        if (this.mc.player.getActiveEffects().isEmpty()) {
            this.guiLeft = (this.width - this.xSize) / 2;
            this.hasActivePotionEffects = false;
        } else {
            this.guiLeft = 160 + (this.width - this.xSize - 200) / 2;
            this.hasActivePotionEffects = true;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (this.hasActivePotionEffects) {
            this.drawActivePotionEffects();
        }
    }

    private void drawActivePotionEffects() {
        int i = this.guiLeft - 124;
        int j = this.guiTop;
        Collection<MobEffectInstance> collection = this.mc.player.getActiveEffects();
        if (collection.isEmpty()) {
            return;
        }
        LegacyGL.color(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(GL11.GL_LIGHTING);
        int l = 33;
        if (collection.size() > 5) {
            l = 132 / (collection.size() - 1);
        }
        for (MobEffectInstance effect : Ordering.natural().sortedCopy(collection)) {
            MobEffect potion = effect.getEffect();
            final int x = i;
            final int y = j;
            LegacyGui.withLegacyPose(() -> {
                GuiGraphics g = LegacyGui.graphics();
                g.blit(EFFECT_BACKGROUND, x, y, 0, 166, 140, 32); // 1.20.1 EffectRenderingInventoryScreen: inventory.png (0, 166)
                g.blit(x + 6, y + 7, 0, 18, 18, this.mc.getMobEffectTextures().get(potion));
            });
            String s1 = I18n.get(potion.getDescriptionId());
            if (effect.getAmplifier() == 1) {
                s1 = s1 + " " + I18n.get("enchantment.level.2");
            } else if (effect.getAmplifier() == 2) {
                s1 = s1 + " " + I18n.get("enchantment.level.3");
            } else if (effect.getAmplifier() == 3) {
                s1 = s1 + " " + I18n.get("enchantment.level.4");
            }
            this.fontRenderer.drawStringWithShadow(s1, (float) (i + 10 + 18), (float) (j + 6), 16777215);
            String s = MobEffectUtil.formatDuration(effect, 1.0F).getString();
            this.fontRenderer.drawStringWithShadow(s, (float) (i + 10 + 18), (float) (j + 6 + 10), 8355711);
            j += l;
        }
    }
}
