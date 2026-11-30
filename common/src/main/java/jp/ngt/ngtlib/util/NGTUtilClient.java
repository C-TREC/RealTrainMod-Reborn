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

package jp.ngt.ngtlib.util;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/**
 * port: registerItemModel / registerEntityRender / registerBuildinModel / registerNoModelBlockAsItem (Forge
 *  ModelLoader / RenderingRegistry) are intentionally omitted: the 1.20 registration is done in RTMBlock / RTMItem
 *  initClient, RTMClient (renderers) and the item model JSONs.
 */
@Environment(EnvType.CLIENT)
public final class NGTUtilClient {
    /**
     * -1:未初期化, 0:シェーダーなし, 1:シェーダーあり
     */

    public static Minecraft getMinecraft() {
        return Minecraft.getInstance();
    }

    /**
     * 1.12 TextureManager#bindTexture: binds the (loaded on demand) texture for the following legacy GL draws.
     * Raw pack names (ResourceLocationCustom) are mapped with PackPaths.toMinecraft.
     */
    public static void bindTexture(ResourceLocation par1) {
        ResourceLocation rl = MC_LOCATIONS.computeIfAbsent(par1, tw.com.c_trec.rtmr.compat.pack.PackPaths::toMinecraft);
        // port (user decision 2026-11-14, async pack textures): pack textures load in the background (PackTextures);
        // until loaded the placeholder is bound. In a display list the id is looked up at replay, so a list compiled
        // while the texture was loading binds the loaded texture later (and the current one after a resource reload).
        if (LegacyGL.isRecording()) {
            LegacyGL.bindTexture(() -> tw.com.c_trec.rtmr.compat.pack.PackTextures.bindId(rl));
        } else {
            LegacyGL.bindTexture(tw.com.c_trec.rtmr.compat.pack.PackTextures.bindId(rl));
        }
    }

    /** raw pack location -> sanitized Minecraft location (PackPaths.toMinecraft), render thread only */
    private static final java.util.Map<ResourceLocation, ResourceLocation> MC_LOCATIONS = new java.util.HashMap<>();

    public static int getLightValue(Level world, int x, int y, int z) {
        if (world.hasChunkAt(new BlockPos(x, 0, z))) { // 1.12 isBlockLoaded(pos, false)
            BlockPos pos = new BlockPos(x, y, z);
            int sky = world.getBrightness(LightLayer.SKY, pos);
            int block = world.getBrightness(LightLayer.BLOCK, pos);
            return sky > block ? sky : block;
        }
        return 0;
    }

    /**
     * @return シェーダーModを使用しているか
     */
    public static boolean usingShader() {
        // 1.12 searched the reparseable coremods for NGTCore.shaderModName ("ShadersModCore"); callers turn off the effects
        // shaders draw themselves (vehicle light effect, AE head light). port (user decision 2026-11-14): a shader pack
        // in use under Iris (Iris without a pack renders like vanilla, so those effects stay on)
        return tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat.isShaderPackInUse();
    }

    /**
     * 例:"minecraft:blocks/lava_still"
     */
    public static TextureAtlasSprite getIcon(String name) {
        // 1.12 TextureMap#getAtlasSprite("minecraft:blocks/x"); 1.20 block atlas names are "minecraft:block/x"
        // 1.12 ResourceLocation lower-cased the name (decoration models use "rtm:blocks/fireBrick"); a name that is still
        //  not a valid 1.20 location gets the missing sprite like an unknown 1.12 name
        ResourceLocation rl = ResourceLocation.tryParse(name.toLowerCase(java.util.Locale.ROOT));
        if (rl == null) {
            rl = net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation();
        }
        String path = rl.getPath().startsWith("blocks/") ? "block/" + rl.getPath().substring(7) : rl.getPath();
        return getMinecraft().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS).getSprite(new ResourceLocation(rl.getNamespace(), path));
    }
}
