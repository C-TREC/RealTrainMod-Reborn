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

package jp.ngt.rtm.sound;

import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTJson;
import jp.ngt.ngtlib.io.NGTText;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.network.PacketNotice;

import java.io.File;
import java.io.IOException;

public class SpeakerSounds {
    private static final SpeakerSounds INSTANCE_CLIENT = new SpeakerSounds(false);
    private static final SpeakerSounds INSTANCE_SERVER = new SpeakerSounds(true);

    private static final String SAVE_FILE = "rtm/speaker_sounds.json";
    public static final int MAX_SOUND_ID = 64;

    private String[] sounds = new String[MAX_SOUND_ID];
    private boolean sideServer;

    private SpeakerSounds(boolean par1) {
        this.sideServer = par1;
        if (NGTUtil.isServer()) {
            this.loadSoundList();
        }
    }

    public static SpeakerSounds getInstance(boolean server) {
        return server ? INSTANCE_SERVER : INSTANCE_CLIENT;
    }

    /**
     * Server Only
     */
    private void loadSoundList() {
        File file = new File(NGTFileLoader.getModsDir().get(0), SAVE_FILE);
        if (file.exists()) {
            try {
                this.sounds = NGTJson.getObjectFromJson(NGTText.readText(file, false, ""), String[].class);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    /**
     * Serverの音声リストをClientと同期
     */
    public void syncSoundList() {
        for (int i = 0; i < this.sounds.length; ++i) {
            this.sendSound(i + 1);
        }
    }

    /**
     * Server Only
     */
    private void saveSoundList() {
        File file = new File(NGTFileLoader.getModsDir().get(0), SAVE_FILE);
        if (!file.getParentFile().exists()) {
            file.getParentFile().mkdirs();
        }
        NGTJson.writeToJson(NGTJson.getJsonFromObject(this.sounds), file);
    }

    public String getSound(int id) {
        return this.sounds[id - 1];
    }

    public void setSound(int id, String sound, boolean sync) {
        this.sounds[id - 1] = sound;

        if (this.sideServer) {
            this.saveSoundList();
            this.sendSound(id);
        } else if (sync) {
            RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, message(id, sound)));
        }
    }

    private static String message(int id, String sound) {
        return String.format("speaker,%d,%s", id, sound);
    }

    /** Server Only: the sound of this id to every client; the list itself is unchanged, so nothing is saved */
    private void sendSound(int id) {
        RTMCore.NETWORK_WRAPPER.sendToAll(new PacketNotice(PacketNotice.Side_CLIENT, message(id, this.sounds[id - 1])));
    }

    public void onGetPacket(String msg, boolean sync) {
        String[] sa = msg.split(",");
        int id = Integer.valueOf(sa[1]);
        this.setSound(id, sa[2], sync);
    }
}
