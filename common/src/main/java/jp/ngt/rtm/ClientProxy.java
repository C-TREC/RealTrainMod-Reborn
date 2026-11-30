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

package jp.ngt.rtm;

import tw.com.c_trec.rtmr.ClientSounds;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.entity.train.util.FormationManager;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.entity.vehicle.IUpdateVehicle;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 1.12 RTM ClientProxy: formation manager (client instance), connection state, sounds (via
 * ClientSounds), missing model, FOV view modes, version check, particles (spawnModParticle; spark: RTMWorldClient).
 */
@Environment(EnvType.CLIENT)
public class ClientProxy extends CommonProxy {
    public static final byte ViewMode_Artillery = 0;
    public static final byte ViewMode_SR = 1;
    public static final byte ViewMode_AMR = 2;
    public static final byte ViewMode_NVD = 3;
    public static final byte ViewMode_Camera = 4;

    private byte connectionState = 0;

    private final FormationManager fmClient = new FormationManager(true);

    private final tw.com.c_trec.rtmr.ngtlib.renderer.compat.model.ModelBase missing = new jp.ngt.rtm.modelpack.model.ModelMissing();
    private final net.minecraft.resources.ResourceLocation texture = new net.minecraft.resources.ResourceLocation("rtm", "textures/missing.png");

    /**
     * 1.12 ClientProxy#preInit -> versionCheck: every pack*.json in the mods folders (PackInfo) and RTM itself
     * (RTMCore.metadata: AppleExtended has no mcmod.info entry for rtm, so name / version of the @Mod, empty urls).
     * Called by RTMClient (after the main entrypoints: RTMConfig is loaded), before NGTLib's postInit starts the check.
     */
    public void versionCheck() {
        if (!RTMConfig.versionCheck) {
            return;
        }

        java.util.List<java.io.File> fileList = jp.ngt.ngtlib.io.NGTFileLoader.findFile((file) -> {
            return file.getName().startsWith("pack") && file.getName().endsWith(".json");
        });
        for (java.io.File file : fileList) {
            try {
                String json = jp.ngt.ngtlib.io.NGTText.readText(file, false, "UTF-8");
                jp.ngt.ngtlib.util.PackInfo info = jp.ngt.ngtlib.io.NGTJson.getObjectFromJson(json, jp.ngt.ngtlib.util.PackInfo.class);
                if (info != null) {
                    jp.ngt.ngtlib.util.VersionChecker.addToCheckList(info);
                }
            } catch (java.io.IOException e) {
                e.printStackTrace();
            }
        }

        jp.ngt.ngtlib.util.VersionChecker.addToCheckList(new jp.ngt.ngtlib.util.PackInfo("RealTrainMod", "", "", RTMCore.VERSION));
    }

    @Override
    public void renderMissingModel() {
        jp.ngt.ngtlib.util.NGTUtilClient.bindTexture(this.texture);
        this.missing.render(null, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F);
    }

    /** 1.12 spawnModParticle (TileEntityConverterCore pouring steel), see {@link jp.ngt.rtm.entity.EntityMeltedMetalFX} */
    @Override
    public void spawnModParticle(net.minecraft.world.level.Level world, double x, double y, double z, double mX, double mY, double mZ) {
        jp.ngt.rtm.entity.EntityMeltedMetalFX.spawn(world, x, y, z, mX, mY, mZ);
    }

    @Override
    public IUpdateVehicle getSoundUpdater(EntityVehicleBase vehicle) {
        return ClientSounds.getSoundUpdater(vehicle);
    }

    @Override
    public byte getConnectionState() {
        return this.connectionState;
    }

    @Override
    public void setConnectionState(byte par1) {
        this.connectionState = par1;
        NGTLog.debug("[RTM](Client) Set connection state : " + par1);
    }

    @Override
    public void playSound(Entity entity, String sound, float vol, float pitch) {
        if (sound == null) {
            NGTLog.debug("Proxy:Sound is null");
            return;
        }

        if (NGTUtil.isServer()) {
            super.playSound(entity, sound, vol, pitch);
        } else {
            ClientSounds.playSound(entity, sound, vol, pitch);
        }
    }

    @Override
    public void playSound(BlockEntity entity, String sound, float vol, float pitch) {
        if (sound == null) {
            NGTLog.debug("Proxy:Sound is null");
            return;
        }

        if (NGTUtil.isServer()) {
            super.playSound(entity, sound, vol, pitch);
        } else {
            ClientSounds.playSound(entity, sound, vol, pitch);
        }
    }

    public static void playSound(jp.ngt.ngtlib.sound.MovingSoundCustom sound, float vol, float pitch) {
        sound.setVolume(vol);
        sound.setPitch(pitch);
        sound.update();
        jp.ngt.ngtlib.sound.NGTSound.playSound(sound);
    }

    /** 1.12 FOVUpdateEvent (RTMEventHandlerClient#onUpdateFOV): tw.com.c_trec.rtmr.mixin.client.GunFovMixin */
    @Override
    public float getFov(net.minecraft.world.entity.player.Player player, float fov) {
        switch (getViewMode(player)) {
            case ViewMode_Artillery:
                return 0.1F;
            case ViewMode_SR:
                return 0.25F;
            case ViewMode_AMR:
                return 0.1F;
            case ViewMode_Camera:
                return jp.ngt.rtm.gui.camera.Camera.INSTANCE.getFov();
            default:
                return fov;
        }
    }

    /** 1.12 ClientProxy#getViewMode: -1 or a ViewMode_ constant (first person only) */
    public static byte getViewMode(net.minecraft.world.entity.player.Player player) {
        if (player != null && net.minecraft.client.Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            net.minecraft.world.item.ItemStack helmet = player.getInventory().getArmor(3); // 1.12 armorItemInSlot(3)
            if (helmet.getItem() == jp.ngt.rtm.RTMItem.nvd) {
                return ViewMode_NVD;
            }

            if (player.isPassenger() && player.getVehicle() instanceof jp.ngt.rtm.entity.train.parts.EntityArtillery) {
                jp.ngt.rtm.modelpack.modelset.ModelSetFirearm set = ((jp.ngt.rtm.entity.train.parts.EntityArtillery) player.getVehicle()).getResourceState().getResourceSet();
                if (set.getConfig().fpvMode) {
                    return ViewMode_Artillery;
                }
            }

            net.minecraft.world.item.ItemStack stack = player.getMainHandItem();
            if (stack.getItem() == jp.ngt.rtm.RTMItem.sniper_rifle) {
                return ViewMode_SR;
            } else if (stack.getItem() == jp.ngt.rtm.RTMItem.amr) {
                return ViewMode_AMR;
            } else if (stack.getItem() == jp.ngt.rtm.RTMItem.camera) {
                return ViewMode_Camera;
            }
        }
        return -1;
    }

    @Override
    public FormationManager getFormationManager() {
        return NGTUtil.isServer() ? super.getFormationManager() : this.fmClient;
    }
}
