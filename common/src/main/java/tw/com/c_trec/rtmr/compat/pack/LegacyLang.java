package tw.com.c_trec.rtmr.compat.pack;

import com.anatawa12.fixRtm.io.FIXFileLoader;
import com.anatawa12.fixRtm.io.FIXModelPack;
import jp.ngt.rtm.RTMCore;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reads 1.7.10 / 1.12.2 {@code assets/<domain>/lang/<code>.lang} files from add-on packs, which 1.20.4 no longer
 * loads (json only). Language codes are matched case-insensitively (en_US.lang serves en_us).
 * Parsing follows 1.12 LanguageMap: {@code key=value} per line, '#' comments, first '=' splits.
 */
public final class LegacyLang {
    private static final Map<String, Map<String, String>> CACHE = new ConcurrentHashMap<>();

    private LegacyLang() {
    }

    public static Map<String, String> get(String code) {
        return CACHE.computeIfAbsent(code.toLowerCase(Locale.ROOT), LegacyLang::load);
    }

    public static void invalidate() {
        CACHE.clear();
    }

    private static Map<String, String> load(String code) {
        Map<String, String> map = new HashMap<>();
        String suffix = "/lang/" + code + ".lang";
        for (FIXModelPack pack : FIXFileLoader.INSTANCE.getAllModelPacks()) {
            for (String raw : pack.getEntryNames()) {
                if (!raw.startsWith("assets/") || !raw.toLowerCase(Locale.ROOT).endsWith(suffix)) continue;
                try (InputStream in = pack.openEntry(raw)) {
                    if (in == null) continue;
                    BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.isEmpty() || line.charAt(0) == '#') continue;
                        if (line.charAt(0) == '﻿') line = line.substring(1);
                        int eq = line.indexOf('=');
                        if (eq <= 0) continue;
                        map.put(line.substring(0, eq), line.substring(eq + 1));
                    }
                } catch (IOException | RuntimeException e) {
                    RTMCore.LOGGER.warn("Broken lang file {} in {}: {}", raw, pack.getFile().getName(), e.toString());
                }
            }
        }
        return map;
    }
}
