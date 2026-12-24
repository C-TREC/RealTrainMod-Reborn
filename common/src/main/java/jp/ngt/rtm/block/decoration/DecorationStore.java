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

package jp.ngt.rtm.block.decoration;

import tw.com.c_trec.rtmr.block.decoration.DecorationTextures;

import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTJson;
import jp.ngt.ngtlib.io.NGTText;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.network.PacketNotice;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.Map.Entry;

public final class DecorationStore {
    public static final DecorationStore INSTANCE = new DecorationStore();

    public static final String PACKET_PREFIX = "decoration:";
    public static final String FILE_SUFFIX = ".json";
    public static final String SAVE_DIR = "ngt/rtm/decoration";
    /**
     * every model is a file in the save and goes to every player at each login, so players may add at most this many
     * (changing an existing one is always allowed), and one player at most one model per {@link #PLAYER_INTERVAL_MS}.
     */
    public static final int MAX_MODELS = 1024;
    public static final long PLAYER_INTERVAL_MS = 1000L;
    private final Map<UUID, Long> lastFromPlayer = new HashMap<>();

    /**
     * textures that are in the RTM jar (1.12 found them by scanning the mods folder, which contained the jar)
     */
    private static final String[] BUILTIN_ICONS = {
            "hoge:blocks/deco_test", "hoge:blocks/deco_test2",
            "minecraft:decoration/deco_platform_side", "minecraft:decoration/deco_platform_top"};

    /**
     * 全Blockテクスチャ+RTM追加テクスチャ
     */
    private final List<ResourceLocation> icons = new ArrayList<>();
    /**
     * RTM追加テクスチャ(TexMap登録用)
     */
    private final List<ResourceLocation> unregisteredIcons = new ArrayList<>();

    private final Map<String, DecorationModel> modelMap = new HashMap<>();
    private final Map<String, DecorationModel> serverModelMap = new HashMap<>();

    private boolean needReloadTexture;

    private DecorationStore() {
    }

    @Environment(EnvType.CLIENT)
    public void registerModelOnClient(DecorationModel model) {
        String json = model.toJson();
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, PACKET_PREFIX + json));
    }

    @Environment(EnvType.CLIENT)
    public void setModel(String json) {
        try {
            DecorationModel model = DecorationModel.fromJson(json);
            this.modelMap.put(model.name, model);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    //GUIのパケットから
    public void registerModel(String json, Level world) {
        try {
            DecorationModel model = DecorationModel.fromJson(json);
            // the name becomes <save>/ngt/rtm/decoration/<name>.json; a forged "../../x" wrote a .json file anywhere
            // the server can write. Names the GUI makes are unaffected.
            if (!isSafeName(model == null ? null : model.name)) {
                jp.ngt.ngtlib.io.NGTLog.debug("[RTM] Ignored a decoration model with an unsafe name: %s", model == null ? null : model.name);
                return;
            }
            if (!this.serverModelMap.containsKey(model.name) && this.serverModelMap.size() >= MAX_MODELS) {
                jp.ngt.ngtlib.io.NGTLog.debug("[RTM] Ignored a new decoration model: there are already %d", MAX_MODELS);
                return;
            }
            this.registerModel(model, world);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** server thread: whether a model from this player is taken now ({@link #PLAYER_INTERVAL_MS}); counts it if so */
    public boolean takeFrom(UUID player, long nowMs) {
        Long last = this.lastFromPlayer.get(player);
        if (last != null && nowMs - last < PLAYER_INTERVAL_MS) {
            return false;
        }
        this.lastFromPlayer.put(player, nowMs);
        return true;
    }

    /** a model name usable as a file name in the save folder */
    public static boolean isSafeName(String name) {
        if (name == null || name.isEmpty() || name.length() > 128 || name.contains("..")) {
            return false;
        }
        for (int i = 0; i < name.length(); ++i) {
            char c = name.charAt(i);
            if (c == '/' || c == '\\' || c == ':' || c < 0x20) {
                return false;
            }
        }
        return true;
    }

    public void registerModel(DecorationModel model, Level world) {
        this.saveModel(model, world);
        this.announceModel(model);
    }

    /** the model to the server's list and to every client */
    private void announceModel(DecorationModel model) {
        this.serverModelMap.put(model.name, model);
        RTMCore.NETWORK_WRAPPER.sendToAll(new PacketNotice(PacketNotice.Side_CLIENT, PACKET_PREFIX + NGTJson.getJsonFromObject(model)));
    }

    public void saveModel(DecorationModel model, Level world) {
        File saveFolder = this.getSaveFolder(world);
        NGTJson.writeToJson(NGTJson.getJsonFromObject(model), new File(saveFolder, model.name + FILE_SUFFIX));
    }

    /** 1.12 RTMEventHandler#onPlayerLoggedIn: every login re-sends all saved models to all players */
    public void loadModels(Level world) {
        File saveFolder = this.getSaveFolder(world);
        String[] files = saveFolder.list();
        for (String fileName : files) {
            File file = new File(saveFolder, fileName);
            if (file.getName().endsWith(FILE_SUFFIX)) {
                try {
                    DecorationModel model = NGTJson.getObjectFromJson(NGTText.readText(file, false, ""), DecorationModel.class);
                    this.announceModel(model);
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    /** 1.12 world.getSaveHandler().getWorldDirectory(): the save folder (the same for every dimension) */
    public File getSaveFolder(Level world) {
        File worldFolder = ((ServerLevel) world).getServer().getWorldPath(LevelResource.ROOT).toFile();
        File saveFolder = new File(worldFolder, SAVE_DIR);
        if (!saveFolder.exists()) {
            saveFolder.mkdirs();
        }
        return saveFolder;
    }

    public DecorationModel getModel(String name) {
        return this.modelMap.containsKey(name) ? this.modelMap.get(name) : DecorationModel.DEFAULT_MODEL;
    }

    public List<DecorationModel> getModels() {
        List<DecorationModel> list = new ArrayList<>();
        for (Entry<String, DecorationModel> entry : this.modelMap.entrySet()) {
            list.add(entry.getValue());
        }

        list.sort(new Comparator<DecorationModel>() {
            @Override
            public int compare(DecorationModel o1, DecorationModel o2) {
                return o1.name.compareTo(o2.name);
            }
        });
        return list;
    }

    /// //////////////////////////////////////////////////////////////////////

    /**
     * 1.12 TextureStitchEvent.Pre (ModelLoader.setupModelRegistry()参考): the "deco*.png" textures go into the block
     * atlas. Here: called while the block atlas source list is loaded ({@code SpriteSourceListMixin}); returns the
     * 1.12 icon names (namespace:path without "textures/" and ".png").
     */
    public synchronized List<ResourceLocation> onTextureStitch() {
        this.loadTexture();
        return new ArrayList<>(this.unregisteredIcons);
    }

    private void loadTexture() {
        this.icons.clear();
        this.unregisteredIcons.clear();
        this.needReloadTexture = true;

        for (String s : BUILTIN_ICONS) {
            this.unregisteredIcons.add(new ResourceLocation(s));
        }

        List<File> fileList = NGTFileLoader.findFile((file) -> {
            return file.getName().startsWith("deco") && file.getName().endsWith(".png");
        });
        for (File file : fileList) {
            String s = file.getAbsolutePath().replace('\\', '/');
            if (!s.contains("assets/")) {
                continue;// 1.12 ArrayIndexOutOfBoundsException (texture stitching crashed)
            }
            s = s.split("assets/")[1];//assets以上削除
            s = s.replaceAll("/textures/", ":");
            s = s.replaceAll(".png", "");
            ResourceLocation rl = ResourceLocation.tryParse(s);
            if (rl != null && !this.unregisteredIcons.contains(rl)) {
                this.unregisteredIcons.add(rl);
            }
        }
        this.icons.addAll(this.unregisteredIcons);
    }

    /**
     * loadTextureでは読み込めないので別処理: every sprite of the block atlas.
     * 1.20 sprite names "block/x" are listed in the 1.12 form "blocks/x" (the form the models store,
     * {@link jp.ngt.ngtlib.util.NGTUtilClient#getIcon} maps it back).
     */
    @Environment(EnvType.CLIENT)
    private void loadMCIcons() {
        if (this.needReloadTexture) {
            Set<ResourceLocation> names = DecorationTextures.getBlockAtlasSprites();
            for (ResourceLocation rl : names) {
                String path = rl.getPath().startsWith("block/") ? "blocks/" + rl.getPath().substring(6) : rl.getPath();
                ResourceLocation legacy = new ResourceLocation(rl.getNamespace(), path);
                if (!this.icons.contains(legacy)) {
                    this.icons.add(legacy);
                }
            }

            this.icons.sort(new Comparator<ResourceLocation>() {
                @Override
                public int compare(ResourceLocation o1, ResourceLocation o2) {
                    return o1.toString().compareTo(o2.toString());
                }
            });
            this.needReloadTexture = false;
        }
    }

    @Environment(EnvType.CLIENT)
    public List<ResourceLocation> getAllIcon() {
        this.loadMCIcons();
        return this.icons;
    }
}
