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

package jp.apple.appleextended.proxy;

import jp.apple.appleextended.config.AppleConfigButtonHandler;
import jp.apple.appleextended.highlight.BlockHighlightHandler;
import jp.apple.appleextended.highlight.HighlightEntry;
import jp.apple.appleextended.highlight.HighlightItemChecker;
import jp.apple.appleextended.highlight.HighlightRegistry;
import jp.apple.appleextended.render.item.ClientIconSetup;
import jp.apple.appleextended.train.PlayerCameraTrain;
import jp.apple.appleextended.train.render.TrainFrontLightRenderer;
import jp.ngt.mcte.block.BlockMiniature;
import jp.ngt.rtm.block.BlockCrossingGate;
import jp.ngt.rtm.block.BlockLight;
import jp.ngt.rtm.electric.BlockConnector;
import jp.ngt.rtm.electric.BlockInsulator;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * 1.12 client proxy (preInit): event handlers, key bindings, block highlights.
 * port: a "client" entrypoint of the rtm mod (after RTMClient). The Forge event subscribers register Fabric callbacks
 * or are called from mixins (rtm.ae.mixins.json): SoundBlocker by SoundEnginePlayMixin, PlayerCameraCant by
 * GameRendererCameraMixin. ReloadGuiHandler (title screen pack reload button) belongs to the pack reloader port.
 * IProxy / ServerProxy (empty init hooks) are not needed on Fabric.
 */
@Environment(EnvType.CLIENT)
public class ClientProxy implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        this.preInit();
    }

    public void preInit() {
        BlockHighlightHandler.register();
        PlayerCameraTrain.register();
        TrainFrontLightRenderer.register(); // also LIGHT_KEY / BEAM_KEY
        AppleConfigButtonHandler.register();
        // 1.12: in the ItemWithModel constructor
        ClientIconSetup.applyAll();
        // dev-only: -PrtmAetest
        if (Boolean.getBoolean("rtm.aetest")) {
            jp.ngt.rtm.client.AppleExtendedSelfTest.register();
        }

        HighlightRegistry.register( //試しにやってみたけど別に需要ないなと後から気づいたコネクター
                HighlightEntry.builder()
                        .item(stack -> HighlightItemChecker.isConnectorItem(stack))
                        .block(block -> block instanceof BlockConnector)
                        .color(0.0F, 1.0F, 0.0F)
                        .build()
        );
        HighlightRegistry.register(
                HighlightEntry.builder()
                        .item(stack -> HighlightItemChecker.isInsulatorItem(stack) || HighlightItemChecker.isWireItem(stack))
                        .block(block -> block instanceof BlockInsulator)
                        .color(0.0F, 1.0F, 0.0F)
                        .build()
        );
        HighlightRegistry.register(
                HighlightEntry.builder()
                        .item(stack -> HighlightItemChecker.isCrossingItem(stack))
                        .block(block -> block instanceof BlockCrossingGate)
                        .color(1.0F, 1.0F, 0.0F)  // 黄
                        .build()
        );
        HighlightRegistry.register(
                HighlightEntry.builder()
                        .item(stack -> HighlightItemChecker.isLightItem(stack))
                        .block(block -> block instanceof BlockLight)
                        .color(1.0F, 0.8F, 0.0F)  // オレンジ
                        .build()
        );
        HighlightRegistry.register(
                HighlightEntry.builder()
                        .item(stack -> HighlightItemChecker.isMiniatureItem(stack))
                        .block(block -> block instanceof BlockMiniature)
                        .color(0.5F, 0.0F, 1.0F)  // 紫
                        .build()
        );
        HighlightRegistry.register(
                HighlightEntry.builder()
                        .item(stack -> HighlightItemChecker.isItemBlockTrainModel(stack))
                        .block(block -> block instanceof jp.apple.appleextended.block.BlockTrainModel)
                        .color(0.0F, 0.8F, 1.0F) //みずいろ
                        .build()
        );
    }
}
