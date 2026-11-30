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

import jp.ngt.ngtlib.NGTCore;
import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.io.NGTText;
import net.minecraft.world.entity.player.Player;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class NGTCertificate {
    private static boolean KEY_REGISTERED;

    public static boolean canUse() {
        return KEY_REGISTERED;
    }

    public static boolean checkPlayerData(String player)//ClientProxy.preInit()
    {
        File keyFile = getKeyFile();
        if (keyFile.exists()) {
            List<String> list;
            try {
                list = NGTText.readText(keyFile, "");
            } catch (IOException e) {
                e.printStackTrace();
                return false;
            }

            if (list.size() >= 2) {
                // port: commons-codec Base64.decodeBase64 skipped invalid characters; the MIME decoder does too
                byte[] ba = Base64.getMimeDecoder().decode(list.get(1));
                String s = new String(ba);
                if (player.equals(s) || (list.size() == 3 && list.get(2) != null && list.get(2).equals("develop_mode"))) {
                    KEY_REGISTERED = true;
                    return true;
                } else {
                    NGTLog.debug("not matched player data : " + s);
                }
            } else {
                NGTLog.debug("illegal file");
            }
        }
        return false;
    }

    /**
     * 1.12: the key list (first line: "available", "unavailable" or the key) read from NGTCore.CERTIFICATION_URL on
     * every "/ngt &lt;key&gt;", blocking the server thread with no timeout. That Dropbox file is gone (HTTP 404, so 1.12
     * answers message.regKey.1 "Failed to connect" with a stack trace every time).
     * port: fetched at most once per game run, off the server thread, with 5 s connect / read timeouts; the result -
     * lines or the failure - is kept, so later commands neither connect again nor wait. The messages are the same.
     */
    private static volatile CompletableFuture<Object> FETCH;
    private static final int TIMEOUT_MS = 5000;

    /** the cached fetch: a List&lt;String&gt; of lines, or the Integer message number (0 malformed URL, 1 connection) */
    private static synchronized CompletableFuture<Object> fetch() {
        if (FETCH == null) {
            FETCH = CompletableFuture.supplyAsync(NGTCertificate::download, runnable -> {
                Thread t = new Thread(runnable, "NGTLib certification");
                t.setDaemon(true);
                t.start();
            });
        }
        return FETCH;
    }

    private static volatile int attempts;

    /** dev test hook: connections made to the certification site in this game run */
    public static int downloadAttempts() {
        return attempts;
    }

    /** dev test hook: the fetch finished (successfully or not) */
    public static boolean fetchDone() {
        CompletableFuture<Object> f = FETCH;
        return f != null && f.isDone();
    }

    private static Object download() {
        ++attempts;
        List<String> strings = new ArrayList<String>();
        try {
            URLConnection connection = new URL(NGTCore.CERTIFICATION_URL).openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            try (BufferedReader br = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
                String string;
                while ((string = br.readLine()) != null) {
                    strings.add(string);
                }
            }
            return strings;
        } catch (MalformedURLException e) {
            NGTLog.logger.warn("[ngt] certification URL is malformed: {}", e.toString());
            return 0;
        } catch (IOException | RuntimeException e) {
            // port: one line instead of 1.12's stack trace (the site is gone)
            NGTLog.logger.warn("[ngt] certification site not reachable ({}); not asked again until restart", e.toString());
            return 1;
        }
    }

    /**
     * 1.12 signature. Waits for the (cached) fetch for at most the timeouts; prefer {@link #registerKeyAsync} on the
     * server thread.
     */
    public static boolean registerKey(Player player, String key) {
        Object result;
        try {
            result = fetch().get(TIMEOUT_MS * 2L + 1000L, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            result = 1;
        }
        return check(player, key, result);
    }

    /**
     * "/ngt &lt;key&gt;": the fetch runs off the server thread; {@code onRegistered} runs on the server thread when the
     * key was accepted (1.12 registerKey returned true).
     */
    public static void registerKeyAsync(Player player, String key, java.util.concurrent.Executor serverThread, Runnable onRegistered) {
        fetch().whenComplete((result, error) -> serverThread.execute(() -> {
            if (check(player, key, error != null ? (Object) 1 : result)) {
                onRegistered.run();
            }
        }));
    }

    @SuppressWarnings("unchecked")
    private static boolean check(Player player, String key, Object result) {
        if (result instanceof Integer i) {
            NGTLog.sendChatMessage(player, "message.regKey." + i);
            return false;
        }
        List<String> strings = (List<String>) result;

        if (strings.size() > 0) {
            String[] sa = strings.toArray(new String[strings.size()]);
            if (sa[0] == null || sa[0].equals("unavailable")) {
                NGTLog.sendChatMessage(player, "message.regKey.2");
                return false;
            } else if (sa[0].equals("available")) {
                NGTLog.sendChatMessage(player, "message.regKey.3");
                return true;
            } else if (sa[0].equals(key)) {
                NGTLog.sendChatMessage(player, "message.regKey.4");
                return true;
            }
        }

        NGTLog.sendChatMessage(player, "message.regKey.5");
        return false;
    }

    public static void writePlayerData(String player) {
        File keyFile = getKeyFile();
        if (keyFile.exists()) {
            keyFile.delete();
        }

        // 1.12 NGTCore.metadata.version (@Mod version = NGTCore.VERSION)
        String s1 = Base64.getEncoder().encodeToString(NGTCore.VERSION.getBytes());
        String s2 = Base64.getEncoder().encodeToString(player.getBytes());
        NGTText.writeToText(keyFile, s1 + "\n" + s2);

        KEY_REGISTERED = true;
        NGTCore.proxy.removeGuiWarning();
    }

    private static File getKeyFile() {
        File modsDir = NGTFileLoader.getModsDir().get(0);
        File ngtDir = new File(modsDir, "ngt");
        if (!ngtDir.exists()) {
            ngtDir.mkdir();
        }
        return new File(ngtDir, "data.ngt");
    }
}
