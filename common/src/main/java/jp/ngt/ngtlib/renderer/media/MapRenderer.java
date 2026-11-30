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

package jp.ngt.ngtlib.renderer.media;


import com.mojang.blaze3d.platform.NativeImage;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.BufferBuilder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.DefaultVertexFormats;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GlStateManager;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Tessellator;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.NGTUtilClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.awt.image.BufferedImage;
import java.util.Arrays;

/**
 * port: 1.12 drew a MapData through MapItemRenderer (renderMap / updateMapTexture). The 1.20 MapRenderer is keyed by
 * map id and draws through RenderType buffers, so the 1.12 MapItemRenderer.Instance it used is reproduced here: a
 * 128x128 dynamic texture filled from the map colours once (1.12 updateMapTexture is called only by the constructor),
 * drawn as the 1.12 POSITION_TEX quad with the same GL state changes. The map has no decorations (1.12 drew none either:
 * the MapData is not tracked by any player).
 */
@Environment(EnvType.CLIENT)
public class MapRenderer extends ImageBase {
    /** 1.12 MapItemRenderer#clearLoadedMaps (EntityRenderer#resetData, on Minecraft#loadWorld(null) = disconnect) */
    private static volatile int clearCount;
    private static boolean hooked;

    private MapItemSavedData mapData;
    private final String mapName;
    private DynamicTexture mapTexture;
    private ResourceLocation location;
    private int textureClearCount;

    public static MapRenderer create(String pos) {
        String[] sa = pos.split(",");
        int x = Integer.valueOf(sa[0]);
        int y = Integer.valueOf(sa[1]);
        int z = Integer.valueOf(sa[2]);
        return new MapRenderer(x, y, z);
    }

    private MapRenderer(int x, int y, int z) {
        if (!hooked) {
            hooked = true;
            ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ++clearCount);
        }
        String name = "ngt_mapdata_" + System.currentTimeMillis();
        this.mapName = name;
        // 1.12 new MapData(name), calculateMapCenter(x, z, 3), dimension, trackingPosition / unlimitedTracking false
        this.mapData = MapItemSavedData.createFresh(x, z, (byte) 3, false, false, NGTUtil.getClientWorld().dimension());

        //MapInfo mapinfo = this.mapData.getMapInfo(NGTUtilClient.getMinecraft().player);

        int depth = 0;//0~2
        byte color = (byte) (MapColor.WATER.id * 4 + depth);
        Arrays.fill(this.mapData.colors, color);
        this.updateMapTexture();
    }

    /** 1.12 MapItemRenderer#updateMapTexture -> getMapRendererInstance(mapData).updateMapTexture() */
    private void updateMapTexture() {
        this.getInstance();
        NativeImage pixels = this.mapTexture.getPixels();
        for (int i = 0; i < 16384; ++i) {
            int j = this.mapData.colors[i] & 255;
            int argb;
            if (j / 4 == 0) {
                argb = (i + i / 128 & 1) * 8 + 16 << 24;
            } else {
                // 1.12 MapColor.COLORS[j / 4].getMapColor(j & 3) (same colours, ids and brightness factors in 1.20)
                int col = MapColor.byId(j / 4).col;
                int mod = MapColor.Brightness.byId(j & 3).modifier;
                argb = 0xFF000000 | ((col >> 16 & 255) * mod / 255) << 16 | ((col >> 8 & 255) * mod / 255) << 8 | (col & 255) * mod / 255;
            }
            //NativeImage#setPixelRGBA takes ABGR
            pixels.setPixelRGBA(i % 128, i / 128, (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16));
        }
        this.mapTexture.upload();
    }

    /**
     * 1.12 MapItemRenderer#getMapRendererInstance: a new Instance (all pixels 0) when there is none for the map name,
     * which is the case again after clearLoadedMaps
     */
    private void getInstance() {
        if (this.mapTexture == null || this.textureClearCount != clearCount) {
            if (this.location != null) {
                NGTUtilClient.getMinecraft().getTextureManager().release(this.location);
            }
            this.textureClearCount = clearCount;
            this.mapTexture = new DynamicTexture(128, 128, true);
            NativeImage pixels = this.mapTexture.getPixels();
            pixels.fillRect(0, 0, 128, 128, 0);
            this.mapTexture.upload();
            this.location = NGTUtilClient.getMinecraft().getTextureManager().register("map/" + this.mapName, this.mapTexture);
        }
    }

    @Override
    public void render(float width, float height, boolean fitAspectRatio) {
        float scale = 1.0F / 64.0F;
        GL11.glTranslatef(0.5F, -0.5F, 0.0625F);
        GL11.glScalef(-scale, scale, scale);
        this.renderMap();//falseでマップ上アイコン描画
    }

    /** 1.12 MapItemRenderer#renderMap(mapData, false) -> Instance#render(false) */
    private void renderMap() {
        this.getInstance();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder bufferbuilder = tessellator.getBuffer();
        NGTUtilClient.bindTexture(this.location);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        GlStateManager.disableAlpha();
        bufferbuilder.begin(7, DefaultVertexFormats.POSITION_TEX);
        bufferbuilder.pos(0.0D, 128.0D, -0.009999999776482582D).tex(0.0D, 1.0D).endVertex();
        bufferbuilder.pos(128.0D, 128.0D, -0.009999999776482582D).tex(1.0D, 1.0D).endVertex();
        bufferbuilder.pos(128.0D, 0.0D, -0.009999999776482582D).tex(1.0D, 0.0D).endVertex();
        bufferbuilder.pos(0.0D, 0.0D, -0.009999999776482582D).tex(0.0D, 0.0D).endVertex();
        tessellator.draw();
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
        // 1.12 then bound the map icon texture (no decorations to draw) and pushed / popped an unused matrix
        NGTUtilClient.bindTexture(MAP_ICONS);
    }

    /** 1.12 MapItemRenderer.TEXTURE_MAP_ICONS */
    private static final ResourceLocation MAP_ICONS = new ResourceLocation("textures/map/map_icons.png");

    @Override
    public BufferedImage getImage() {
        return null;
    }

    @Override
    public int getTextureId() {
        return 0;
    }
}
