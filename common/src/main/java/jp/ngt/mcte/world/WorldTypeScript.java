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
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/**
 * 1.12 {@code WorldType "script"}: {@link ChunkProviderScript}, spawn height 150, horizon 63, the default biome
 * provider (the chunks themselves say OCEAN, which is what 1.20 stores: fixed ocean biome source).
 * port: world preset {@code data/mcte/worldgen/world_preset/script.json}. 1.12 showed a "Customize" button that did
 * nothing; 1.20 shows it disabled (no editor).
 */
public final class WorldTypeScript {
    private WorldTypeScript() {
    }

    public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, new ResourceLocation(MCTE.MODID, "script"));
}
