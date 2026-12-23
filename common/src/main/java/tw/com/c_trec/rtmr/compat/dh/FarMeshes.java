package tw.com.c_trec.rtmr.compat.dh;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The RTM models of the far view as their own (simplified) triangles, drawn by RTMR into Distant Horizons' far view
 * (DhFarMeshDraw: DH's colour and depth textures and matrices, before DH's fog, so the models are hidden by far terrain
 * and fogged like it). Each kind of model is taken once as triangles (FarMeshCapture) and simplified in the background
 * at two levels (FarMeshSimplify): {@link #LOD1} near (up to {@link #LOD1_BLOCKS}), {@link #LOD2} farther. Each chunk
 * gets one vertex buffer per level with all its models. Chunks within the normal render distance are not drawn (the
 * real models are). Where this cannot draw (a shader pack, DH not drawing), the DH boxes of DhFarModels show instead.
 * Client, render thread (simplification on background threads).
 */
@Environment(EnvType.CLIENT)
public final class FarMeshes {
    static final int LOD1 = 0, LOD2 = 1;
    /** shape kept within (blocks) at each level; triangles at most */
    private static final float[] TOLERANCE = {0.2F, 0.8F};
    private static final int[] MAX_TRIS = {20_000, 3_000};
    /** level 1 up to this distance (blocks), level 2 beyond */
    static final double LOD1_BLOCKS = 512.0D;
    /** bytes per vertex: x y z float, r g b a byte, normal x y z byte + pad */
    private static final int STRIDE = 20;

    /** each kind of model at both levels (absent: not taken yet; being simplified: {@link #PENDING}) */
    private static final Map<String, FarMesh[]> MESHES = new HashMap<>();
    private static final Set<String> PENDING = new HashSet<>();
    /**
     * kinds whose triangles could not be taken (nothing came through: a renderer this cannot follow): not tried again in
     * this session; the chunks with them keep the DH boxes
     */
    private static final Set<String> FAILED = new HashSet<>();
    private static final ConcurrentLinkedQueue<Object[]> DONE = new ConcurrentLinkedQueue<>();
    /** per chunk: GPU buffers of both levels (null = to build) */
    private static final Map<Long, Chunk> CHUNKS = new HashMap<>();
    /** the buffers of each kind drawn on its own (cars) */
    private static final Map<String, Chunk> KINDS = new HashMap<>();
    /** the chunk contents (FarModels' map, block -> kind), kept for rebuilding */
    private static final Map<Long, Map<Long, String>> CONTENT = new HashMap<>();
    /** the last frame that drew (System.nanoTime), 0 = never: DhFarModels shows boxes while this does not draw */
    static volatile long drewAt;
    /** kinds simplified so far: FarModels writes the far view cache again when this grows */
    static int simplified;
    private static boolean errorLogged;
    private static int program = -1, uMvp, uOff, uLight, uModel;
    private static final float[] IDENTITY = new Matrix4f().get(new float[16]);
    private static int fbo = -1, fboColour = -1, fboDepth = -1;

    private FarMeshes() {
    }

    private static final class Chunk {
        final int[] vao = {0, 0}, vbo = {0, 0}, count = {0, 0};
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        boolean built;

        void free() {
            for (int i = 0; i < 2; ++i) {
                if (this.vao[i] != 0) GL30.glDeleteVertexArrays(this.vao[i]);
                if (this.vbo[i] != 0) GL15.glDeleteBuffers(this.vbo[i]);
                this.vao[i] = this.vbo[i] = this.count[i] = 0;
            }
            this.built = false;
        }
    }

    /** a kind of model was taken as triangles: simplified in the background */
    static void taken(String key, FarMesh full) {
        if (MESHES.containsKey(key) || !PENDING.add(key)) return;
        if (full.isEmpty()) {
            PENDING.remove(key);
            FAILED.add(key);
            return;
        }
        Util.backgroundExecutor().execute(() -> {
            FarMesh[] lod = new FarMesh[2];
            try {
                lod[LOD1] = FarMeshSimplify.simplify(full, TOLERANCE[LOD1], MAX_TRIS[LOD1]);
                lod[LOD2] = FarMeshSimplify.simplify(lod[LOD1], TOLERANCE[LOD2], MAX_TRIS[LOD2]);
            } catch (RuntimeException e) {
                lod[LOD1] = lod[LOD2] = FarMesh.EMPTY;
                RTMCore.LOGGER.warn("[RTM] far view: a model could not be simplified", e);
            }
            DONE.add(new Object[]{key, lod});
        });
    }

    /** a kind of model known with its levels already (far view cache) */
    static void known(String key, FarMesh[] lod) {
        MESHES.put(key, lod);
    }

    static boolean has(String key) {
        return MESHES.containsKey(key) || PENDING.contains(key) || FAILED.contains(key);
    }

    static FarMesh[] levels(String key) {
        return MESHES.get(key);
    }

    static Map<String, FarMesh[]> all() {
        return MESHES;
    }

    /** a chunk's models changed (or became known) */
    static void chunkChanged(long chunk, Map<Long, String> content) {
        Chunk c = content.isEmpty() ? CHUNKS.remove(chunk) : CHUNKS.get(chunk);
        if (c != null) c.free();
        if (content.isEmpty()) CONTENT.remove(chunk);
        else CONTENT.put(chunk, content);
    }

    /**
     * this chunk is drawn by this (not by DH boxes): every model of it has its levels (or draws nothing) and the chunk is
     * built
     */
    static boolean covers(long chunk) {
        Chunk c = CHUNKS.get(chunk);
        return c != null && c.built && System.nanoTime() - drewAt < 1_000_000_000L;
    }

    static void clear() {
        for (Chunk c : CHUNKS.values()) c.free();
        CHUNKS.clear();
        for (Chunk c : KINDS.values()) c.free();
        KINDS.clear();
        CONTENT.clear();
        MESHES.clear();
        PENDING.clear();
        FAILED.clear();
        DONE.clear();
        drewAt = 0L;
    }

    /** render thread, each frame: simplified models arrive, chunks waiting for them are built */
    static void frame() {
        Object[] d;
        Set<String> arrived = new HashSet<>();
        while ((d = DONE.poll()) != null) {
            String key = (String) d[0];
            PENDING.remove(key);
            MESHES.put(key, (FarMesh[]) d[1]);
            arrived.add(key);
            simplified++;
        }
        if (!arrived.isEmpty()) {
            for (Map.Entry<Long, Map<Long, String>> e : CONTENT.entrySet()) {
                for (String k : e.getValue().values()) {
                    if (arrived.contains(k)) {
                        Chunk c = CHUNKS.get(e.getKey());
                        if (c != null) c.free();
                        break;
                    }
                }
            }
        }
    }

    private static Chunk chunk(long key) {
        Chunk c = CHUNKS.get(key);
        if (c != null && c.built) return c;
        Map<Long, String> content = CONTENT.get(key);
        if (content == null || content.isEmpty()) return null;
        for (String k : content.values()) if (!MESHES.containsKey(k)) return null; // not all simplified yet
        if (c == null) CHUNKS.put(key, c = new Chunk());
        int cx = ChunkPos.getX(key) << 4, cz = ChunkPos.getZ(key) << 4;
        for (int lvl = 0; lvl < 2; ++lvl) {
            int tris = 0;
            for (String k : content.values()) tris += MESHES.get(k)[lvl].triangles();
            if (tris == 0) continue;
            ByteBuffer buf = MemoryUtil.memAlloc(tris * 3 * STRIDE);
            try {
                for (Map.Entry<Long, String> e : content.entrySet()) {
                    FarMesh m = MESHES.get(e.getValue())[lvl];
                    float ox = BlockPos.getX(e.getKey()) - cx, oy = BlockPos.getY(e.getKey()), oz = BlockPos.getZ(e.getKey()) - cz;
                    put(buf, m, ox, oy, oz, c);
                }
                upload(c, lvl, buf, tris);
            } finally {
                MemoryUtil.memFree(buf);
            }
        }
        c.built = true;
        return c;
    }

    private static void upload(Chunk c, int lvl, ByteBuffer buf, int tris) {
        buf.flip();
        c.vao[lvl] = GL30.glGenVertexArrays();
        c.vbo[lvl] = GL15.glGenBuffers();
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING), prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        GL30.glBindVertexArray(c.vao[lvl]);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, c.vbo[lvl]);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, STRIDE, 0L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 4, GL11.GL_UNSIGNED_BYTE, true, STRIDE, 12L);
        GL20.glEnableVertexAttribArray(2);
        GL20.glVertexAttribPointer(2, 3, GL11.GL_BYTE, true, STRIDE, 16L);
        GL30.glBindVertexArray(prevVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevVbo);
        c.count[lvl] = tris * 3;
    }

    /** the buffers of one kind of model alone (cars: drawn turned, one at a time), null while it has no levels yet */
    private static Chunk kind(String key) {
        Chunk c = KINDS.get(key);
        if (c != null) return c;
        FarMesh[] lod = MESHES.get(key);
        if (lod == null) return null;
        KINDS.put(key, c = new Chunk());
        for (int lvl = 0; lvl < 2; ++lvl) {
            int tris = lod[lvl].triangles();
            if (tris == 0) continue;
            ByteBuffer buf = MemoryUtil.memAlloc(tris * 3 * STRIDE);
            try {
                put(buf, lod[lvl], 0.0F, 0.0F, 0.0F, c);
                upload(c, lvl, buf, tris);
            } finally {
                MemoryUtil.memFree(buf);
            }
        }
        c.built = true;
        return c;
    }

    private static void put(ByteBuffer buf, FarMesh m, float ox, float oy, float oz, Chunk c) {
        float[] p = m.xyz;
        for (int t = 0; t < m.triangles(); ++t) {
            int o = t * 9;
            float ux = p[o + 3] - p[o], uy = p[o + 4] - p[o + 1], uz = p[o + 5] - p[o + 2];
            float vx = p[o + 6] - p[o], vy = p[o + 7] - p[o + 1], vz = p[o + 8] - p[o + 2];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l > 0.0F) {
                nx /= l;
                ny /= l;
                nz /= l;
            }
            int rgb = m.rgb[t];
            for (int k = 0; k < 3; ++k) {
                float y = p[o + k * 3 + 1] + oy;
                buf.putFloat(p[o + k * 3] + ox).putFloat(y).putFloat(p[o + k * 3 + 2] + oz);
                buf.put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) 0xFF);
                buf.put((byte) Math.round(nx * 127.0F)).put((byte) Math.round(ny * 127.0F)).put((byte) Math.round(nz * 127.0F)).put((byte) 0);
                c.minY = Math.min(c.minY, y);
                c.maxY = Math.max(c.maxY, y);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------- drawing

    /**
     * draws the far chunks into DH's far view: {@code colourTex} / {@code depthTex} DH's textures, {@code proj} and
     * {@code view} DH's matrices (camera at the origin), {@code reverseZ} DH's depth direction. False when it could not.
     */
    static boolean draw(int colourTex, int depthTex, Matrix4f proj, Matrix4f view, boolean reverseZ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            drewAt = System.nanoTime();
            return true;
        }
        if (program == 0) return false; // could not be made
        int prevFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int[] vp = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE), blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        try {
            if (program < 0 && !makeProgram()) return false;
            if (!framebuffer(colourTex, depthTex)) return false;
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            GL11.glViewport(0, 0, texW, texH);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(reverseZ ? GL11.GL_GEQUAL : GL11.GL_LEQUAL);
            GL11.glDepthMask(true);
            GL11.glDisable(GL11.GL_CULL_FACE); // RTM models have one-sided planes seen from both sides
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL20.glUseProgram(program);
            Matrix4f mvp = new Matrix4f(proj).mul(view);
            float[] m = new float[16];
            mvp.get(m);
            GL20.glUniformMatrix4fv(uMvp, false, m);
            GL20.glUniform1f(uLight, light(mc));
            GL20.glUniformMatrix4fv(uModel, false, IDENTITY);
            net.minecraft.world.phys.Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            int r = mc.options.getEffectiveRenderDistance();
            int pcx = Mth.floorDiv((int) Math.floor(cam.x), 16), pcz = Mth.floorDiv((int) Math.floor(cam.z), 16);
            int built = 0;
            Vector4f v = new Vector4f();
            for (long key : CONTENT.keySet()) {
                int cx = ChunkPos.getX(key), cz = ChunkPos.getZ(key);
                // nearer the real models; the last ring of the render distance too (vanilla draws its models only where
                // the chunk is built: where it does, they hide these, DH's view being behind vanilla's)
                if (Math.max(Math.abs(cx - pcx), Math.abs(cz - pcz)) < r) continue;
                Chunk c = CHUNKS.get(key);
                if (c == null || !c.built) {
                    if (built >= 8) continue; // a few per frame
                    built++;
                    c = chunk(key);
                    if (c == null) continue;
                }
                double ox = (cx << 4) - cam.x, oz = (cz << 4) - cam.z;
                if (outside(mvp, (float) ox, c.minY - (float) cam.y, (float) oz, (float) ox + 16.0F, c.maxY - (float) cam.y, (float) oz + 16.0F, v)) continue;
                double dist = Math.sqrt((ox + 8.0D) * (ox + 8.0D) + (oz + 8.0D) * (oz + 8.0D));
                int lvl = dist <= LOD1_BLOCKS ? LOD1 : LOD2;
                if (c.count[lvl] == 0) continue;
                GL20.glUniform3f(uOff, (float) ox, (float) -cam.y, (float) oz);
                GL30.glBindVertexArray(c.vao[lvl]);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, c.count[lvl]);
            }
            // cars: each kind's buffers, turned as the car is
            float[] mm = new float[16];
            Matrix4f model = new Matrix4f();
            GL20.glUniform3f(uOff, 0.0F, 0.0F, 0.0F);
            FarTrains.forEach(mc.getFrameTime(), (kind, x, y, z, yaw, pitch, roll, lift) -> {
                Chunk k = kind(kind);
                if (k == null) return;
                float dx = (float) (x - cam.x), dy = (float) (y - cam.y), dz = (float) (z - cam.z);
                int lvl = dx * dx + dz * dz <= LOD1_BLOCKS * LOD1_BLOCKS ? LOD1 : LOD2;
                if (k.count[lvl] == 0 || outside(mvp, dx - 32.0F, dy - 8.0F, dz - 32.0F, dx + 32.0F, dy + 12.0F, dz + 32.0F, v)) return;
                // as RenderVehicleBase: up by the lift, then yaw, pitch, roll (the triangles were taken with the lift)
                model.identity().translate(dx, dy + lift, dz).rotateY((float) Math.toRadians(yaw)).rotateX((float) Math.toRadians(-pitch))
                        .rotateZ((float) Math.toRadians(roll)).translate(0.0F, -lift, 0.0F);
                GL20.glUniformMatrix4fv(uModel, false, model.get(mm));
                GL30.glBindVertexArray(k.vao[lvl]);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, k.count[lvl]);
            });
            drewAt = System.nanoTime();
            return true;
        } catch (RuntimeException e) {
            if (!errorLogged) {
                errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: models could not be drawn into Distant Horizons' view (reported once)", e);
            }
            return false;
        } finally {
            GL30.glBindVertexArray(prevVao);
            GL20.glUseProgram(prevProgram);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevFbo);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GL11.glViewport(vp[0], vp[1], vp[2], vp[3]);
            set(GL11.GL_DEPTH_TEST, depthTest);
            set(GL11.GL_CULL_FACE, cull);
            set(GL11.GL_BLEND, blend);
            set(GL11.GL_SCISSOR_TEST, scissor);
            GL11.glDepthFunc(depthFunc);
            GL11.glDepthMask(depthMask);
        }
    }

    private static final class Mth {
        static int floorDiv(int a, int b) {
            return Math.floorDiv(a, b);
        }
    }

    private static void set(int cap, boolean on) {
        if (on) GL11.glEnable(cap);
        else GL11.glDisable(cap);
    }

    /** the box (relative to the camera) is entirely outside one plane of the view */
    private static boolean outside(Matrix4f mvp, float x0, float y0, float z0, float x1, float y1, float z1, Vector4f v) {
        int out = 0x3F;
        for (int i = 0; i < 8; ++i) {
            v.set((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1, 1.0F);
            mvp.transform(v);
            int o = 0;
            if (v.x < -v.w) o |= 1;
            if (v.x > v.w) o |= 2;
            if (v.y < -v.w) o |= 4;
            if (v.y > v.w) o |= 8;
            if (v.w <= 0.0F) o |= 16;
            out &= o;
            if (out == 0) return false;
        }
        return out != 0;
    }

    /** daylight on the models: the level's sky brightness */
    private static float light(Minecraft mc) {
        float sky = mc.level.getSkyDarken(1.0F); // 0.2 night .. 1 day
        return Math.max(0.25F, Math.min(1.0F, sky));
    }

    private static int texW, texH;

    private static boolean framebuffer(int colourTex, int depthTex) {
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthTex);
        texW = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        texH = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
        if (texW <= 0 || texH <= 0) return false;
        if (fbo < 0) fbo = GL30.glGenFramebuffers();
        if (fboColour == colourTex && fboDepth == depthTex) return true;
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colourTex, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depthTex, 0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            if (!errorLogged) {
                errorLogged = true;
                RTMCore.LOGGER.warn("[RTM] far view: Distant Horizons' textures cannot be drawn into (framebuffer status {})", status);
            }
            fboColour = fboDepth = -1;
            return false;
        }
        fboColour = colourTex;
        fboDepth = depthTex;
        return true;
    }

    private static final String VERT = """
            #version 150
            in vec3 aPos;
            in vec4 aCol;
            in vec3 aNrm;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            uniform vec3 uOff;
            uniform float uLight;
            out vec4 vCol;
            void main() {
                gl_Position = uMvp * (uModel * vec4(aPos, 1.0) + vec4(uOff, 0.0));
                vec3 n = mat3(uModel) * aNrm;
                float s = min(1.0, 0.6 * n.x * n.x + 0.8 * n.z * n.z + (n.y > 0.0 ? 1.0 : 0.5) * n.y * n.y);
                vCol = vec4(aCol.rgb * s * uLight, 1.0);
            }
            """;
    private static final String FRAG = """
            #version 150
            in vec4 vCol;
            out vec4 fragColor;
            void main() {
                fragColor = vCol;
            }
            """;

    private static boolean makeProgram() {
        int vs = shader(GL20.GL_VERTEX_SHADER, VERT), fs = shader(GL20.GL_FRAGMENT_SHADER, FRAG);
        if (vs == 0 || fs == 0) {
            program = 0;
            return false;
        }
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, vs);
        GL20.glAttachShader(p, fs);
        GL20.glBindAttribLocation(p, 0, "aPos");
        GL20.glBindAttribLocation(p, 1, "aCol");
        GL20.glBindAttribLocation(p, 2, "aNrm");
        GL30.glBindFragDataLocation(p, 0, "fragColor");
        GL20.glLinkProgram(p);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) {
            RTMCore.LOGGER.warn("[RTM] far view: shader could not be linked: {}", GL20.glGetProgramInfoLog(p));
            GL20.glDeleteProgram(p);
            program = 0;
            return false;
        }
        uMvp = GL20.glGetUniformLocation(p, "uMvp");
        uOff = GL20.glGetUniformLocation(p, "uOff");
        uLight = GL20.glGetUniformLocation(p, "uLight");
        uModel = GL20.glGetUniformLocation(p, "uModel");
        program = p;
        return true;
    }

    private static int shader(int type, String src) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) {
            RTMCore.LOGGER.warn("[RTM] far view: shader could not be compiled: {}", GL20.glGetShaderInfoLog(s));
            GL20.glDeleteShader(s);
            return 0;
        }
        return s;
    }

    /** the triangles were drawn into DH's view in the last second (else DH boxes show) */
    static boolean drawing() {
        return System.nanoTime() - drewAt < 1_000_000_000L;
    }

    static Iterator<Long> chunkKeys() {
        return CONTENT.keySet().iterator();
    }
}
