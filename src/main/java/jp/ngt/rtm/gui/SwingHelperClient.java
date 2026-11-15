package jp.ngt.rtm.gui;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.gui.swing.SwingHelperMain;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * port: opens the 1.12 Swing windows (colour chooser, DataMap editor, signboard font list) in a separate helper JVM
 * ({@link SwingHelperMain}) when this client cannot show AWT windows itself: macOS (AWT and GLFW both need the AppKit
 * main thread; the client stays headless, see RTMCore#onInitialize) or any other headless client. Windows / Linux keep
 * the in-process windows unless {@code -Drtm.swingHelper=true} forces the helper (testing).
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
    private static final AtomicInteger LAUNCHES = new AtomicInteger();
    private static volatile String lastFailure;
    private static volatile long lastPid = -1;
    private static boolean hookAdded;

    private SwingHelperClient() {
    }

    /** true: open the Swing windows through the helper process instead of in this JVM */
    public static boolean useHelper() {
        return Boolean.getBoolean("rtm.swingHelper") || java.awt.GraphicsEnvironment.isHeadless();
    }

    public static boolean isRunning(String kind) {
        Process p = RUNNING.get(kind);
        return p != null && p.isAlive();
    }

    public static int launches() {
        return LAUNCHES.get();
    }

    public static String lastFailure() {
        return lastFailure;
    }

    public static long lastPid() {
        return lastPid;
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
            }
            return;
        }
        String testSpec = System.getProperty("rtm.swingHelper.test." + kind, "");
        String shot = System.getProperty("rtm.swingHelper.shot." + kind, "");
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
        LAUNCHES.incrementAndGet();
        lastPid = p.pid();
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
                }
            }
        };
        reply.send(kind + "\n" + params + "\n" + (testSpec.isEmpty() ? "" : SwingHelperMain.enc(testSpec)) + "\n" + (shot.isEmpty() ? "" : SwingHelperMain.enc(shot)));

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
        }
    }

    private static void fail(String kind, String what, Throwable t) {
        lastFailure = kind + ": " + what;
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

    /** the RTM mod jar (dev: class / resource dirs); the helper only loads Minecraft-free classes from it */
    private static String classPath() {
        List<String> paths = new ArrayList<>();
        try {
            FabricLoader.getInstance().getModContainer(RTMCore.MODID).ifPresent(mc -> {
                for (Path p : mc.getOrigin().getPaths()) {
                    if (Files.exists(p)) paths.add(p.toAbsolutePath().toString());
                }
            });
        } catch (RuntimeException e) {
            // nested / non-path origin: use the code source below
            paths.clear();
        }
        if (paths.isEmpty()) {
            try {
                paths.add(Path.of(SwingHelperMain.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
            } catch (Exception e) {
                throw new IllegalStateException("RTM jar location unknown", e);
            }
        }
        return String.join(File.pathSeparator, paths);
    }
}
