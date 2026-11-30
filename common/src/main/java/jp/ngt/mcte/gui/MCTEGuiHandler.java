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

import tw.com.c_trec.rtmr.mcte.gui.MCTEGuiHandlerClient;

import jp.ngt.mcte.MCTE;
import jp.ngt.mcte.editor.EntityEditor;
import tw.com.c_trec.rtmr.compat.gui.IGuiHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 1.12 MCTEGuiHandler. port: the client elements are created by {@link MCTEGuiHandlerClient} (client-only class, so a
 * dedicated server never loads GUI classes); ids and branches are the 1.12 ones.
 */
public class MCTEGuiHandler implements IGuiHandler {
    @Override
    public Object getServerGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        if (ID == MCTE.guiIdEditor) {
            Entity entity = world.getEntity(x);
            if (entity != null && entity instanceof EntityEditor) {
                return new ContainerEditor((EntityEditor) entity);
            }
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        return MCTEGuiHandlerClient.getClientGuiElement(ID, player, world, x, y, z);
    }
}
