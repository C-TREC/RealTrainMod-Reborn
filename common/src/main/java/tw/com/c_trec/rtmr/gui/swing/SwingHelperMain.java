package tw.com.c_trec.rtmr.gui.swing;

import jp.ngt.rtm.gui.DataMapEditor;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * the Swing helper process. On macOS AWT and GLFW both need the AppKit main thread, so the game client stays
 * headless and cannot open the 1.12 Swing windows itself; {@link tw.com.c_trec.rtmr.gui.SwingHelperClient} starts this class
 * in a second JVM (the same java binary, the class path of SwingHelperClient#classPath) and talks to it over stdin / stdout. Only
 * Minecraft-free classes are loaded here ({@link SwingWindows}, {@link DataMapEditor}).
 * <p>
 * Protocol (UTF-8 lines, strings as Base64 tokens, see {@link #enc}):
 * <pre>
 * game -> helper: kind ("color" | "datamap" | "font"), parameter tokens; later "FRONT", "CHECKED &lt;id&gt; &lt;0|1&gt;"
 * helper -> game: "@rtm READY", "@rtm COLOR &lt;rgb&gt;", "@rtm CHECK &lt;id&gt; &lt;key&gt; &lt;value&gt;", "@rtm OK &lt;tokens&gt;",
 *                 "@rtm LOG &lt;text&gt;", "@rtm CLOSED" (then exit)
 * </pre>
 * The helper exits when its window closes, when stdin reaches EOF or when the game process is gone.
 */
public final class SwingHelperMain {
    private static PrintStream out;
    private static final Map<Integer, CompletableFuture<Boolean>> PENDING = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT_ID = new AtomicInteger();
    private static volatile Window window;

    private SwingHelperMain() {
    }

    public static String enc(String s) {
        return s.isEmpty() ? "_" : Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    public static String dec(String s) {
        return s.equals("_") ? "" : new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }

    public static String[] decAll(String line) {
        if (line == null || line.isBlank()) return new String[0];
        String[] t = line.trim().split(" ");
        for (int i = 0; i < t.length; ++i) t[i] = dec(t[i]);
        return t;
    }

    private static synchronized void send(String line) {
        out.println("@rtm " + line);
        out.flush();
    }

    public static void main(String[] args) throws Exception {
        out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        System.setOut(System.err); // keep stdout for the protocol
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String kind = in.readLine();
        String[] params = decAll(in.readLine());
        if (kind == null) System.exit(2);

        Thread reader = new Thread(() -> readCommands(in), "rtm swing helper stdin");
        reader.setDaemon(true);
        reader.start();
        Thread watchdog = new Thread(SwingHelperMain::watchParent, "rtm swing helper watchdog");
        watchdog.setDaemon(true);
        watchdog.start();

        SwingUtilities.invokeAndWait(() -> {
            JFrame frame = switch (kind) {
                case "color" -> SwingWindows.openColorChooser(Integer.parseInt(params[0]), rgb -> send("COLOR " + rgb));
                case "font" -> SwingWindows.openFontList(params[0], true, name -> send("OK " + enc(name)));
                case "datamap" -> openDataMap(params);
                default -> null;
            };
            if (frame == null) {
                System.exit(2);
            }
            window = frame;
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent e) {
                    send("CLOSED");
                    System.exit(0);
                }
            });
            frame.toFront();
            send("READY");
        });
    }

    /** params: scale, rows, then per row key, type, data, suggestion count, suggestions */
    private static JFrame openDataMap(String[] p) {
        int scale = Integer.parseInt(p[0]);
        int n = Integer.parseInt(p[1]);
        String[][] rows = new String[n][];
        String[][] sug = new String[n][];
        int i = 2;
        for (int r = 0; r < n; ++r) {
            rows[r] = new String[]{p[i], p[i + 1], p[i + 2]};
            int m = Integer.parseInt(p[i + 3]);
            i += 4;
            sug[r] = new String[m];
            System.arraycopy(p, i, sug[r], 0, m);
            i += m;
        }
        return new DataMapEditor(scale, rows, sug, SwingHelperMain::checkRemote, result -> {
            StringBuilder sb = new StringBuilder("OK ").append(result.length);
            for (String[] row : result) {
                for (String s : row) sb.append(' ').append(enc(s));
            }
            send(sb.toString());
        });
    }

    /** the DataFormatter filter lives in the game: ask it (1.12 checked in setValueAt); no answer in 3 s = accepted */
    private static boolean checkRemote(String key, Object value) {
        int id = NEXT_ID.incrementAndGet();
        CompletableFuture<Boolean> f = new CompletableFuture<>();
        PENDING.put(id, f);
        send("CHECK " + id + " " + enc(key) + " " + enc(String.valueOf(value)));
        try {
            return f.get(3L, TimeUnit.SECONDS);
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            return true;
        } finally {
            PENDING.remove(id);
        }
    }

    private static void readCommands(BufferedReader in) {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                String[] t = line.trim().split(" ");
                if (t[0].equals("FRONT")) {
                    SwingUtilities.invokeLater(() -> {
                        Window w = window;
                        if (w != null) {
                            if (w instanceof Frame f) f.setState(Frame.NORMAL);
                            w.toFront();
                            w.requestFocus();
                        }
                    });
                } else if (t[0].equals("CHECKED") && t.length == 3) {
                    CompletableFuture<Boolean> f = PENDING.get(Integer.parseInt(t[1]));
                    if (f != null) f.complete(t[2].equals("1"));
                } else if (t[0].equals("CLOSE")) {
                    break;
                }
            }
        } catch (IOException ignored) {
            // the pipe broke: the game is gone, as when it closes the pipe
        }
        // the game closed the pipe (exited or cancelled us)
        System.exit(0);
    }

    private static void watchParent() {
        ProcessHandle parent = ProcessHandle.current().parent().orElse(null);
        while (true) {
            try {
                Thread.sleep(2000L);
            } catch (InterruptedException e) {
                return;
            }
            if (parent == null || !parent.isAlive()) {
                System.exit(0);
            }
        }
    }

    /** the parameter tokens of a DataMap editor */
    public static String dataMapParams(int scale, String[][] rows, String[][] sug) {
        List<String> t = new ArrayList<>();
        t.add(String.valueOf(scale));
        t.add(String.valueOf(rows.length));
        for (int r = 0; r < rows.length; ++r) {
            t.add(rows[r][0]);
            t.add(rows[r][1]);
            t.add(rows[r][2]);
            String[] s = sug[r] == null ? new String[0] : sug[r];
            t.add(String.valueOf(s.length));
            for (String x : s) t.add(x);
        }
        return tokens(t);
    }

    public static String tokens(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (String v : values) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(enc(v));
        }
        return sb.toString();
    }
}
