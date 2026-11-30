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

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.Config;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Settings of a pictorial world: {@code <world>/mcte/mcte.cfg} (NGT Config format, same file as 1.12 / 1.7.10),
 * {@code terrain.png} (red channel... the low byte = height) and {@code biomes.png} (RGB = biome via the color map).
 * <p>
 * port: biomes are {@link LegacyBiome} (the 1.12 Biome fields the generator reads); the base block is a 1.20
 * BlockState. 1.12 names in mcte.cfg ("minecraft:stone", "Extreme Hills") are read through the 1.12 tables; blocks /
 * biomes chosen in the port that 1.12 cannot name are written as 1.20 ids.
 */
public class WorldData {
    //private Properties prop = new Properties();
    private Config cfg = new Config();
    private WorldGenerator generator;
    public Map<Integer, LegacyBiome> biomeMap = new TreeMap<Integer, LegacyBiome>();//getが早い
    public BlockState baseBlock = Blocks.STONE.defaultBlockState();
    public String terrainImagePath;
    public String biomesImagePath;
    public int minY;
    public float yScale = 1.0F;//>0.0
    public int seaLevel = 63;
    //public int skyColor;

    /** port: temperature of a 1.20 biome id written by the port (null: biome unknown -> "Plains", as 1.12) */
    private final Function<ResourceKey<Biome>, Float> modernBiomes;

    /**
     * @param par1 コンフィグ一時ファイルのパス
     */
    public WorldData(String par1) {
        this(par1, null);
    }

    public WorldData(String par1, Function<ResourceKey<Biome>, Float> modernBiomes) {
        this.modernBiomes = modernBiomes;
        File file = new File(par1 == null ? "" : par1);
        try {
            this.loadWorldData(file);
        } catch (IOException e) {
        }
    }

    /**
     * @param par1 MCTEフォルダ
     * @param par2 コンフィグ一時ファイルのパス(null OK)
     * @throws IOException
     */
    protected WorldData(File par1, String par2, Function<ResourceKey<Biome>, Float> modernBiomes) throws IOException {
        this.modernBiomes = modernBiomes;
        if (par1.exists() || par2 == null) {
            this.init(par1, false);
        } else {
            par1.mkdir();
            File tmpFile = new File(par2);
            File cfgFile = new File(par1, "mcte.cfg");
            Files.copy(tmpFile.toPath(), cfgFile.toPath());
            tmpFile.delete();
            this.init(par1, true);
        }
    }

    /**
     * @param par1 MCTEフォルダ
     * @param par2 初期化処理(画像のコピー)
     * @throws IOException
     */
    private void init(File par1, boolean par2) throws IOException {
        File cfgFile = new File(par1, "mcte.cfg");
        this.loadWorldData(cfgFile);
        File terrainImg = new File(par1, "terrain.png");
        File biomesImg = new File(par1, "biomes.png");

        if (par2) {
            if (this.cfg.containsKey("Image", "terrain")) {
                File imgFile = new File(this.cfg.getProperty("Image", "terrain"));
                Files.copy(imgFile.toPath(), terrainImg.toPath());
            }

            if (this.cfg.containsKey("Image", "biomes")) {
                File imgFile = new File(this.cfg.getProperty("Image", "biomes"));
                Files.copy(imgFile.toPath(), biomesImg.toPath());
            }
        }

        this.generator = new WorldGenerator(terrainImg, biomesImg);
    }

    public static void getBiomeColorMapFromString(Map<Integer, LegacyBiome> par1, String par2, Function<ResourceKey<Biome>, Float> modernBiomes) {
        if (par2 == null || par2.length() == 0) {
            return;
        }

        String[] sa0 = par2.split(",");
        for (String s : sa0) {
            String[] sa1 = s.split(":");
            // port: "0x00ff00:minecraft:plains" (a 1.20 id written by the port) has 3 parts; 1.12 names have 2
            if (sa1.length == 2 || sa1.length == 3) {
                try {
                    int color = Integer.decode(sa1[0]);
                    String name = sa1.length == 2 ? sa1[1] : sa1[1] + ":" + sa1[2];
                    LegacyBiome biome = getBiomeFromName(name, modernBiomes);
                    par1.put(color, biome);
                } catch (NumberFormatException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    public static String getStringFromBiomeColorMap(Map<Integer, LegacyBiome> par1) {
        StringBuilder sb = new StringBuilder();
        Set<Entry<Integer, LegacyBiome>> set = par1.entrySet();
        for (Entry<Integer, LegacyBiome> entry : set) {
            sb.append(String.format("0x%06x", entry.getKey())).append(":").append(entry.getValue().cfgName).append(",");
        }
        return sb.toString();
    }

    /**
     * 該当するものがない場合、"Plains"を返す
     */
    public static LegacyBiome getBiomeFromName(String par1, Function<ResourceKey<Biome>, Float> modernBiomes) {
        return LegacyBiome.byName(par1, modernBiomes);
    }

    /**
     * port: 1.12 took the World (save handler directory). The world folder is passed instead (the chunk generator is
     * decoded before the level exists).
     */
    public static WorldData getWorldData(File saveDir, String cfgPath, Function<ResourceKey<Biome>, Float> modernBiomes) {
        File mcteDir = new File(saveDir, "mcte");
        if (mcteDir.exists()) {
            try {
                return new WorldData(mcteDir, null, modernBiomes);
            } catch (IOException e) {
                e.printStackTrace();
            }
        } else {
            if (cfgPath != null && cfgPath.length() > 0) {
                try {
                    return new WorldData(mcteDir, cfgPath, modernBiomes);
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }

        return null;
    }

    private void loadWorldData(File par1) throws IOException {
        //this.prop.load(new FileInputStream(par1));
        this.cfg.load(par1);
        this.terrainImagePath = this.cfg.getProperty("Image", "terrain");
        this.biomesImagePath = this.cfg.getProperty("Image", "biomes");
        this.minY = NGTMath.getIntFromString(this.cfg.getProperty("World", "minY"), 0, 255, 0);
        this.yScale = NGTMath.getFloatFromString(this.cfg.getProperty("World", "yScale"), 0.00390625F, 256.0F, 1.0F);
        this.seaLevel = NGTMath.getIntFromString(this.cfg.getProperty("World", "seaLevel"), 0, 256, 63);
        getBiomeColorMapFromString(this.biomeMap, this.cfg.getProperty("Biome", "biome_color"), this.modernBiomes);
        this.baseBlock = getBlockFromName(this.cfg.getProperty("Block", "baseBlock"));
        if (this.baseBlock == null) {
            this.baseBlock = Blocks.STONE.defaultBlockState();
        }
    }

    /**
     * port: 1.12 {@code Block.getBlockFromName(name).getDefaultState()}: a 1.12 name ("minecraft:grass", "minecraft:snow")
     * through the 1.12 id table first (the same name can mean another block in 1.20), else a 1.20 registry name.
     */
    public static BlockState getBlockFromName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        LegacyBlocks.LegacyBlock legacy = LegacyBlocks.byName(name);
        if (legacy != null) {
            return legacy.getDefaultState();
        }
        ResourceLocation rl = ResourceLocation.tryParse(name);
        if (rl == null) {
            return null;
        }
        return BuiltInRegistries.BLOCK.getOptional(rl).map(Block::defaultBlockState).orElse(null);
    }

    /** the name written to mcte.cfg: the 1.12 name when 1.12 had exactly this block (meta 0), else the 1.20 id */
    public static String getNameForBlock(BlockState state) {
        LegacyBlocks.LegacyBlock legacy = LegacyBlocks.blockOf(state);
        if (legacy != null && legacy.getDefaultState() == state && LegacyBlocks.byName(legacy.name) == legacy) {
            return "minecraft:" + legacy.name;
        }
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    /**
     * @param par1 コンフィグ一時ファイルのパス
     */
    public String saveWorldData(String par1) {
        if (this.terrainImagePath != null) {
            this.cfg.setProperty("Image", "terrain", this.terrainImagePath);
        }
        if (this.biomesImagePath != null) {
            this.cfg.setProperty("Image", "biomes", this.biomesImagePath);
        }
        this.cfg.setProperty("World", "minY", String.valueOf(this.minY));
        this.cfg.setProperty("World", "yScale", String.valueOf(this.yScale));
        this.cfg.setProperty("World", "seaLevel", String.valueOf(this.seaLevel));
        this.cfg.setProperty("Biome", "biome_color", getStringFromBiomeColorMap(this.biomeMap));
        this.cfg.setProperty("Block", "baseBlock", getNameForBlock(this.baseBlock));

        try {
            File file = new File(par1 == null ? "" : par1);
            if (!file.exists()) {
                file = File.createTempFile("mcte", ".cfg.tmp");
            }
            //this.prop.store(new FileOutputStream(file), null);
            this.cfg.save(file);
            return file.getAbsolutePath();
        } catch (IOException e) {
            e.printStackTrace();
        }

        return "";
    }

    public WorldGenerator getWorldGenerator() {
        return this.generator;
    }

    public class WorldGenerator {
        private BufferedImage terrain;
        private BufferedImage biomes;
        private boolean genTerrain;
        private boolean genBiomes;

        /**
         * null OK
         *
         * @param par1 Terrain
         * @param par2 Biomes
         */
        public WorldGenerator(File par1, File par2) {
            try {
                this.terrain = ImageIO.read(par1);
                // port: ImageIO.read returns null (no exception) for a file it cannot decode; 1.12 then hit an NPE on
                // the first getHeight. Treated as "no image" instead.
                this.genTerrain = this.terrain != null;
            } catch (IOException e) {
                this.genTerrain = false;
            } catch (IllegalArgumentException e) {
                this.genTerrain = false;
            }

            try {
                this.biomes = ImageIO.read(par2);
                this.genBiomes = this.biomes != null;
            } catch (IOException e) {
                this.genBiomes = false;
            } catch (IllegalArgumentException e) {
                this.genBiomes = false;
            }
        }

        public boolean hasTerrainData() {
            return this.genTerrain;
        }

        public boolean hasBiomesData() {
            return this.genBiomes;
        }

        public int getHeight(int x, int z) {
            int height = this.getColor(this.terrain, x, z, 0xff);
            height = (int) ((float) height * WorldData.this.yScale) + WorldData.this.minY;
            if (height > 255) {
                return 255;
            }
            return height;
        }

        public LegacyBiome getBiome(int x, int z) {
            int color = this.getColor(this.biomes, x, z, 0xffffff);
            if (WorldData.this.biomeMap.containsKey(color)) {
                return WorldData.this.biomeMap.get(color);
            }
            return LegacyBiome.PLAINS;
        }

        protected int getColor(BufferedImage img, int x, int z, int mask) {
            int w0 = img.getWidth() >> 1;
            int h0 = img.getHeight() >> 1;
            x += w0;
            z += h0;
            if (x >= 0 && x < img.getWidth() && z >= 0 && z < img.getHeight()) {
                return img.getRGB(x, z) & mask;
            }
            return 0x000000;
        }
    }
}
