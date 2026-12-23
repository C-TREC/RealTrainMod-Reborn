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

package jp.ngt.ngtlib.io;

import tw.com.c_trec.rtmr.ngtlib.io.SharedZipFile;

import com.anatawa12.fixRtm.io.FIXFileLoader;
import jp.ngt.ngtlib.NGTCore;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.io.IOUtils;

import javax.swing.*;
import javax.swing.filechooser.FileFilter;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.*;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class NGTFileLoader {
    public static final String NO_ZIP = "no_zip";
    private static final String[] EXCEPT_WORD = {"lang", "block", "item", "gui"};

    private static List<File> MODS_DIR;
    private static List<File> DEV_JARS = List.of();
    private static File PREV_OPENED_FOLDER;

    public static void log(String par1, Object... par2) {
        if (NGTCore.debugLog) {
            NGTLog.debug(par1, par2);
        }
    }

    public static List<File> findFile(FileMatcher matcher) {
        ScanResult result = findFile(new FileMatcher[]{matcher});
        return result.asList();
    }

    public static ScanResult findFile(FileMatcher... matchers) {
        // PackLoadMode.RESOURCEPACKS: only RTM's built-in content and the enabled packs of
        // resourcepacks/rtm (and the server packs among them), in registration order (see FIXFileLoader.packScanRoots),
        // kept in that order (a later pack wins a model name); mods/ is not scanned
        List<File> packRoots = FIXFileLoader.getPackScanRoots();
        if (packRoots != null) {
            ScanResult findFiles = ScanResult.ordered();
            for (File root : packRoots) {
                log("[NGTFL] Set search pack : " + root.getAbsolutePath());
                try {
                    if (tw.com.c_trec.rtmr.serverpack.ServerPacks.scanIfServerPack(root, findFiles, matchers)) {
                        continue; // RTMR server pack received from the server, at its place in the order
                    }
                    if (root.isDirectory()) {
                        findFileInDirectory(findFiles, root, matchers);
                    } else if (root.isFile()) {
                        findFileInZip(findFiles, root, "", matchers);
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
            return findFiles;
        }
        ScanResult findFiles = new ScanResult();
        List<File> modsDir = getModsDir();
        for (File dir : modsDir) {
            log("[NGTFL] Set search path : " + dir.getAbsolutePath());
            try {
                findFileInDirectory(findFiles, dir, matchers);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        // Architectury dev runs: the mod jar outside mods/, scanned like the production jar inside mods/
        for (File jar : DEV_JARS) {
            findFileInZip(findFiles, jar, "", matchers);
        }
        // RTMR server packs: the packs received from the server (the server's own rtm_server_packs/ is in packScanRoots
        // in RESOURCEPACKS mode; in MODS mode see below)
        tw.com.c_trec.rtmr.serverpack.ServerPacks.scanActive(findFiles, matchers);
        for (File f : tw.com.c_trec.rtmr.serverpack.ServerPacks.serverFolderPacks()) {
            try {
                if (f.isDirectory()) {
                    findFileInDirectory(findFiles, f, matchers);
                } else {
                    findFileInZip(findFiles, f, "", matchers);
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return findFiles;
    }

    public static List<File> findFileInDirectory(File dir, FileMatcher matcher) throws IOException {
        ScanResult result = new ScanResult();
        findFileInDirectory(result, dir, new FileMatcher[]{matcher});
        return result.asList();
    }

    public static void findFileInDirectory(ScanResult result, File dir, FileMatcher... matchers) throws IOException {
        String[] files = dir.list();

        if (files == null || files.length == 0) {
            return;
        }

        for (String entryName : files) {
            File entry = new File(dir, entryName);
            if (entry.isFile()) {
                String name = entry.getName();
                if (FileType.ZIP.match(name) || FileType.JAR.match(name)) {
                    findFileInZip(result, entry, "", matchers);
                } else {
                    for (FileMatcher matcher : matchers) {
                        if (matcher.match(entry)) {
                            result.add(NO_ZIP, matcher, entry);
                        }
                    }
                }
            } else if (entry.isDirectory() && !isExeptFolder(entry)) {
                findFileInDirectory(result, entry, matchers);
            }
        }
    }

    private static void findFileInZip(ScanResult result, File archive, String encoding, FileMatcher... matchers) {
        log("[NGTFL] Scan zip : " + archive.getName());

        try {
            ZipFile zip = getArchive(archive, encoding);
            zip.stream().filter(x -> !x.isDirectory()).forEach(entry -> {
                File file = new File(zip.getName(), entry.getName());
                for (FileMatcher matcher : matchers) {
                    if (matcher.match(file)) {
                        result.add(archive.getName(), matcher, file);
                    }
                }
            });
            zip.close();
        } catch (IOException e) {
            // Java 17 rejects entry names that are not valid UTF-8 when the zip is opened (ZipException "invalid CEN
            // header (bad entry name)"); Java 8 threw IllegalArgumentException while reading them: same MS932 retry
            if (e instanceof java.util.zip.ZipException && encoding.isEmpty()) {
                findFileInZip(result, archive, "MS932", matchers);
                return;
            }
            e.printStackTrace();
            NGTLog.debug("[NGTFL] IOException:" + archive.getName());
        } catch (IllegalArgumentException e) {
            if (encoding.isEmpty()) {
                findFileInZip(result, archive, "MS932", matchers);
                return;
            }
            e.printStackTrace();
            NGTLog.debug("[NGTFL] IllegalArgumentException:" + archive.getName());
        }
    }

    private static boolean isExeptFolder(File folder) {
        if (folder.getAbsolutePath().contains("sounds")) {
            return false;
        }

        for (String word : EXCEPT_WORD) {
            if (folder.getName().equals(word)) {
                return true;
            }
        }
        return false;
    }

    public static byte[] readBytes(File par1) throws IOException {
        InputStream is = new FileInputStream(par1);
        ByteArrayOutputStream bout = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        for (int len = 0; (len = is.read(buffer)) > 0; bout.write(buffer, 0, len)) {
        }
        is.close();
        return bout.toByteArray();
    }

    public static List<File> getModsDir() {
        if (MODS_DIR != null) {
            return MODS_DIR;
        }

        LinkedHashSet<File> mods = new LinkedHashSet<>();

        File tmp = new File(System.getProperty("java.io.tmpdir")).getAbsoluteFile();
        List<File> devJars = new ArrayList<>();
        for (File jarOrDir : FIXFileLoader.INSTANCE.getModsOrJars()) {
            if (jarOrDir.isDirectory())
                mods.add(jarOrDir);
            else if (tmp.equals(jarOrDir.getAbsoluteFile().getParentFile()))
                devJars.add(jarOrDir); // the Architectury dev jar (temp folder): scanned itself, not its folder
            else
                mods.add(jarOrDir.getParentFile());
        }
        DEV_JARS = devJars;

        if (mods.isEmpty()) {
            // Architectury dev runs: no pack and the mod itself not in a folder (a transformed jar in the temp
            // folder, see FIXFileLoader#getModsOrJars): the game's mods folder, where the production jar would be
            mods.add(dev.architectury.platform.Platform.getGameFolder().resolve("mods").toFile());
        }
        MODS_DIR = new ArrayList<>(mods);
        NGTLog.debug("[NGTFL] Add mods dir : " + MODS_DIR);
        return MODS_DIR;
    }

    private static JFileChooser getCustomChooser(String title) {
        JFileChooser chooser = new JFileChooser(PREV_OPENED_FOLDER) {
            @Override
            protected JDialog createDialog(Component parent) throws HeadlessException {
                JDialog dialog = super.createDialog(parent);
                dialog.setAlwaysOnTop(true);
                return dialog;
            }
        };

        chooser.setDialogTitle(title);
        chooser.requestFocusInWindow();
        return chooser;
    }

    public static File selectFile(FileType... types) {
        return showChooser(true, types);
    }

    public static File saveFile(FileType... types) {
        return showChooser(false, types);
    }

    private static synchronized File showChooser(boolean open, FileType... types) {
        final File[] result = new File[1];

        Runnable task = () -> {
            JFileChooser chooser = getCustomChooser(open ? "Select File" : "Save File");
            chooser.setAcceptAllFileFilterUsed(false);
            for (FileType type : types) {
                FileFilter filter = new FileNameExtensionFilter(type.getDescription(), type.getExtension());
                chooser.addChoosableFileFilter(filter);
            }

            int state = open ? chooser.showOpenDialog(null) : chooser.showSaveDialog(null);
            if (state == JFileChooser.APPROVE_OPTION) {
                File file = chooser.getSelectedFile();
                PREV_OPENED_FOLDER = file.getParentFile();
                if (!open && !file.getName().contains(".")) {
                    FileNameExtensionFilter filter = (FileNameExtensionFilter) chooser.getFileFilter();
                    file = new File(file.getAbsolutePath() + "." + filter.getExtensions()[0]);
                }
                result[0] = file;
            }
        };

        try {
            if (SwingUtilities.isEventDispatchThread()) {
                task.run();
            } else {
                SwingUtilities.invokeAndWait(task);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }

        return result[0];
    }

    public static InputStream getInputStream(ResourceLocation par1) throws IOException {
        return FIXFileLoader.INSTANCE.getInputStream(par1);
    }

    public static InputStream getInputStreamFromFile(File file) throws IOException {
        if (tw.com.c_trec.rtmr.serverpack.ServerPacks.isServerPackFile(file)) {
            return tw.com.c_trec.rtmr.serverpack.ServerPacks.open(file); // RTMR server packs: held in memory
        }
        String suffix = getArchiveSuffix(file.getAbsolutePath());
        if (!suffix.isEmpty()) {
            return getStreamFromArchive(file, suffix);
        } else {
            return new FileInputStream(file);
        }
    }

    /**
     * while {@link jp.ngt.rtm.modelpack.ModelPackManager#load} registers the model pack json files, every json is read
     * with this method. Opening the archive again and walking all entries to the first one with the same file name is
     * O(json x entries), so during that phase each archive is opened once and indexed {file name -> first such entry,
     * in entry order}, so the same entry of the same ZipFile/JarFile type is returned. The archives are not closed
     * explicitly when the phase ends (a stream may still be read by another thread); as with the ZipFile leaked by the
     * original method for every call, they are closed by their cleaner once unreachable.
     */
    private static volatile java.util.Map<String, ArchiveIndex> archiveIndexes;

    private static final class ArchiveIndex {
        final ZipFile zip;
        final java.util.Map<String, ZipEntry> firstByName = new java.util.HashMap<>();

        ArchiveIndex(String zipPath, ZipFile zip) {
            this.zip = zip;
            Enumeration<? extends ZipEntry> enu = zip.entries();
            while (enu.hasMoreElements()) {
                ZipEntry ze = enu.nextElement();
                if (!ze.isDirectory()) {
                    this.firstByName.putIfAbsent(new File(zipPath, ze.getName()).getName(), ze);
                }
            }
        }

        // the zip is closed when the index ended and no stream of it is open any more
        private int openStreams;
        private boolean ended;

        synchronized InputStream open(ZipEntry ze) throws IOException {
            InputStream in = this.zip.getInputStream(ze);
            ++this.openStreams;
            return new ArchiveStream(in, this::streamClosed);
        }

        private synchronized void streamClosed() {
            if (--this.openStreams == 0 && this.ended) closeQuietly(this.zip);
        }

        synchronized void end() {
            this.ended = true;
            if (this.openStreams == 0) closeQuietly(this.zip);
        }
    }

    public static void beginArchiveIndex() {
        archiveIndexes = new java.util.concurrent.ConcurrentHashMap<>();
    }

    public static void endArchiveIndex() {
        java.util.Map<String, ArchiveIndex> indexes = archiveIndexes;
        archiveIndexes = null;
        // closed now instead of by their cleaner after a GC, so that a pack disabled by a reload is
        // not held open (Windows refuses to delete / rename an open file). The json files were read completely by
        // the registration that just ended; nothing else got streams from these archives.
        if (indexes != null) {
            for (ArchiveIndex index : indexes.values()) {
                index.end();
            }
        }
    }

    /**
     * a stream of a zip that is closed together with the stream (or, for an archive index, once
     * the index ended and its last stream is closed). Same bytes as the plain entry stream.
     */
    private static final class ArchiveStream extends java.io.FilterInputStream {
        private final Runnable onClose;
        private boolean closed;

        ArchiveStream(InputStream in, Runnable onClose) {
            super(in);
            this.onClose = onClose;
        }

        @Override
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                synchronized (this) {
                    if (this.closed) return;
                    this.closed = true;
                }
                this.onClose.run();
            }
        }
    }

    private static void closeQuietly(ZipFile zip) {
        try {
            zip.close();
        } catch (IOException e) {
            NGTLog.debug("[NGTFL] closing archive: " + e);
        }
    }

    private static InputStream getStreamFromIndexedArchive(java.util.Map<String, ArchiveIndex> indexes, File file, String zipPath) throws IOException {
        ArchiveIndex index = indexes.get(zipPath);
        if (index == null) {
            synchronized (indexes) {
                index = indexes.get(zipPath);
                if (index == null) {
                    ZipFile zip = getArchive(new File(zipPath), "");
                    if (zip == null) {
                        return null; // not an archive type: the original path below handles (fails) it as before
                    }
                    index = new ArchiveIndex(zipPath, zip);
                    indexes.put(zipPath, index);
                }
            }
        }
        ZipEntry ze = index.firstByName.get(file.getName());
        if (ze == null) {
            throw new FileNotFoundException("On get stream : " + file.getName());
        }
        return new BufferedInputStream(index.open(ze));
    }

    public static InputStream getStreamFromArchive(File file, String suffix) throws IOException {
        String zipPath = getArchivePath(file.getAbsolutePath(), suffix);
        java.util.Map<String, ArchiveIndex> indexes = archiveIndexes;
        if (indexes != null) {
            InputStream is = getStreamFromIndexedArchive(indexes, file, zipPath);
            if (is != null) {
                return is;
            }
        }
        ZipFile zip = getArchive(new File(zipPath), "");
        Enumeration<? extends ZipEntry> enu = zip.entries();
        while (enu.hasMoreElements()) {
            ZipEntry ze = enu.nextElement();
            if (!ze.isDirectory()) {
                File fileInZip = new File(zipPath, ze.getName());
                if (fileInZip.getName().equals(file.getName())) {
                    // the zip is closed with the stream (it was left to its cleaner, i.e. a GC,
                    // and kept the pack file open until then)
                    InputStream is = new ArchiveStream(zip.getInputStream(ze), () -> closeQuietly(zip));
                    return new BufferedInputStream(is);
                }
            }
        }
        zip.close();

        throw new FileNotFoundException("On get stream : " + file.getName());
    }

    public static String getArchivePath(String absPath, String suffix) {
        int index = absPath.indexOf(suffix);
        return absPath.substring(0, index + 4);
    }

    public static ZipFile getArchive(File file, String encoding) throws IOException {
        String en2 = encoding.isEmpty() ? "UTF-8" : encoding;
        if (FileType.JAR.match(file.getName())) {
            return new JarFile(file.getAbsolutePath());
        } else if (FileType.ZIP.match(file.getName())) {
            try {
                return SharedZipFile.open(file.getAbsoluteFile(), Charset.forName(en2)); // non-UTF-8: one shared object (see SharedZipFile)
            } catch (java.util.zip.ZipException e) {
                // Java 17 rejects non-UTF-8 entry names on open (Java 8 opened such zips and found ASCII entries)
                if (!encoding.isEmpty()) throw e;
                return SharedZipFile.open(file.getAbsoluteFile(), Charset.forName("MS932"));
            }
        }
        return null;
    }

    public static String getArchiveSuffix(String absPath) {
        if (absPath.contains(".zip")) {
            return ".zip";
        } else if (absPath.contains(".jar")) {
            return ".jar";
        }
        return "";
    }

    public static File createTempFile(InputStream is, String name) throws IOException {
        File tempDir = new File(System.getProperty("java.io.tmpdir"));
        final File tempFile = new File(tempDir, name);
        tempFile.deleteOnExit();
        FileOutputStream out = new FileOutputStream(tempFile);
        IOUtils.copy(is, out);
        return tempFile;
    }
}