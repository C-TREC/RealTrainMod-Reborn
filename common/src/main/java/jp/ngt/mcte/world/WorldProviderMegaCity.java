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

package jp.ngt.mcte.world;

import jp.ngt.mcte.MCTE;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;

/**
 * 1.12 {@code DimensionType.register("MEGA_CITY", "_mega", 100, WorldProviderMegaCity.class, false)}.
 * port: the dimension is data ({@code data/mcte/dimension/mega_city.json}, dimension type
 * {@code mcte:mega_city}: sky light, no ceiling, y 0..255 like 1.12, beds work, overworld sky); the provider's
 * behaviour lives where 1.20 asks for it:
 * <ul>
 * <li>{@code getHorizon() = 16}: client mixin on ClientLevelData#getHorizonHeight ({@link #HORIZON});</li>
 * <li>{@code canRespawnHere() = true}: a player who dies here without a respawn point respawns here
 * (PlayerList#respawn mixin), as Forge 1.12;</li>
 * <li>{@code init()}: BiomeProviderSingle(MEGA_CITY) -> plains (see {@link ChunkProviderMegaCity});</li>
 * <li>{@code createChunkGenerator()}: {@link ChunkProviderMegaCity};</li>
 * <li>old worlds keep using their {@code DIM100} folder (DimensionType#getStorageFolder mixin).</li>
 * </ul>
 */
public final class WorldProviderMegaCity {
    private WorldProviderMegaCity() {
    }

    public static final ResourceLocation ID = new ResourceLocation(MCTE.MODID, "mega_city");
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, ID);
    public static final ResourceKey<LevelStem> STEM = ResourceKey.create(Registries.LEVEL_STEM, ID);
    /** 1.12 WorldProviderMegaCity#getHorizon */
    public static final double HORIZON = 16.0D;
    /** 1.12 save folder of dimension 100 */
    public static final String LEGACY_FOLDER = "DIM" + MCTE.DIMID_MEGA_CITY;
}
