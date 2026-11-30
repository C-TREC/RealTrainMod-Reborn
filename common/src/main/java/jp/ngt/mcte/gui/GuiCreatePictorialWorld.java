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

package jp.ngt.mcte.gui;

import jp.ngt.mcte.MCTEKeyHandlerClient;
import jp.ngt.mcte.world.ChunkProviderPictorialCustom;
import tw.com.c_trec.rtmr.mcte.world.LegacyBiome;
import jp.ngt.mcte.world.WorldData;
import jp.ngt.ngtlib.gui.GuiScreenCustom;
import jp.ngt.ngtlib.gui.GuiSelect;
import jp.ngt.ngtlib.gui.GuiSelect.ISelector;
import jp.ngt.ngtlib.gui.GuiSelect.SlotElementItem;
import jp.ngt.ngtlib.gui.GuiSlotCustom;
import jp.ngt.ngtlib.gui.GuiSlotCustom.SlotElement;
import jp.ngt.ngtlib.io.FileType;
import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTImage;
import jp.ngt.ngtlib.io.NGTImage.Thumbnail;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TreeMap;

/**
 * "Customize" screen of the pictorial world type: terrain / biome image, base block, minY, yScale, sea level,
 * biome per color of the biome image (only listed for PNGs with alpha, as 1.12).
 * <p>
 * port: 1.12 kept the settings in {@code GuiCreateWorld.chunkProviderSettingsJson} (the path of a temporary
 * mcte.cfg, which became the world's generatorOptions); 1.20 keeps it in the overworld generator of the screen's
 * world settings ({@link ChunkProviderPictorialCustom} "options"), set the same way whenever this screen closes.
 * Kept from 1.12: every time this screen closes (also when it opens the block / biome list) the settings are saved
 * and re-read on return, so a block / biome picked from a list is lost (the list changes the object that is then
 * replaced by the re-read file); 1.7.10 behaves the same. Biomes are 1.20 biomes (names = 1.20 translations; the
 * 1.12 name is written to mcte.cfg when 1.12 had that biome... only for entries loaded from an old file).
 */
@Environment(EnvType.CLIENT)
public class GuiCreatePictorialWorld extends GuiScreenCustom {
    /** the editor of the pictorial preset (WorldCreationUiStateMixin) */
    public static final PresetEditor EDITOR = (createWorldScreen, context) -> new GuiCreatePictorialWorld(createWorldScreen);

    protected static Map<String, ItemStack> biomeIconMap = new TreeMap<String, ItemStack>();

    private final CreateWorldScreen createWorldGui;
    private WorldData worldData;
    private Thumbnail[] thumbnail = new Thumbnail[2];
    private String[] imgName = {"", ""};
    private GuiButton[] selectButtons = new GuiButton[3];
    private tw.com.c_trec.rtmr.compat.gui.GuiTextField minYTF;
    private tw.com.c_trec.rtmr.compat.gui.GuiTextField yScaleTF;
    private tw.com.c_trec.rtmr.compat.gui.GuiTextField seaLevelTF;
    private GuiSlotCustom slotCustom;
    private SlotElement[] slotElements = new SlotElement[0];

    private boolean canceled = false;

    public GuiCreatePictorialWorld(CreateWorldScreen par1) {
        this.createWorldGui = par1;
    }

    // ------------------------------------------------------------------ port: GuiCreateWorld.chunkProviderSettingsJson

    private ChunkProviderPictorialCustom currentGenerator() {
        ChunkGenerator g = this.createWorldGui.getUiState().getSettings().selectedDimensions().overworld();
        return g instanceof ChunkProviderPictorialCustom p ? p : null;
    }

    private String getSettingsPath() {
        ChunkProviderPictorialCustom p = this.currentGenerator();
        return p != null ? p.options() : "";
    }

    private void setSettingsPath(String path) {
        ChunkProviderPictorialCustom cur = this.currentGenerator();
        String layout = cur != null ? cur.layout() : ChunkProviderPictorialCustom.LAYOUT_1710; // new worlds: 1.7.10 (user decision 2026-11-13)
        this.createWorldGui.getUiState().updateDimensions((frozen, dims) -> dims.replaceOverworldGenerator(frozen,
                new ChunkProviderPictorialCustom(frozen.lookupOrThrow(Registries.BIOME), frozen.lookupOrThrow(Registries.NOISE),
                        frozen.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD),
                        path, layout)));
    }

    private Registry<Biome> biomeRegistry() {
        return this.createWorldGui.getUiState().getSettings().worldgenLoadContext().registryOrThrow(Registries.BIOME);
    }

    // ------------------------------------------------------------------ 1.12

    @Override
    public void initGui() {
        super.initGui();

        Registry<Biome> biomes = this.biomeRegistry();
        this.worldData = new WorldData(this.getSettingsPath(), key -> biomes.getOptional(key).map(Biome::getBaseTemperature).orElse(null));
        int i0 = ((this.height - 30) / this.thumbnail.length) + 80;

        this.buttonList.clear();
        this.buttonList.add(new GuiButton(0, this.width / 2 - 155, this.height - 28, 150, 20, I18n.get("gui.done")));
        this.buttonList.add(new GuiButton(1, this.width / 2 + 5, this.height - 28, 150, 20, I18n.get("gui.cancel")));

        this.selectButtons[0] = new GuiButton(10, i0, 0, 40, 20, I18n.get("gui.mcte.select"));
        this.buttonList.add(this.selectButtons[0]);
        this.selectButtons[1] = new GuiButton(11, i0, 20, 40, 20, I18n.get("gui.mcte.select"));
        this.buttonList.add(this.selectButtons[1]);
        this.selectButtons[2] = new GuiButton(12, i0, 40, 40, 20, I18n.get("gui.mcte.select"));
        this.buttonList.add(this.selectButtons[2]);

        this.textFields.clear();
        this.minYTF = this.setTextField(i0, 60, 40, 20, String.valueOf(this.worldData.minY));
        this.yScaleTF = this.setTextField(i0, 80, 40, 20, String.valueOf(this.worldData.yScale));
        this.seaLevelTF = this.setTextField(i0, 100, 40, 20, String.valueOf(this.worldData.seaLevel));
        this.currentTextField = this.minYTF;

        this.slotList.clear();
        int i1 = this.width - 55 - i0;
        this.slotCustom = new GuiSlotCustom(this, 0, this.height - 30, i0 + 45, this.width - 10, i1, 24, this.slotElements);
        this.slotList.add(this.slotCustom);

        if (this.worldData.terrainImagePath != null) {
            this.setImageFile(0, new File(this.worldData.terrainImagePath));
        }
        if (this.worldData.biomesImagePath != null) {
            this.setImageFile(1, new File(this.worldData.biomesImagePath));
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();

        if (this.canceled) {
            String path = this.getSettingsPath();
            if (path != null && !path.isEmpty()) {
                File file = new File(path);
                if (file.exists()) {
                    file.delete();
                }
            }
            this.setSettingsPath("");
        } else {
            this.writeTextFieldsToWorldData();
            this.setSettingsPath(this.worldData.saveWorldData(this.getSettingsPath()));
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.setScreen(this.createWorldGui);
        } else if (button.id == 1) {
            this.canceled = true;
            this.mc.setScreen(this.createWorldGui);
        } else if (button.id == 10) {
            this.selectImageFile(0);
        } else if (button.id == 11) {
            this.selectImageFile(1);
        } else if (button.id == 12) {
            this.selectBlock();
        }

        super.actionPerformed(button);
    }

    @Override
    protected void keyTyped(char par1, int par2) {
        if (par2 == 1 || par2 == legacyKeyCode(this.mc.options.keyInventory) || par2 == legacyKeyCode(MCTEKeyHandlerClient.keyEditMenu))//1:Esc
        {
            // port: 1.12 called mc.player.closeScreen() here; there is no player on the create-world screen, so 1.12
            // crashed (NPE). Returns to the create-world screen like "Done" instead.
            this.mc.setScreen(this.createWorldGui);
            return;
        }

        if ((par2 >= 2 && par2 <= 11) || (par2 >= 200 && par2 <= 205) || par2 == 12 || par2 == 14 || par2 == 211)//14:Back, 211:Del
        {
            this.currentTextField.textboxKeyTyped(par1, par2);
        }

        if (par2 == 28) {
            this.writeTextFieldsToWorldData();
        }
    }

    /** port: the LWJGL2 key code of a key binding (1.12 KeyBinding#getKeyCode) */
    private static int legacyKeyCode(net.minecraft.client.KeyMapping key) {
        return tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard.fromGlfw(tw.com.c_trec.rtmr.platform.client.RtmClientPlatform.getBoundKeyOf(key).getValue());
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        int i0 = (this.height - 30) / this.thumbnail.length;

        this.drawDefaultBackground();
        super.drawScreen(par1, par2, par3);

        this.drawString(this.fontRenderer, I18n.get("gui.mcte.terrainImage"), i0 + 5, 5, 0xffffff);
        this.drawString(this.fontRenderer, I18n.get("gui.mcte.biomesImage"), i0 + 5, 25, 0xffffff);
        this.drawString(this.fontRenderer, I18n.get("gui.mcte.baseBlock"), i0 + 5, 45, 0xffffff);

        this.drawString(this.fontRenderer, I18n.get("gui.mcte.minY"), i0 + 5, 65, 0xffffff);
        this.drawString(this.fontRenderer, I18n.get("gui.mcte.yScale"), i0 + 5, 85, 0xffffff);
        this.drawString(this.fontRenderer, I18n.get("gui.mcte.seaLevel"), i0 + 5, 105, 0xffffff);

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        for (int i = 0; i < this.thumbnail.length; ++i) {
            if (this.thumbnail[i] != null) {
                float d1 = (float) (i0 * i);
                this.thumbnail[i].bindTexture();
                NGTTessellator tessellator = NGTTessellator.instance;
                tessellator.startDrawingQuads();
                tessellator.addVertexWithUV((float) i0, (float) i0 + d1, (float) this.zLevel, 1.0F, 1.0F);
                tessellator.addVertexWithUV((float) i0, 0.0F + d1, (float) this.zLevel, 1.0F, 0.0F);
                tessellator.addVertexWithUV(0.0F, 0.0F + d1, (float) this.zLevel, 0.0F, 0.0F);
                tessellator.addVertexWithUV(0.0F, (float) i0 + d1, (float) this.zLevel, 0.0F, 1.0F);
                tessellator.draw();
            }
        }
    }

    /**
     * 1.12: every registered block with an item, its meta-0 stack, without a tile entity.
     * port: 1.20 blocks (one item per state already).
     */
    private void selectBlock() {
        List<ItemStack> list1 = new ArrayList<ItemStack>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Item item = block.asItem();
            if (item == null || item == Items.AIR || block instanceof EntityBlock) {
                continue;
            }
            list1.add(new ItemStack(item));
        }

        ISelector selector = new ISelector() {
            @Override
            public void select(Object par1) {
                GuiCreatePictorialWorld.this.worldData.baseBlock = ((Block) par1).defaultBlockState();
            }
        };

        SlotElementItem[] slots = new SlotElementItem[list1.size()];
        for (int i = 0; i < slots.length; ++i) {
            ItemStack stack = list1.get(i);
            Block block = Block.byItem(stack.getItem());
            String s = stack.getHoverName().getString();
            slots[i] = new SlotElementItem<Block>(selector, block, s, stack);
        }

        this.mc.setScreen(new GuiSelect(this, slots));
    }

    private void selectImageFile(int par1) {
        File file = NGTFileLoader.selectFile(FileType.PNG);
        if (file == null) {
            //this.prop.setProperty(par1, "");
        } else {
            this.setImageFile(par1, file);
        }
    }

    private void setImageFile(int index, File file) {
        if (this.imgName[index].equals(file.getAbsolutePath()))//同じファイルを選択した場合
        {
            return;
        }

        try {
            BufferedImage image = ImageIO.read(file);
            if (image == null) {
                return; // port: ImageIO cannot decode it (1.12: NPE in the Thumbnail)
            }
            if (this.thumbnail[index] != null) {
                this.thumbnail[index].deleteTexture();
            }

            this.thumbnail[index] = new Thumbnail(image, 256, 256);
            this.imgName[index] = file.getAbsolutePath();
            if (index == 1) {
                this.setBiomeButtons(image);
            }

            switch (index) {
                case 0:
                    this.worldData.terrainImagePath = file.getAbsolutePath();
                    break;
                case 1:
                    this.worldData.biomesImagePath = file.getAbsolutePath();
                    break;
            }
        } catch (IOException e) {
        }
    }

    private void setBiomeButtons(BufferedImage image) {
        if (image.getType() != BufferedImage.TYPE_4BYTE_ABGR) {
            if (this.slotCustom != null) {
                this.slotList.remove(this.slotCustom);
                this.slotElements = new SlotElement[0];
            }
            return;
        }

        Map<Integer, LegacyBiome> map = new TreeMap<Integer, LegacyBiome>();
        int[] ia = new int[4];//{RGBA}
        for (int i = 0; i < image.getWidth(); ++i) {
            for (int j = 0; j < image.getHeight(); ++j) {
                image.getRaster().getPixel(i, j, ia);
                int color = NGTImage.getIntFromARGB(ia[3], ia[0], ia[1], ia[2]) & 0xffffff;
                if (!map.containsKey(color)) {
                    LegacyBiome b0 = LegacyBiome.PLAINS;
                    if (this.worldData.biomeMap.containsKey(color)) {
                        b0 = this.worldData.biomeMap.get(color);
                    }
                    map.put(color, b0);
                }
            }
        }

        int i = 0;
        SlotBiomeColor[] sb = new SlotBiomeColor[map.size()];
        Set<Entry<Integer, LegacyBiome>> set = map.entrySet();
        for (Entry<Integer, LegacyBiome> entry : set) {
            sb[i] = new SlotBiomeColor(this, entry.getKey(), entry.getValue());
            ++i;
        }

        this.slotCustom.setElements(sb);
        this.slotElements = sb;
    }

    private void writeTextFieldsToWorldData() {
        this.worldData.minY = NGTMath.getIntFromString(this.minYTF.getText(), 0, 255, 0);
        this.minYTF.setText(String.valueOf(this.worldData.minY));
        this.worldData.yScale = NGTMath.getFloatFromString(this.yScaleTF.getText(), 0.00390625F, 256.0F, 1.0F);
        this.yScaleTF.setText(String.valueOf(this.worldData.yScale));
        this.worldData.seaLevel = NGTMath.getIntFromString(this.seaLevelTF.getText(), 0, 255, 64);
        this.seaLevelTF.setText(String.valueOf(this.worldData.seaLevel));
    }

    /** port: 1.12 Biome#getBiomeName: the 1.12 name of biomes read from an old file, else the 1.20 biome name */
    static String biomeName(LegacyBiome biome) {
        if (biome.cfgName.indexOf(':') < 0) {
            return biome.cfgName;
        }
        return Component.translatable(biome.key.location().toLanguageKey("biome")).getString();
    }

    @Environment(EnvType.CLIENT)
    public class SlotBiomeColor extends SlotElement implements ISelector {
        public final int color;
        public LegacyBiome biome;

        public SlotBiomeColor(GuiCreatePictorialWorld par1, int par2, LegacyBiome par3) {
            this.color = par2;
            this.biome = par3;
        }

        @Override
        public void draw(Minecraft par1, int par2, int par3, float par4) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            this.drawModalRect(par2 + 1, par3 + 1, 18, 18, par4, this.color);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GuiCreatePictorialWorld.this.fontRenderer.drawString(biomeName(this.biome), par2 + 23, par3 + 6, 0xffffff);
        }

        protected void drawModalRect(int par1, int par2, int par3, int par4, float par5, int color) {
            NGTTessellator tessellator = NGTTessellator.instance;
            tessellator.startDrawingQuads();
            tessellator.setColorOpaque_I(color);
            tessellator.addVertex((float) (par1 + 0), (float) (par2 + par4), (float) par5);
            tessellator.addVertex((float) (par1 + par3), (float) (par2 + par4), (float) par5);
            tessellator.addVertex((float) (par1 + par3), (float) (par2 + 0), (float) par5);
            tessellator.addVertex((float) (par1 + 0), (float) (par2 + 0), (float) par5);
            tessellator.draw();
        }

        @Override
        public void onClicked(int par1, boolean par2) {
            if (par2) {
                List<Holder.Reference<Biome>> list = new ArrayList<>();
                GuiCreatePictorialWorld.this.biomeRegistry().holders().forEach(list::add);

                SlotElementItem[] slots = new SlotElementItem[list.size()];
                for (int i = 0; i < slots.length; ++i) {
                    ResourceKey<Biome> key = list.get(i).key();
                    LegacyBiome b0 = LegacyBiome.forModern(key, list.get(i).value().getBaseTemperature());
                    String biomeName = biomeName(b0);
                    String legacyName = LegacyBiome.legacyNameOf(key);
                    if (legacyName != null && biomeIconMap.containsKey(legacyName)) {
                        ItemStack stack = biomeIconMap.get(legacyName);
                        slots[i] = new SlotElementItem<LegacyBiome>(this, b0, biomeName, stack);
                    } else {
                        slots[i] = new SlotElementItem<LegacyBiome>(this, b0, biomeName, new ItemStack(b0.topBlock.getBlock()));
                    }
                }

                GuiCreatePictorialWorld.this.mc.setScreen(new GuiSelect(GuiCreatePictorialWorld.this, slots));
            }
        }

        @Override
        public void select(Object par1) {
            this.biome = (LegacyBiome) par1;
            GuiCreatePictorialWorld.this.worldData.biomeMap.put(this.color, this.biome);
        }
    }

    private static void icon(String legacyName, Block block) {
        biomeIconMap.put(legacyName, new ItemStack(block));
    }

    static {
        // 1.12 icons (block + meta -> the flattened block)
        icon("Ocean", Blocks.WATER);
        icon("Extreme Hills", Blocks.STONE);
        icon("Forest", Blocks.OAK_LEAVES);
        icon("Taiga", Blocks.SPRUCE_LEAVES);
        icon("Swampland", Blocks.LILY_PAD);
        icon("River", Blocks.WATER);
        icon("Hell", Blocks.NETHERRACK);
        icon("The End", Blocks.END_STONE);
        icon("FrozenOcean", Blocks.ICE);
        icon("FrozenRiver", Blocks.ICE);
        icon("Beach", Blocks.SAND);
        icon("ForestHills", Blocks.OAK_LEAVES);
        icon("TaigaHills", Blocks.SPRUCE_LEAVES);
        icon("Extreme Hills Edge", Blocks.STONE);
        icon("Jungle", Blocks.JUNGLE_LEAVES);
        icon("JungleHills", Blocks.JUNGLE_LEAVES);
        icon("JungleEdge", Blocks.JUNGLE_LEAVES);
        icon("Deep Ocean", Blocks.WATER);
        icon("Stone Beach", Blocks.STONE);
        icon("Cold Beach", Blocks.ICE);
        icon("Birch Forest", Blocks.BIRCH_LEAVES);
        icon("Birch Forest Hills", Blocks.BIRCH_LEAVES);
        icon("Roofed Forest", Blocks.OAK_LEAVES);
        icon("Cold Taiga", Blocks.SNOW_BLOCK);
        icon("Cold Taiga Hills", Blocks.SNOW_BLOCK);
        icon("Taiga M", Blocks.SPRUCE_LEAVES);
        icon("Cold Taiga M", Blocks.SPRUCE_LEAVES);
        icon("Mesa", Blocks.TERRACOTTA);
        icon("Mesa Plateau", Blocks.TERRACOTTA);
        icon("Mesa Plateau F", Blocks.TERRACOTTA);
    }
}
