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
package tw.com.c_trec.rtmr.mcte.gui;

import jp.ngt.mcte.gui.GuiEditor;
import jp.ngt.mcte.gui.GuiGenerator;
import jp.ngt.mcte.gui.GuiItemMiniature;
import jp.ngt.mcte.gui.GuiPainter;
import jp.ngt.mcte.gui.MCTEGuiHandler;

import jp.ngt.mcte.MCTE;
import jp.ngt.mcte.editor.EntityEditor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** 1.12 MCTEGuiHandler#getClientGuiElement */
@Environment(EnvType.CLIENT)
public final class MCTEGuiHandlerClient {
    private MCTEGuiHandlerClient() {
    }

    public static void init() {
    }

    public static Object getClientGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        if (ID == MCTE.guiIdEditor) {
            Entity entity = world.getEntity(x);
            if (entity != null && entity instanceof EntityEditor) {
                return new GuiEditor((EntityEditor) entity);
            }
        } else if (ID == MCTE.guiIdGenerator) {
            return new GuiGenerator(world, x, y, z);
        } else if (ID == MCTE.guiIdPainter) {
            return new GuiPainter(player);
        } else if (ID == MCTE.guiIdItemMiniature) {
            return new GuiItemMiniature(player);
        }
        return null;
    }
}
