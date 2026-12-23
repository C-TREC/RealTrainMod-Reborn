/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.io;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ファイルのスキャン結果をZipごとに管理
 */
public class ScanResult {
    private final Map<String, MatchResult> result = new HashMap<>();
    /**
     * the files in the order they were found, when the scan order is the registration order (the
     * packs from the lowest to the highest priority, see FIXFileLoader#packScanRoots); null = by archive (1.12)
     */
    private final List<File> inOrder;

    public ScanResult() {
        this.inOrder = null;
    }

    private ScanResult(boolean ordered) {
        this.inOrder = ordered ? new ArrayList<>() : null;
    }

    /** {@link #asList} gives the files in the order they were added (a later pack wins) */
    public static ScanResult ordered() {
        return new ScanResult(true);
    }

    private MatchResult getMatchResult(String key) {
        if (!this.result.containsKey(key)) {
            this.result.put(key, new MatchResult());
        }
        return this.result.get(key);
    }

    public List<File> asList() {
        if (this.inOrder != null) return new ArrayList<>(this.inOrder);
        List<File> list = new ArrayList<>();
        for (MatchResult mr : this.result.values()) {
            list.addAll(mr.asList());
        }
        return list;
    }

    public void add(String key1, FileMatcher key2, File file) {
        if (this.inOrder != null) {
            this.inOrder.add(file);
            NGTFileLoader.log("[NGTFL] Add file : %s", file.getName());
            return;
        }
        this.getMatchResult(key1).add(key2, file);
    }

    public static class MatchResult {
        private final Map<FileMatcher, List<File>> result = new HashMap<>();

        private List<File> getList(FileMatcher key) {
            if (!this.result.containsKey(key)) {
                this.result.put(key, new ArrayList<>());
            }
            return this.result.get(key);
        }

        public List<File> asList() {
            List<File> list = new ArrayList<>();
            for (List<File> files : this.result.values()) {
                list.addAll(files);
            }
            return list;
        }

        public void add(FileMatcher key, File file) {
            this.getList(key).add(file);
            NGTFileLoader.log("[NGTFL] Add file : %s (%d)", file.getName(), this.getList(key).size());
        }
    }
}
