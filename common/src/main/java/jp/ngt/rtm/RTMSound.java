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

import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.NGTMath;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.SoundType;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * port: 1.12 BLOCK_METAL was a SoundObj("rtm:block.metal"); here it is the registered SoundEvent of the same name.
 * registerSoundDomains only builds ALL_OGG_FILES (the domains are served by RTMPackResources).
 */
public final class RTMSound {
    public static final List<String> ALL_OGG_FILES = new ArrayList<>();

    public static final String EMPTY = "rtm:sounds/none.ogg";
    public static final String LEVER = "rtm:sounds/train/lever.ogg";
    public static final String ATS = "rtm:sounds/train/ats.ogg";
    public static final String ATS_BELL = "rtm:sounds/train/ats_bell.ogg";
    public static final String CP_FIN = "rtm:sounds/train/cp_fin.ogg";
    public static final String JOINT = "rtm:sounds/train/joint.ogg";
    public static final String JOINT_REVERB = "rtm:sounds/train/joint_reverb.ogg";
    public static final String GUN = "rtm:sounds/item/gun.ogg";

    public static final SoundEvent BLOCK_METAL = SoundEvent.createVariableRangeEvent(new ResourceLocation(RTMCore.MODID, "block.metal"));

    public static final SoundType SOUND_METAL2 = new SoundType(1.0F, 1.0F,
            BLOCK_METAL, BLOCK_METAL, BLOCK_METAL, BLOCK_METAL, BLOCK_METAL) {

        private final float[] pitches = {0.875F, 0.9375F, 1.0F, 1.0625F, 1.125F};

        @Override
        public float getPitch() {
            return this.pitches[NGTMath.RANDOM.nextInt(this.pitches.length)];
        }
    };

    /** registers the sound events used by blocks (1.12: SoundObj, resolved lazily) */
    public static void init() {
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.SOUND_EVENT, BLOCK_METAL.getLocation(), BLOCK_METAL);
    }

    /**
     * 1.12: called on SoundLoadEvent; registered every directory holding a {@code sounds} folder as a resource
     * domain and collected every ogg in the mods dirs into {@link #ALL_OGG_FILES} ("domain:sounds/..ogg", raw names).
     * port: the domains reach Minecraft through RTMPackResources, so only the ogg list is built here (same scan,
     * NGTFileLoader over the mods dirs). Called from a client resource reload listener (RTMClient).
     */
    @Environment(EnvType.CLIENT)
    public static void registerSoundDomains() {
        NGTLog.debug("[RTMSound] Register sound domains");
        List<File> oggFiles = NGTFileLoader.findFile((file) -> {
            return file.getName().endsWith(".ogg");
        });
        ALL_OGG_FILES.clear();
        for (File file1 : oggFiles) {
            File file2 = getDomain(file1);
            if (file2 != null) {
                String s = file1.getAbsolutePath();
                s = s.replace("\\", "/");
                String find = "/assets/" + file2.getName() + "/";
                String s1 = s.substring(s.indexOf(find) + find.length());
                ALL_OGG_FILES.add(file2.getName() + ":" + s1);
            }
        }
    }

    private static File getDomain(File file) {
        if (!file.getAbsolutePath().contains("sounds")) {
            return null;
        }

        while (!file.getName().equals("sounds")) {
            file = file.getParentFile();
            if (file == null) {
                return null;
            }
        }
        return file.getParentFile();
    }
}
