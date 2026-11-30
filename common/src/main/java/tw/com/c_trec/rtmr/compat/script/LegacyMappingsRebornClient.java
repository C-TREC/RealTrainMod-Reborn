package tw.com.c_trec.rtmr.compat.script;

import jp.ngt.ngtlib.util.NGTUtilClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.method;

/** Client-only legacy members of the third tranche (see {@link LegacyMappingsReborn}). */
@Environment(EnvType.CLIENT)
public final class LegacyMappingsRebornClient {
    private LegacyMappingsRebornClient() {
    }

    /** block textures renamed by the 1.13 flattening that pack scripts name ("minecraft:blocks/grass_top") */
    private static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("grass_top", "grass_block_top"),
            Map.entry("grass_side", "grass_block_side"),
            Map.entry("grass_side_overlay", "grass_block_side_overlay"),
            Map.entry("grass_side_snowed", "grass_block_snow"),
            Map.entry("stonebrick", "stone_bricks"),
            Map.entry("brick", "bricks"),
            Map.entry("planks_oak", "oak_planks"),
            Map.entry("log_oak", "oak_log"),
            Map.entry("log_oak_top", "oak_log_top"),
            Map.entry("leaves_oak", "oak_leaves"),
            Map.entry("hardened_clay", "terracotta"),
            Map.entry("wool_colored_white", "white_wool"));

    public static void register() {
        method(Minecraft.class, (mc, a) -> mc.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS), "func_147117_R", "getTextureMapBlocks");
        method(TextureAtlas.class, (t, a) -> atlasSprite(String.valueOf(a[0])), "func_110572_b", "getAtlasSprite");
        // TextureAtlasSprite (1.7.10 IIcon) UVs
        method(TextureAtlasSprite.class, (s, a) -> s.getU0(), "func_94209_e", "getMinU");
        method(TextureAtlasSprite.class, (s, a) -> s.getV0(), "func_94206_g", "getMinV");
        method(TextureAtlasSprite.class, (s, a) -> s.getU1(), "func_94212_f", "getMaxU");
        method(TextureAtlasSprite.class, (s, a) -> s.getV1(), "func_94210_h", "getMaxV");
        // 1.7.10 Block#getIcon(side, meta): the sprite of that face of the block's model
        method(Block.class, (b, a) -> faceSprite(b.defaultBlockState(), Direction.from3DDataValue(tw.com.c_trec.rtmr.compat.script.LegacyMembers.toInt32(a[0]))), "func_149691_a", "getIcon");
        LegacyMappingsReborn.clientLoadedBlockEntities = LegacyMappingsRebornClient::loadedBlockEntities;

        // 1.12 TextureUtil / DynamicTexture / TextureManager (E259 lib_CustomTexture: one texture per GIF / PNG frame)
        LegacyClassAliases.register("net.minecraft.client.renderer.texture.TextureUtil",
                () -> tw.com.c_trec.rtmr.compat.script.shim.LegacyTextureUtil.class);
        LegacyClassAliases.register("net.minecraft.client.renderer.texture.DynamicTexture",
                () -> tw.com.c_trec.rtmr.compat.script.shim.LegacyDynamicTexture.class);
        // 1.12 bindTexture(ResourceLocation) into the legacy draw state (1.20 TextureManager#bindForSetup binds GL directly)
        method(net.minecraft.client.renderer.texture.TextureManager.class, (tm, a) -> {
            tw.com.c_trec.rtmr.compat.script.shim.LegacyTextureUtil.bindTexture(tm, (net.minecraft.resources.ResourceLocation) a[0]);
            return null;
        }, "func_110577_a", "bindTexture");
        method(net.minecraft.client.renderer.texture.TextureManager.class, (tm, a) -> tw.com.c_trec.rtmr.compat.script.shim.LegacyTextureUtil
                .dynamicTextureLocation(tm, String.valueOf(a[0]), (net.minecraft.client.renderer.texture.DynamicTexture) a[1]),
                "func_110578_a", "getDynamicTextureLocation");
    }

    /** 1.12 TextureMap#getAtlasSprite with a 1.12 name ("minecraft:blocks/x"; renamed vanilla textures followed) */
    static TextureAtlasSprite atlasSprite(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        int colon = n.indexOf(':');
        String ns = colon < 0 ? "minecraft" : n.substring(0, colon);
        String path = colon < 0 ? n : n.substring(colon + 1);
        if ("minecraft".equals(ns)) {
            String dir = path.startsWith("blocks/") ? "blocks/" : path.startsWith("block/") ? "block/" : null;
            if (dir != null) {
                String base = path.substring(dir.length());
                path = "block/" + RENAMED.getOrDefault(base, base);
            }
        }
        return NGTUtilClient.getIcon(ns + ":" + path);
    }

    static TextureAtlasSprite faceSprite(BlockState state, Direction side) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        List<BakedQuad> quads = model.getQuads(state, side, RandomSource.create(42L));
        return quads.isEmpty() ? model.getParticleIcon() : quads.get(0).getSprite();
    }

    /** 1.12 World#loadedTileEntityList on the client: the block entities of the chunks within render distance */
    static List<BlockEntity> loadedBlockEntities(Level level) {
        List<BlockEntity> list = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || level == null) return list;
        int r = mc.options.getEffectiveRenderDistance() + 1;
        int cx = mc.player.chunkPosition().x, cz = mc.player.chunkPosition().z;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk != null) list.addAll(chunk.getBlockEntities().values());
            }
        }
        return list;
    }
}
