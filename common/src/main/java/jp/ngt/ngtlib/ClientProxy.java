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

package jp.ngt.ngtlib;

import jp.ngt.ngtlib.util.NGTUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.io.File;

/**
 * 1.12 NGTLib ClientProxy. The protection_key item model is the json model assets/ngtlib/models/item/protection_key.json
 * (1.12 ModelLoader.setCustomModelResourceLocation "ngtlib:protection_key#inventory").
 */
@Environment(EnvType.CLIENT)
public class ClientProxy extends CommonProxy {
    // 1.12 GUI_WARNING (GuiWarning, the NGT key screen): its registration is commented out in 1.12 together with the
    // NGTCertificate check, so removeGuiWarning only unregistered a handler that was never registered.

    @Override
    public boolean isServer() {
        return false;
    }

    @Override
    public void preInit() {
        if (NGTCore.versionCheck) {
            // 1.12 NGTCore.metadata (no mcmod.info entry for ngtlib: name / version of the @Mod, empty urls)
            jp.ngt.ngtlib.util.VersionChecker.addToCheckList(new jp.ngt.ngtlib.util.PackInfo("NGTLib", "", "", NGTCore.VERSION));
        }

        //一旦無効化
		/*NGTCertificate.checkPlayerData(this.getUserName());

		if(!NGTCertificate.canUse())
		{
			MinecraftForge.EVENT_BUS.register(GUI_WARNING);
		}*/

        jp.ngt.ngtlib.event.NGTEventHandlerClient.INSTANCE.register();
        // port: block entities in an NGTWorld get a Level view of it (1.12: the NGTWorld was their World)
        jp.ngt.ngtlib.world.NGTWorld.clientLevelView = tw.com.c_trec.rtmr.ngtlib.world.FakeWorldClientLevel::create;
    }

    @Override
    public void postInit() {
        jp.ngt.ngtlib.util.VersionChecker.checkVersion();
    }

    @Override
    public void removeGuiWarning() {
        // see GUI_WARNING above
    }

    @Override
    public void zoom(Player player, int count) {
        // 1.12: EntityRenderer.fovModifierHand = 0.1F (reflection); 1.20 GameRenderer#fov is the same smoothed value
        ((tw.com.c_trec.rtmr.mixin.client.GameRendererFovAccessor) Minecraft.getInstance().gameRenderer).rtm$setFov(0.1F);
    }

    @Override
    public Level getWorld() {
        return Minecraft.getInstance().level;
    }

    @Override
    public Player getPlayer() {
        return Minecraft.getInstance().player;
    }

    @Override
    public File getMinecraftDirectory(String folder) {
        return new File(Minecraft.getInstance().gameDirectory, folder);
    }

    @Override
    public String getUserName() {
        // 1.12: Session#getPlayerID (the UUID string without dashes)
        return Minecraft.getInstance().getUser().getProfileId().toString().replace("-", "");
    }

    @Override
    public void breakBlock(Level world, int x, int y, int z, int meta) {
        if (NGTUtil.isServer()) {
            super.breakBlock(world, x, y, z, meta);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode != null && mc.player != null) {
            mc.gameMode.destroyBlock(new BlockPos(x, y, z));
        }
    }

    @Override
    public int getChunkLoadDistance() {
        return Minecraft.getInstance().options.renderDistance().get() << 4;
    }
}
