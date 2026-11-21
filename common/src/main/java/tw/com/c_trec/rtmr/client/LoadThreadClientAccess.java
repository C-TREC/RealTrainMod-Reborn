package tw.com.c_trec.rtmr.client;

import com.mojang.blaze3d.platform.Window;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.CrashReport;
import net.minecraft.client.Minecraft;

/**
 * port: client-only calls of the model pack load/construct threads, kept out of the common classes so that a
 * dedicated server never links client classes.
 */
@Environment(EnvType.CLIENT)
public final class LoadThreadClientAccess {
	private LoadThreadClientAccess() {
	}

	/** 1.12.2: {@code NGTUtilClient.getMinecraft().addGraphicsAndWorldToCrashReport(r)} then {@code displayCrashReport(r)} */
	public static void displayCrashReport(CrashReport report) {
		Minecraft mc = Minecraft.getInstance();
		mc.delayCrash(mc.fillReport(report));
	}

	/**
	 * 1.12.2: {@code org.lwjgl.opengl.Display.getX()/getY()}.
	 * @return {x, y} of the game window, or null while the window does not exist yet
	 */
	public static int[] getWindowPos() {
		Minecraft mc = Minecraft.getInstance();
		Window window = mc == null ? null : mc.getWindow();
		return window == null ? null : new int[]{window.getX(), window.getY()};
	}

	/** port (async pack textures, rtm.cfg Model / preloadTextures): decode + upload the model textures, progress on bar 1 */
	public static void preloadTextures(jp.ngt.rtm.modelpack.init.ModelPackLoadThread thread) {
		int[] lastMax = {-1};
		tw.com.c_trec.rtmr.compat.pack.PackTextures.preload(true, (done, total, label) -> {
			if (total != lastMax[0]) {
				thread.setBarMaxValue(jp.ngt.rtm.modelpack.init.ProgressStateHolder.BAR_SUB, total, label);
				lastMax[0] = total;
			}
			if (total > 0) thread.setBarValue(jp.ngt.rtm.modelpack.init.ProgressStateHolder.BAR_SUB, done, label + " " + done + "/" + total);
		});
	}
}
