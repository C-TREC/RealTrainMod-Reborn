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

package jp.apple.appleextended.artpe;

import jp.apple.appleextended.AppleLibContent;
import jp.apple.appleextended.artpe.block.BlockTrainPlacer;
import jp.apple.appleextended.artpe.item.ItemArtpeTrain;
import jp.apple.appleextended.artpe.tileentity.TileEntityTrainPlacer;
import jp.ngt.ngtlib.util.NGTRegHandler;

/**
 * 1.12 RegistryHandler (@EventBusSubscriber(modid = "artpe")). port: registerModels
 * (ModelLoader.setCustomModelResourceLocation) is gone: 1.20 reads assets/artpe/models/item/&lt;name&gt;.json.
 */
public class RegistryHandler {

    public static void registerBlocks() {
        // 1.12 registerBlocks + registerItems: new ItemBlock(trainPlacerBlock) (block tab: applelib_tab)
        ARTPECore.trainPlacerBlock = NGTRegHandler.register(new BlockTrainPlacer(), "trainplacerblock", "trainplacerblock",
                AppleLibContent.tabAppleLib, ARTPECore.MODID);
    }

    public static void registerItems() {
        // 1.12: no creative tab
        ARTPECore.itemArtpeTrain = NGTRegHandler.register(new ItemArtpeTrain(), "artpe_train", "artpe_train", null, ARTPECore.MODID);
    }

    public static void registerTileEntities() {
        NGTRegHandler.registerTileEntity(TileEntityTrainPlacer.class, TileEntityTrainPlacer::new, "tile_train_placer",
                ARTPECore.MODID, ARTPECore.trainPlacerBlock);
    }
}
