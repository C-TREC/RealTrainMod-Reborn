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
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.math.AABBInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * MEGA_CITY generation: a one-block floor (stone / sandstone checkerboard by chunk) and, when a chunk is populated,
 * a random NGTO structure from {@code <mods>/mcte/structure/*.ngto} (copied from the built-in samples when the folder
 * has none), randomly rotated / mirrored, placed with its origin at the chunk corner + half its size, clipped to the
 * chunk (1.12 {@code Template#addBlocksToWorldChunk}).
 * <p>
 * port: 1.12 picked rotation / mirror / template with {@code world.rand}; here the world-generation region's random
 * (same calls in the same order; neither is reproducible between runs in 1.12 either). The unused 1.12 parts
 * (StructureData saved data, StructureConfig, init) are not ported.
 */
public class StructureManager {
    private static final String STRUCTURE_PATH = "mcte/structure/";

    private static final ResourceLocation[] SAMPLES = new ResourceLocation[]{
            new ResourceLocation("mcte", "structures/chino.ngto"),
            new ResourceLocation("mcte", "structures/hoppo.ngto")
    };

    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState SANDSTONE = Blocks.SANDSTONE.defaultBlockState();

    private volatile List<StructureTemplate> templates;

    public StructureManager() {
    }

    private List<StructureTemplate> templates() {
        List<StructureTemplate> t = this.templates;
        if (t == null) {
            synchronized (this) {
                t = this.templates;
                if (t == null) {
                    t = new ArrayList<>();
                    this.loadStructures(t);
                    this.templates = t;
                }
            }
        }
        return t;
    }

    private void loadStructures(List<StructureTemplate> templates) {
        File folder = new File(NGTFileLoader.getModsDir().get(0), STRUCTURE_PATH);
        folder.mkdirs();
        try {
            List<File> list = NGTFileLoader.findFileInDirectory(folder, (file) -> {
                return file.getName().endsWith(".ngto");
            });
            for (File file : list) {
                NGTObject ngto = NGTObject.importFromFile(file, 1.0F);
                if (ngto == null) {
                    // port: 1.12 NPE'd (world generation crash); the unreadable file is skipped
                    MCTE.LOGGER.error("[MCTE] cannot read structure {}", file);
                    continue;
                }
                templates.add(ngto.toTemplate(null));
            }
        } catch (IOException e) {
            e.printStackTrace();
        }

        if (templates.isEmpty())//フォルダが空ならサンプルをコピー＆ロード
        {
            this.loadSample(folder, templates);
        }
        MCTE.LOGGER.info("[MCTE] MEGA_CITY structures: {} from {}", templates.size(), folder);
    }

    private void loadSample(File folder, List<StructureTemplate> templates) {
        for (int i = 0; i < SAMPLES.length; ++i) {
            try (InputStream is = NGTFileLoader.getInputStream(SAMPLES[i])) {
                NGTObject sample = NGTObject.load(is);
                if (sample == null) continue;
                sample.exportToFile(new File(folder, "sample_" + i + ".ngto"));
                templates.add(sample.toTemplate(null));
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * 地形のベースと海の生成
     *
     * @param par1 chunkX
     * @param par2 chunkZ
     * @param par3 16*16*256 (port: sets local x, y, z of the chunk)
     */
    public void setBlocksInChunk(int par1, int par2, BlockSetter par3) {
        boolean flag = (par1 % 2) + (par2 % 2) == 1;//市松模様
        BlockState state = flag ? STONE : SANDSTONE;

        AABBInt aabb = new AABBInt(16, 1, 16);
        aabb.repeat((x, y, z, count) -> {
            par3.set(x, y, z, state);
        });
    }

    public interface BlockSetter {
        void set(int x, int y, int z, BlockState state);
    }

    public void populate(WorldGenLevel world, int par1, int par2) {
        List<StructureTemplate> templates = this.templates();
        if (templates.isEmpty()) {
            return;
        }

        int chunkX = par1 << 4;
        int chunkZ = par2 << 4;

        RandomSource rand = world.getRandom();
        Rotation rotation = Rotation.values()[rand.nextInt(Rotation.values().length)];
        Mirror mirror = Mirror.values()[rand.nextInt(Mirror.values().length)];
        ChunkPos chunkPos = new ChunkPos(par1, par2);
        // 1.12 PlacementSettings: setChunk -> bounding box (chunk, y 0..255); ignoreEntities and ignoreStructureBlock true
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setMirror(mirror)
                .setBoundingBox(new BoundingBox(chunkPos.getMinBlockX(), 0, chunkPos.getMinBlockZ(), chunkPos.getMaxBlockX(), 255, chunkPos.getMaxBlockZ()))
                .setIgnoreEntities(true).setKeepLiquids(false)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);

        StructureTemplate template = templates.get(rand.nextInt(templates.size()));
        Vec3i size = template.getSize();
        BlockPos center = new BlockPos(chunkX + (size.getX() / 2), 1, chunkZ + (size.getZ() / 2));
        template.placeInWorld(world, center, center, settings, rand, 2);
    }
}
