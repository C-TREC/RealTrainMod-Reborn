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

package jp.ngt.rtm.entity.npc.macro;

import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.io.NGTText;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.entity.npc.macro.TrainCommand.CommandType;
import jp.ngt.rtm.entity.train.util.TrainState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.io.File;
import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class MacroRecorder {
    private static final String MACRO_FOLDER = "rtm/train_macro";
    private static final DateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss");
    public static final MacroRecorder INSTANCE = new MacroRecorder();

    private List<TrainCommand> commands = new ArrayList<TrainCommand>();
    private boolean recording;
    private long startTime;

    private MacroRecorder() {
    }

    public boolean start(Level world) {
        if (this.recording) {
            return false;
        } else {
            this.recording = true;
            this.startTime = world.getDayTime();
            this.commands.clear();
            NGTLog.sendChatMessage(NGTUtil.getClientPlayer(), "Start recording");
            return true;
        }
    }

    public boolean stop(Level world) {
        if (!this.recording) {
            return false;
        } else {
            this.recording = false;
            this.startTime = 0L;
            this.saveToFile(NGTUtil.getClientPlayer());
            return true;
        }
    }

    private void setCommand(Level world, CommandType type, Object param) {
        if (this.recording) {
            long time = world.getDayTime() - this.startTime;
            this.commands.add(new TrainCommand(time, type, param));
        }
    }

    private void saveToFile(Player player) {
        File saveFile = null;

        try {
            File macroFolder = this.getMacroFolder();
            String fileName = DATE_FORMAT.format(new Date()).toString();
            saveFile = new File(macroFolder, fileName + ".txt");
            saveFile.createNewFile();
            String[] texts = new String[this.commands.size()];
            for (int i = 0; i < texts.length; ++i) {
                TrainCommand command = this.commands.get(i);
                texts[i] = command.toString();
            }
            NGTText.writeToText(saveFile, texts);
            NGTLog.sendChatMessage(player, "Save macro : " + saveFile.getName());
        } catch (IOException e) {
            if (saveFile != null) {
                NGTLog.sendChatMessage(player, "Failed to save file : " + saveFile.getAbsolutePath());
            }
            e.printStackTrace();
        }
    }

    public boolean isRecording() {
        return this.recording;
    }

    public void recNotch(Level world, int notch) {
        this.setCommand(world, CommandType.Notch, notch);
    }

    public void recHorn(Level world) {
        this.setCommand(world, CommandType.Horn, "");
    }

    public void recChime(Level world, String name) {
        this.setCommand(world, CommandType.Chime, name);
    }

    public void recDoor(Level world, TrainState state) {
        this.setCommand(world, CommandType.Door, state);
    }

    /**
     * 運転マクロ用フォルダ取得, なければ作成
     */
    public File getMacroFolder() {
        File modsFolder = NGTFileLoader.getModsDir().get(0);
        File macroFolder = new File(modsFolder, MACRO_FOLDER);
        if (!macroFolder.exists()) {
            macroFolder.mkdirs();
        }
        return macroFolder;
    }
}