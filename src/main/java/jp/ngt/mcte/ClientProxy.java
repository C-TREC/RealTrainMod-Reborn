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
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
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

        EntityRendererRegistry.register(MCTE.EDITOR, RenderEditor::new);
        BlockEntityRenderers.register(MCTE.TE_MINIATURE, ctx -> RenderMiniature.INSTANCE);

        // 1.12 NGTUtilClient.registerBuildinModel(MCTE.miniature, true): the block item has no model (builtin/entity)

        MCTEKeyHandlerClient.init();
    }

    @Override
    public void init() {
        MCTEKeyHandlerClient.register();
        RenderItemMiniature.INSTANCE.register();
        FilterManager.INSTANCE.loadFilters();//preInitではdevPathが設定できてないため
        if (Boolean.getBoolean("rtm.mctetest")) {
            jp.ngt.mcte.client.MCTESelfTest.register();
        }
        if (!System.getProperty("mcte.worldguitest", "").isEmpty()) {
            jp.ngt.mcte.client.MCTEWorldGuiSelfTest.register();
        }
    }

    @Override
    public void clearMiniatureTextures() {
        RenderMiniature.INSTANCE.clear();
    }
}
