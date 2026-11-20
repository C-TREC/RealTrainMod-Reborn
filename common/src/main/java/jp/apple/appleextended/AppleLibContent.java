/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended;

import jp.apple.appleextended.arse.core.ARSE;
import jp.apple.appleextended.artpe.ARTPECore;
import jp.apple.appleextended.block.BlockTrainModel;
import jp.apple.appleextended.item.ItemBlockTrainModel;
import jp.apple.appleextended.tileentity.TileEntityTrainModel;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.registry.CreativeTabRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The registry part of 1.12 {@code AppleLib} (modid "appleextended"): the creative tab {@code applelib_tab}, the train
 * model block ({@code AppleLib.RegistryEvents}), and the preInit of the two small AppleExtended mods that were separate
 * {@code @Mod}s in 1.12: ARSE (modid "arse") and ARTPE (modid "artpe"). Registry names, tile entity ids and network
 * channels keep their 1.12 namespaces (appleextended:, arse:, artpe:) so 1.12 saves and items map unchanged.
 * <p>
 * port: AppleLib's other preInit work (config, logger, block log, ReplaySyncManager, TrainTickHandler, proxy) is not
 * in this class (AppleExtended config / train / proxy port).
 */
public final class AppleLibContent {
    public static final String MODID = "appleextended";

    /** 1.12 AppleLib.tabAppleLib ("applelib_tab", icon: the ARTPE train placer block) */
    public static final CreativeModeTab tabAppleLib = createTab();

    /** 1.12 AppleLib.RegistryEvents.BLOCK_TRAIN_MODEL / ITEM_TRAIN_MODEL */
    public static BlockTrainModel BLOCK_TRAIN_MODEL;
    public static Item ITEM_TRAIN_MODEL;

    private static boolean initialized;

    private AppleLibContent() {
    }

    private static CreativeModeTab createTab() {
        CreativeModeTab[] self = new CreativeModeTab[1];
        self[0] = CreativeTabRegistry.create(builder -> builder
                .title(Component.translatable("itemGroup.applelib_tab"))
                .icon(() -> new ItemStack(ARTPECore.trainPlacerBlock))
                .displayItems((params, output) -> output.acceptAll(NGTRegHandler.getTabContents(self[0]))));
        return self[0];
    }

    /** RTMCore.onInitialize, after RTMBlock / RTMItem (1.12: these mods' RegistryEvents and preInit) */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        jp.ngt.rtm.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB, new ResourceLocation(MODID, "applelib_tab"), tabAppleLib);

        // AppleLib.RegistryEvents: the block has no ItemBlock (the item is an ItemWithModel registered under the same
        // name), so 1.12 Item.getItemFromBlock(block) was AIR: the block drops nothing and has no pick-block item
        BLOCK_TRAIN_MODEL = jp.ngt.rtm.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.BLOCK, new ResourceLocation(MODID, "train_model_block"), new BlockTrainModel());
        ITEM_TRAIN_MODEL = NGTRegHandler.register(new ItemBlockTrainModel(BLOCK_TRAIN_MODEL), "train_model_block", "tile.train_model_block", tabAppleLib, MODID);
        NGTRegHandler.registerTileEntity(TileEntityTrainModel.class, TileEntityTrainModel::new, "tile_train_model", MODID, BLOCK_TRAIN_MODEL);

        ARSE.INSTANCE.preInit();
        ARTPECore.instance.preInit();
    }

    /** client part (1.12 AppleLib.RegistryEvents#onModelRegister, ARSE / ARTPE client preInit) */
    @Environment(EnvType.CLIENT)
    public static void initClient() {
        AppleLibContentClient.init();
    }
}
