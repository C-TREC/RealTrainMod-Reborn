package tw.com.c_trec.rtmr.compat.gui;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Forge 1.12 {@code IGuiHandler}: the server element is a container ({@link LegacyContainer}) or null, the client
 * element a screen ({@link GuiScreen} / {@link GuiContainer}) or null. Registered per mod with
 * {@link LegacyGuiHandler#registerGuiHandler}. Implementations must not load client classes in
 * getServerGuiElement (dedicated servers).
 */
public interface IGuiHandler {
    Object getServerGuiElement(int ID, Player player, Level world, int x, int y, int z);

    Object getClientGuiElement(int ID, Player player, Level world, int x, int y, int z);
}
