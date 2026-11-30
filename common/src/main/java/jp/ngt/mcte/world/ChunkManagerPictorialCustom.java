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

import tw.com.c_trec.rtmr.mcte.world.LegacyBiome;
import tw.com.c_trec.rtmr.mcte.world.MCTEWorldGen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * The biome provider of a pictorial world (1.12 {@code WorldTypePictorial#getBiomeProvider}): the biome image through
 * the color map when the world has one; otherwise 1.12 used the default BiomeProvider whose layers came from
 * {@code WorldTypePictorial#getBiomeLayer} = {@link GenLayerPictorialCustom}, i.e. PLAINS everywhere.
 * <p>
 * port: 1.20 stores biomes per 4x4x4 cell (1.12: per block column); each cell takes the image biome at its center
 * column. The settings are read on first use (they live in the world folder, unknown when this is decoded).
 */
public class ChunkManagerPictorialCustom extends BiomeSource {
    public static final Codec<ChunkManagerPictorialCustom> CODEC = RecordCodecBuilder.create(i -> i.group(
                    RegistryOps.retrieveGetter(Registries.BIOME),
                    Codec.STRING.optionalFieldOf("options", "").forGetter(s -> s.options))
            .apply(i, i.stable(ChunkManagerPictorialCustom::new)));

    private final HolderGetter<Biome> biomes;
    final String options;
    private final Map<ResourceKey<Biome>, Holder<Biome>> holders = new ConcurrentHashMap<>();
    private final Holder<Biome> plains;

    public ChunkManagerPictorialCustom(HolderGetter<Biome> biomes, String options) {
        this.biomes = biomes;
        this.options = options;
        this.plains = biomes.getOrThrow(Biomes.PLAINS);
    }

    /** temperature of a 1.20 biome id written to mcte.cfg by the port (null when the biome does not exist) */
    Function<ResourceKey<Biome>, Float> modernBiomes() {
        return key -> this.biomes.get(key).map(h -> h.value().getBaseTemperature()).orElse(null);
    }

    WorldData worldData() {
        return MCTEWorldGen.worldData(this.options, this.modernBiomes());
    }

    /** 1.12 {@code world.getBiome(pos)} of the pictorial world, as the generator sees it */
    public LegacyBiome getLegacyBiome(int x, int z) {
        WorldData data = this.worldData();
        if (data == null || data.getWorldGenerator() == null || !data.getWorldGenerator().hasBiomesData()) {
            return GenLayerPictorialCustom.BIOME;
        }
        return data.getWorldGenerator().getBiome(x, z);
    }

    public Holder<Biome> holder(LegacyBiome biome) {
        if (biome == LegacyBiome.PLAINS) return this.plains;
        return this.holders.computeIfAbsent(biome.key, k -> this.biomes.get(k).<Holder<Biome>>map(h -> h).orElse(this.plains));
    }

    @Override
    protected Codec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        Set<Holder<Biome>> set = new LinkedHashSet<>();
        set.add(this.plains);
        WorldData data = this.worldData();
        if (data != null) {
            for (LegacyBiome b : data.biomeMap.values()) set.add(this.holder(b));
        }
        return set.stream();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return this.holder(this.getLegacyBiome((x << 2) + 2, (z << 2) + 2));
    }
}
