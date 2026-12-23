package tw.com.c_trec.rtmr.client;

import jp.apple.appleextended.gui.GuiAppleChangeOffset;
import jp.ngt.mcte.block.TileEntityMiniature;
import jp.ngt.mcte.editor.EntityEditor;
import jp.ngt.ngtlib.block.TileEntityPlaceable;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.rtm.msims.MSIMS;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Client-only halves of classes that both sides load (NGTUtil, ItemCustom, TileEntityMiniature, EntityEditor,
 * MSIMS, AppleGuiHelper).
 * <p>
 * These calls are not private nested classes of the common classes because a nested class is still listed by
 * {@link Class#getClasses()}, and the script engine (dynalink) calls it when a pack script uses a class statically,
 * e.g. {@code NGTUtil.getField(...)}: on a dedicated server Forge / Fabric refuse to load the client-only nested
 * class, the static linker is not cached and every call of the script fails again. Kept in a top-level class, the
 * common classes have no client-only member classes left.
 */
@Environment(EnvType.CLIENT)
public final class CommonClassClientAccess {
    private CommonClassClientAccess() {
    }

    /** NGTUtil#getServer on the client: the integrated server, or null */
    public static MinecraftServer getIntegratedServer() {
        return Minecraft.getInstance().getSingleplayerServer();
    }

    /** NGTUtil#isSMP / #openedLANWorld on the client */
    public static boolean isSingleplayer() {
        return Minecraft.getInstance().hasSingleplayerServer();
    }

    /** ItemCustom tooltips: left shift held */
    public static boolean isLeftShiftDown() {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(
                Minecraft.getInstance().getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT);
    }

    /** TileEntityMiniature#setRemoved on the client: delete the display lists */
    public static void deleteGLLists(TileEntityMiniature tile) {
        if (tile.glLists != null) {
            GLHelper.deleteGLList(tile.glLists[0]);
            GLHelper.deleteGLList(tile.glLists[1]);
        }
    }

    /** EntityEditor removal on the client: delete the display list */
    public static void deleteGLList(EntityEditor editor) {
        GLHelper.deleteGLList(editor.displayList);
    }

    /** MSIMS#registerLoadComplete on the client: load the data once the client has started */
    public static void registerMsimsLoadComplete() {
        dev.architectury.event.events.client.ClientLifecycleEvent.CLIENT_STARTED.register(mc -> MSIMS.INSTANCE.loadData());
    }

    /** AppleGuiHelper#openOffsetGui on the client */
    public static void openOffsetGui(BlockEntity te) {
        if (te instanceof TileEntityPlaceable) {
            Minecraft.getInstance().setScreen(new GuiAppleChangeOffset((TileEntityPlaceable) te));
        }
    }
}
