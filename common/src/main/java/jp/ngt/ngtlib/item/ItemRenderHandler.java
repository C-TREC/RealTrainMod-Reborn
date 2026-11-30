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

package jp.ngt.ngtlib.item;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.ngt.ngtlib.renderer.GLHelper;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * 1.12: NGTLib replaced {@code TileEntityItemStackRenderer.instance} and sent the items registered here to their
 * {@link IItemRendererCustom} (item models "builtin/entity"), the rest to the vanilla renderer.
 * port: each registered item gets a Fabric builtin item renderer that runs {@link IItemRendererCustom#renderItem} in a
 * LegacyGL section on the item pose (the GL state 1.12 RenderItem set up for TEISR: lighting, lightmap, colour white).
 */
@Environment(EnvType.CLIENT)
public class ItemRenderHandler {
    public static final ItemRenderHandler INSTANCE = new ItemRenderHandler();

    private final Map<Item, IItemRendererCustom> rendererMap = new HashMap<>();

    private ItemRenderHandler() {
    }

    public void renderByItem(ItemStack itemStack, PoseStack matrices, int light) {
        IItemRendererCustom renderer = this.rendererMap.get(itemStack.getItem());
        if (renderer == null) {
            return;
        }
        LegacyGL.begin(matrices.last().pose(), matrices.last().normal());
        // port: the item's GL state stays with the item (an item drawn inside a GUI section would otherwise leave the
        // lightmap on in the GUI's state)
        LegacyGL.pushAttrib();
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GLHelper.enableLighting();
            LegacyGL.setLightmapEnabled(true);
            GLHelper.setBrightness(light);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            renderer.renderItem(itemStack);
        } finally {
            LegacyGL.popAttrib();
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }

    public void register(Item item, IItemRendererCustom renderer) {
        if (this.rendererMap.put(item, renderer) == null) {
            RtmClientPlatform.registerItemRenderer(item,
                    (ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource buffers, int light, int overlay)
                            -> this.renderByItem(stack, matrices, light));
        }
    }
}
