package jp.apple.appleextended.artpe;

import jp.apple.appleextended.artpe.gui.ContainerTrainPlacer;
import jp.apple.appleextended.artpe.gui.GuiTrainPlacer;
import jp.apple.appleextended.artpe.tileentity.TileEntityTrainPlacer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** client part of 1.12 ARTPEGuiHandler#getClientGuiElement */
@Environment(EnvType.CLIENT)
final class ARTPEGuiHandlerClient {
    private ARTPEGuiHandlerClient() {
    }

    static Object getClientGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        if (ID == ARTPEGuiHandler.GUI_ID_TRAIN_PLACER) {
            return new GuiTrainPlacer(new ContainerTrainPlacer(player.getInventory(),
                    (TileEntityTrainPlacer) world.getBlockEntity(new BlockPos(x, y, z))));
        }
        return null;
    }
}
