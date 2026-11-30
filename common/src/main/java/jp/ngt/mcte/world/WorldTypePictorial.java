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
 * 1.12 {@code WorldType "pictorial"}. port: a world preset ({@code data/mcte/worldgen/world_preset/pictorial.json},
 * listed in the create-world "World Type" button through the {@code minecraft:normal} preset tag).
 * <ul>
 * <li>getBiomeProvider: {@link ChunkManagerPictorialCustom}; getBiomeLayer: {@link GenLayerPictorialCustom}</li>
 * <li>getChunkGenerator: {@link ChunkProviderPictorialCustom}</li>
 * <li>getMinimumSpawnHeight / getHorizon: {@link ChunkProviderPictorialCustom#getSpawnHeight}; the client horizon was
 * 63 in practice (the client world has no save folder, so 1.12 found no settings) = 1.20's default</li>
 * <li>isCustomizable / onCustomizeButton: {@code jp.ngt.mcte.gui.GuiCreatePictorialWorld} (WorldCreationUiStateMixin)</li>
 * <li>server.properties level-type "pictorial": DedicatedServerLevelTypeMixin</li>
 * </ul>
 */
public final class WorldTypePictorial {
    private WorldTypePictorial() {
    }

    public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, new ResourceLocation(MCTE.MODID, "pictorial"));
}
