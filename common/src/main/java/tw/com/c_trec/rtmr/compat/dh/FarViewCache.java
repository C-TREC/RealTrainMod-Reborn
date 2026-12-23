package tw.com.c_trec.rtmr.compat.dh;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import tw.com.c_trec.rtmr.compat.dh.FarModelCapture.Box;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * What the far view knows of a world, kept on the client's disk between visits (Distant Horizons keeps its own LODs,
 * not RTMR's): the models of each chunk (FarModels, as boxes and as simplified triangles: FarMeshes) and the colours
 * of the rails from above (RailFarViewBlocks).
 * One file per server (or single player world) and dimension: {@code <game dir>/rtm-cache/farview/<world>/<dimension>.dat}.
 * Read when the client enters a level, written (in the background) a minute after a change and when it leaves.
 */
@Environment(EnvType.CLIENT)
final class FarViewCache {
    /** 2: with the models' triangles (FarMeshes); 1 still read */
    private static final int VERSION = 2;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RTM far view cache");
        t.setDaemon(true);
        return t;
    });

    record Data(Map<String, List<Box>> models, Map<Long, Map<Long, String>> chunks, Map<Long, Integer> colours,
                Map<String, FarMesh[]> meshes) {
    }

    private FarViewCache() {
    }

    /** the file of {@code level}, null when the world cannot be named */
    static File file(ClientLevel level) {
        Minecraft mc = Minecraft.getInstance();
        String world;
        if (mc.getSingleplayerServer() != null) {
            world = "sp_" + mc.getSingleplayerServer().getWorldData().getLevelName();
        } else {
            ServerData sd = mc.getCurrentServer();
            if (sd == null) return null;
            world = "mp_" + sd.ip;
        }
        String dim = level.dimension().location().toString();
        return new File(new File(new File(mc.gameDirectory, "rtm-cache/farview"), safe(world)), safe(dim) + ".dat");
    }

    private static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9._\\-]", "_");
    }

    static Data read(File f) {
        Data d = new Data(new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>());
        if (f == null || !f.isFile()) return d;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(f))))) {
            int version = in.readInt();
            if (version != 1 && version != VERSION) return d;
            int nm = in.readInt();
            List<String> keys = new ArrayList<>(nm);
            for (int i = 0; i < nm; ++i) {
                byte[] kb = new byte[in.readInt()];
                in.readFully(kb);
                String key = new String(kb, StandardCharsets.UTF_8);
                int nb = in.readInt();
                List<Box> boxes = new ArrayList<>(nb);
                for (int j = 0; j < nb; ++j) {
                    boxes.add(new Box(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readInt()));
                }
                keys.add(key);
                d.models.put(key, boxes);
            }
            int nc = in.readInt();
            for (int i = 0; i < nc; ++i) {
                long chunk = in.readLong();
                int n = in.readInt();
                Map<Long, String> m = new HashMap<>();
                for (int j = 0; j < n; ++j) {
                    long pos = in.readLong();
                    int k = in.readInt();
                    if (k >= 0 && k < keys.size()) m.put(pos, keys.get(k));
                }
                d.chunks.put(chunk, m);
            }
            int nr = in.readInt();
            for (int i = 0; i < nr; ++i) d.colours.put(in.readLong(), in.readInt());
            if (version >= 2) {
                int nt = in.readInt();
                for (int i = 0; i < nt; ++i) {
                    byte[] kb = new byte[in.readInt()];
                    in.readFully(kb);
                    FarMesh[] lod = {FarMesh.read(in), FarMesh.read(in)};
                    d.meshes.put(new String(kb, StandardCharsets.UTF_8), lod);
                }
            }
        } catch (IOException | RuntimeException e) {
            RTMCore.LOGGER.warn("[RTM] far view cache {} could not be read, starting anew", f, e);
            return new Data(new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>());
        }
        return d;
    }

    /** writes a copy of the data in the background */
    static void writeLater(File f, Data d) {
        if (f == null) return;
        IO.execute(() -> write(f, d));
    }

    private static void write(File f, Data d) {
        File tmp = new File(f.getPath() + ".tmp");
        try {
            Files.createDirectories(f.getParentFile().toPath());
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(tmp))))) {
                out.writeInt(VERSION);
                Map<String, Integer> index = new HashMap<>();
                out.writeInt(d.models.size());
                for (Map.Entry<String, List<Box>> e : d.models.entrySet()) {
                    index.put(e.getKey(), index.size());
                    byte[] kb = e.getKey().getBytes(StandardCharsets.UTF_8);
                    out.writeInt(kb.length);
                    out.write(kb);
                    out.writeInt(e.getValue().size());
                    for (Box b : e.getValue()) {
                        out.writeFloat(b.x0());
                        out.writeFloat(b.y0());
                        out.writeFloat(b.z0());
                        out.writeFloat(b.x1());
                        out.writeFloat(b.y1());
                        out.writeFloat(b.z1());
                        out.writeInt(b.argb());
                    }
                }
                out.writeInt(d.chunks.size());
                for (Map.Entry<Long, Map<Long, String>> e : d.chunks.entrySet()) {
                    out.writeLong(e.getKey());
                    out.writeInt(e.getValue().size());
                    for (Map.Entry<Long, String> m : e.getValue().entrySet()) {
                        out.writeLong(m.getKey());
                        out.writeInt(index.getOrDefault(m.getValue(), -1));
                    }
                }
                out.writeInt(d.colours.size());
                for (Map.Entry<Long, Integer> e : d.colours.entrySet()) {
                    out.writeLong(e.getKey());
                    out.writeInt(e.getValue());
                }
                out.writeInt(d.meshes.size());
                for (Map.Entry<String, FarMesh[]> e : d.meshes.entrySet()) {
                    byte[] kb = e.getKey().getBytes(StandardCharsets.UTF_8);
                    out.writeInt(kb.length);
                    out.write(kb);
                    e.getValue()[0].write(out);
                    e.getValue()[1].write(out);
                }
            }
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | RuntimeException e) {
            RTMCore.LOGGER.warn("[RTM] far view cache {} could not be written", f, e);
        }
    }
}
