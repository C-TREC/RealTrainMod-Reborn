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

package jp.ngt.ngtlib.util;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.io.NGTText;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VersionChecker {
    private static final VersionChecker checker = new VersionChecker();
    private List<PackInfo> checkList = new ArrayList<>();
    /**
     * {name, version, homepage}
     */
    private List<String[]> updateList = new ArrayList<>();

    private boolean finished;

    /**
     * 更新通知リストに追加
     */
    public static void addToCheckList(PackInfo par1) {
        checker.checkList.add(par1);
    }

    public static void checkVersion() {
        Thread thread = checker.new VersionCheckThread();
        thread.start();
    }

    /**
     * 更新通知を表示(ClientSide)
     */
    public static void showUpdateMessage(ClientPacketListener handler) {
        if (checker.finished) {
            for (String[] sa : checker.updateList) {
                MutableComponent component = Component.translatable("message.version", new Object[]{ChatFormatting.AQUA + sa[0]});
                component.append(" : " + ChatFormatting.GREEN + sa[1]);
                //DL先リンクを追加
                if (sa[2] != null && !sa[2].isEmpty()) {
                    MutableComponent component2 = Component.translatable("  §6§nDownload here", new Object[0]);
                    component2.setStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, sa[2])));
                    component.append(component2);
                }
                //ClientPacketListener.handleChat(S02PacketChat)ではエラーが出るので、パケット経由せず出力
                NGTLog.showChatMessage(component);
            }
        }
    }

    public class VersionCheckThread extends Thread {
        public VersionCheckThread() {
            super("NGT Version Check");
        }

        @Override
        public void run() {
            List<String> strings = new ArrayList<>();
            Map<String, String> latestVerMap = new HashMap<String, String>();//<name, ver>
            for (PackInfo info : checker.checkList) {
                if (latestVerMap.containsKey(info.name)) {
                    String ver = latestVerMap.get(info.name);
                    if (!info.version.equals(ver)) {
                        checker.updateList.add(new String[]{info.name, ver, info.homepage});
                        continue;
                    }
                }

                String location = info.updateURL;
                if (location == null || location.length() == 0) {
                    continue;
                }

                try {
                    URL url = new URL(location);
                    List<String> sList = NGTText.readTextL(url.openStream(), "");
                    strings.addAll(sList);
                } catch (MalformedURLException e) {
                    NGTLog.debug("URL:" + location);
                    e.printStackTrace();
                    continue;
                } catch (IOException e) {
                    e.printStackTrace();
                    continue;
                }

                String[] sa1 = strings.toArray(new String[strings.size()]);
                strings.clear();

                for (String s : sa1) {
                    String[] sa2 = s.split(":");
                    if (sa2.length == 2) {
                        latestVerMap.put(sa2[0], sa2[1]);
                        if (info.name.equals(sa2[0]) && !info.version.equals(sa2[1])) {
                            checker.updateList.add(new String[]{info.name, sa2[1], info.homepage});
                        }
                    }
                }
            }
            checker.finished = true;
        }
    }
}