package tw.com.c_trec.rtmr.gui;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.gui.DataMapEditor;
import tw.com.c_trec.rtmr.gui.swing.SwingHelperMain;
import tw.com.c_trec.rtmr.gui.swing.SwingWindows;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.*;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * opens the 1.12 Swing windows (colour chooser, DataMap editor, signboard font list) in a separate helper JVM
 * ({@link SwingHelperMain}) when this client cannot show AWT windows itself: macOS (AWT and GLFW both need the AppKit
 * main thread; the client stays headless, see RTMCore#onInitialize) or any other headless client. Windows / Linux keep
 * the in-process windows.
 * <p>
 * The game never blocks: the helper's output is read on a background thread and every result is applied on the client
 * thread where 1.12 applied it. One helper per window kind (opening it again brings it to the front); helpers die with
 * the game (stdin EOF, parent watchdog, shutdown hook). If the helper cannot start or fails before its window is shown,
 * the 1.12 action is skipped (logged, chat message).
 */
@Environment(EnvType.CLIENT)
public final class SwingHelperClient {
    /** helper output, on the reader thread; reply writes a line to the helper's stdin */
    public interface Handler {
        void line(String cmd, String[] args, Reply reply);
    }

    public interface Reply {
        void send(String line);
    }

    private static final Map<String, Process> RUNNING = new ConcurrentHashMap<>();
    private static boolean hookAdded;
    /** see {@link #helperJar()} */
    private static Path helperJar;

    private SwingHelperClient() {
    }

    /** true: open the Swing windows through the helper process instead of in this JVM */
    public static boolean useHelper() {
        return java.awt.GraphicsEnvironment.isHeadless();
    }

    /**
     * @param kind   "color" / "datamap" / "font"
     * @param params parameter tokens line (see SwingHelperMain)
     */
    public static synchronized void open(String kind, String params, Handler handler) {
        Process running = RUNNING.get(kind);
        if (running != null && running.isAlive()) {
            // one window per kind, as a second click in 1.12 would only add another window: bring it to the front
            try {
                Writer w = new OutputStreamWriter(running.getOutputStream(), StandardCharsets.UTF_8);
                w.write("FRONT\n");
                w.flush();
            } catch (IOException ignored) {
                // the helper exited meanwhile; its reader thread logs that
            }
            return;
        }
        Process p;
        try {
            List<String> cmd = new ArrayList<>();
            cmd.add(javaCommand());
            cmd.add("-Djava.awt.headless=false");
            cmd.add("-Xmx256m");
            cmd.add("-XX:+UseSerialGC");
            cmd.add("-Dfile.encoding=UTF-8");
            if (isMac()) {
                // not -XstartOnFirstThread: this JVM has no GLFW, AWT owns the AppKit main thread
                cmd.add("-Dapple.awt.application.name=RealTrainMod");
            }
            cmd.add("-cp");
            cmd.add(classPath());
            cmd.add(SwingHelperMain.class.getName());
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(false);
            p = pb.start();
        } catch (IOException | RuntimeException e) {
            fail(kind, "could not start the Swing helper process", e);
            return;
        }
        RUNNING.put(kind, p);
        addShutdownHook();
        RTMCore.LOGGER.info("[swing] {} window opened in helper process {}", kind, p.pid());
        Writer stdin = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
        Reply reply = line -> {
            synchronized (stdin) {
                try {
                    stdin.write(line);
                    stdin.write('\n');
                    stdin.flush();
                } catch (IOException ignored) {
                    // the helper exited; its reader thread logs that
                }
            }
        };
        reply.send(kind + "\n" + params);

        Thread err = new Thread(() -> pump(p.getErrorStream(), kind), "RTM swing helper stderr " + kind);
        err.setDaemon(true);
        err.start();
        Thread reader = new Thread(() -> {
            boolean ready = false;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (!line.startsWith("@rtm ")) {
                        RTMCore.LOGGER.info("[swing] helper {}: {}", kind, line);
                        continue;
                    }
                    String[] t = line.substring(5).trim().split(" ");
                    String c = t[0];
                    String[] args = new String[t.length - 1];
                    System.arraycopy(t, 1, args, 0, args.length);
                    if (c.equals("READY")) {
                        ready = true;
                    } else if (c.equals("LOG")) {
                        RTMCore.LOGGER.info("[swing] helper {}: {}", kind, args.length > 0 ? SwingHelperMain.dec(args[0]) : "");
                    } else if (c.equals("CLOSED")) {
                        break;
                    } else {
                        try {
                            handler.line(c, args, reply);
                        } catch (RuntimeException e) {
                            RTMCore.LOGGER.error("[swing] helper {}: bad message {}", kind, line, e);
                        }
                    }
                }
            } catch (IOException e) {
                RTMCore.LOGGER.debug("[swing] helper {} output closed", kind, e);
            }
            try {
                if (!p.waitFor(5L, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                }
            } catch (InterruptedException ignored) {
                p.destroyForcibly();
            }
            RUNNING.remove(kind, p);
            int exit = p.isAlive() ? -1 : p.exitValue();
            if (!ready) {
                fail(kind, "the Swing helper process exited before showing its window (exit " + exit + ")", null);
            } else {
                RTMCore.LOGGER.info("[swing] {} helper process {} finished (exit {})", kind, p.pid(), exit);
            }
        }, "RTM swing helper " + kind);
        reader.setDaemon(true);
        reader.start();
    }

    private static void pump(InputStream in, String kind) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                RTMCore.LOGGER.info("[swing] helper {} stderr: {}", kind, line);
            }
        } catch (IOException ignored) {
            // the helper exited and its stderr closed; its reader thread logs the exit
        }
    }

    private static void fail(String kind, String what, Throwable t) {
        if (t != null) {
            RTMCore.LOGGER.warn("[swing] {} window: {}", kind, what, t);
        } else {
            RTMCore.LOGGER.warn("[swing] {} window: {}", kind, what);
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("[RTM] The " + kind + " window (Swing) could not be opened: " + what + ". See the log."), false);
            }
        });
    }

    private static synchronized void addShutdownHook() {
        if (hookAdded) return;
        hookAdded = true;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            for (Process p : RUNNING.values()) {
                p.destroy();
            }
        }, "RTM swing helper cleanup"));
    }

    private static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac");
    }

    /** the java running the game (same binary: no Gatekeeper / notarization prompt); -Drtm.swingHelper.java overrides */
    private static String javaCommand() {
        String override = System.getProperty("rtm.swingHelper.java");
        if (override != null && !override.isEmpty()) return override;
        return ProcessHandle.current().info().command()
                .orElse(Path.of(System.getProperty("java.home"), "bin", isMac() || File.separatorChar == '/' ? "java" : "java.exe").toString());
    }

    /** the RTM mod jar (dev: class / resource dirs) or {@link #helperJar()}; the helper only loads Minecraft-free classes from it */
    private static String classPath() throws IOException {
        List<String> paths = new ArrayList<>();
        try {
            for (Path p : tw.com.c_trec.rtmr.platform.RtmPlatform.modOriginPaths()) {
                if (isOnDisk(p)) paths.add(p.toAbsolutePath().toString());
            }
        } catch (RuntimeException e) {
            // nested / non-path origin: use the code source below
            paths.clear();
        }
        if (paths.isEmpty()) {
            try {
                Path p = Path.of(SwingHelperMain.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                if (isOnDisk(p)) paths.add(p.toString());
            } catch (URISyntaxException | RuntimeException e) {
                throw new IllegalStateException("RTM jar location unknown", e);
            }
        }
        if (paths.isEmpty()) paths.add(helperJar().toString());
        return String.join(File.pathSeparator, paths);
    }

    private static boolean isOnDisk(Path p) {
        return p.getFileSystem() == FileSystems.getDefault() && Files.exists(p);
    }

    /**
     * a jar with only the helper's classes, for a mod that is no file of its own: Forge reads a jar inside another jar in
     * place, so there is nothing a second JVM could take as class path (Fabric Loader unpacks it)
     */
    private static Path helperJar() throws IOException {
        if (helperJar == null) {
            Path jar = Files.createTempFile("rtm-swing-helper", ".jar");
            jar.toFile().deleteOnExit();
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
                for (Class<?> top : new Class<?>[]{SwingHelperMain.class, SwingWindows.class, DataMapEditor.class}) {
                    for (Class<?> c : top.getNestMembers()) {
                        String name = c.getName().replace('.', '/') + ".class";
                        out.putNextEntry(new ZipEntry(name));
                        try (InputStream in = c.getClassLoader().getResourceAsStream(name)) {
                            in.transferTo(out);
                        }
                        out.closeEntry();
                    }
                }
            }
            helperJar = jar;
        }
        return helperJar;
    }
}
