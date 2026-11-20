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

import jp.apple.appleextended.artpe.gui.ContainerTrainPlacer;
import jp.apple.appleextended.artpe.tileentity.TileEntityTrainPlacer;
import jp.ngt.rtm.compat.gui.IGuiHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class ARTPEGuiHandler implements IGuiHandler {
    public static final int GUI_ID_TRAIN_PLACER = 0;

    @Override
    public Object getServerGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        if (ID == GUI_ID_TRAIN_PLACER) {
            return new ContainerTrainPlacer(player.getInventory(),
                    (TileEntityTrainPlacer) world.getBlockEntity(new BlockPos(x, y, z)));
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        // port: the GUI classes are client-only (dedicated servers must not load them)
        return ARTPEGuiHandlerClient.getClientGuiElement(ID, player, world, x, y, z);
    }
}
