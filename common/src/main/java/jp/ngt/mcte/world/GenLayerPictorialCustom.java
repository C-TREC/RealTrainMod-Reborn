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

/**
 * port: 1.12 {@code WorldTypePictorial#getBiomeLayer} returned this layer, which fills every position with PLAINS
 * (so a pictorial world without a biome image is all plains). 1.20 has no GenLayer; {@link ChunkManagerPictorialCustom}
 * uses {@link #BIOME} directly.
 */
public final class GenLayerPictorialCustom {
    public static final LegacyBiome BIOME = LegacyBiome.PLAINS;

    private GenLayerPictorialCustom() {
    }
}
