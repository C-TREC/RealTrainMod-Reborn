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

package jp.ngt.mcte;

import jp.ngt.mcte.block.RenderMiniature;
import jp.ngt.mcte.editor.RenderEditor;
import jp.ngt.mcte.editor.filter.FilterManager;
import jp.ngt.mcte.item.RenderItemMiniature;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.registry.client.level.entity.EntityRendererRegistry;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/**
 * port: item / block models are the generated assets/mcte json files (1.12 ModelLoader.setCustomModelResourceLocation
 * names: editor, generator, painter, item_miniature, port_in, port_out, minesweeper_&lt;type&gt;).
 * 1.12 MCTE.metadata for the version check: no mcmod.info entry, so the @Mod name / version and empty urls.
 */
@Environment(EnvType.CLIENT)
public class ClientProxy extends CommonProxy {
    @Override
    public void preInit() {
        jp.ngt.ngtlib.util.VersionChecker.addToCheckList(new jp.ngt.ngtlib.util.PackInfo("MCTerrainEditor", "", "", MCTE.VERSION));

        EntityRendererRegistry.register(() -> MCTE.EDITOR, RenderEditor::new);
        dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(MCTE.TE_MINIATURE, ctx -> RenderMiniature.INSTANCE);

        // 1.12 NGTUtilClient.registerBuildinModel(MCTE.miniature, true): the block item has no model (builtin/entity)

        MCTEKeyHandlerClient.init();
    }

    @Override
    public void init() {
        MCTEKeyHandlerClient.register();
        RenderItemMiniature.INSTANCE.register();
        FilterManager.INSTANCE.loadFilters();//preInitではdevPathが設定できてないため
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("mctetest", Boolean.getBoolean("rtm.mctetest"), tw.com.c_trec.rtmr.mcte.client.MCTESelfTest.class, tw.com.c_trec.rtmr.mcte.client.MCTESelfTest::register);
        tw.com.c_trec.rtmr.devtest.SelfTestChain.add("mcteworldgui", !System.getProperty("mcte.worldguitest", "").isEmpty(), tw.com.c_trec.rtmr.mcte.client.MCTEWorldGuiSelfTest.class, tw.com.c_trec.rtmr.mcte.client.MCTEWorldGuiSelfTest::register);
    }

    @Override
    public void clearMiniatureTextures() {
        RenderMiniature.INSTANCE.clear();
    }
}
