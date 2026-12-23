package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jp.ngt.ngtlib.io.FileType;
import jp.ngt.ngtlib.renderer.model.Face;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.Material;
import jp.ngt.ngtlib.renderer.model.ModelFormatException;
import jp.ngt.ngtlib.renderer.model.PolygonModel;
import jp.ngt.ngtlib.renderer.model.TextureCoordinate;
import jp.ngt.ngtlib.renderer.model.VecAccuracy;
import jp.ngt.ngtlib.renderer.model.Vertex;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * A Blockbench project file (.bbmodel) as an RTM polygon model: the geometry Blockbench shows, read the way Blockbench
 * 5.2 builds its preview (cube corners, inflate / stretch, java_block rescale, box UV layout and its inset, face UV
 * rotation, quad vertex order of meshes, euler order ZYX, group transforms of the bone-rig formats).
 * <p>
 * Groups: an element belongs to the RTM group named like its innermost Blockbench group (an element outside every
 * group: its own name); groups of the same name are one RTM group, so a script's {@code Parts("door")} draws all of
 * them. Static rotations of groups and elements are applied to the vertices. Locators, null objects and the other
 * non-geometry elements are left out, as are elements and groups with export off.
 * <p>
 * Coordinates: 16 Blockbench pixels are one block; java_block models are moved by -8 on x and z (their block spans
 * 0..16); then the model is turned by {@link #DEFAULT_ROTATION} (Blockbench models face north, -Z, RTM models face +Z)
 * or by the {@code bbmodelRotation} of the model json (degrees about x, y, z, applied x first, then y, then z).
 * <p>
 * Textures: one material per Blockbench texture, named like the texture; the PNG embedded in the file is registered
 * ({@link BBModelTextures}) and used unless the json {@code textures} names one (see BBModelTextures#resolve).
 * Group pivots (origins) are kept for scripts ({@link tw.com.c_trec.rtmr.api.model.BBModels#pivot}).
 */
@Environment(EnvType.CLIENT)
public final class BBModel extends PolygonModel {
    /** Blockbench front (-Z) to RTM front (+Z) */
    public static final float[] DEFAULT_ROTATION = {0.0F, 180.0F, 0.0F};
    /** load key suffix carrying the json rotation (ModelObject -> ModelPackManager#loadModel0) */
    public static final String ROTATION_KEY = "#bbrot:";

    private static final Set<String> SINGLE_TEXTURE_FORMATS = Set.of("modded_entity", "skin", "bedrock", "bedrock_old");
    private static final Set<String> PER_TEXTURE_UV_FORMATS = Set.of("free", "optifine_entity", "image");
    private static final String[] FACE_ORDER = {"east", "west", "up", "down", "south", "north"};
    /** box UV faces are drawn this many texture pixels inside their rectangle (Blockbench updateUV) */
    private static final double BOX_UV_INSET = 0.015625;

    private final Map<String, Material> materials = new LinkedHashMap<>();
    /** per material id: the embedded texture's location ("rtm:bbmodel/...") or null */
    private String[] embeddedTextures = new String[0];
    /** material ids some face is drawn with (single-texture formats: only the default texture) */
    private final java.util.BitSet usedMaterials = new java.util.BitSet();
    /** group name -> origin in model coordinates (first group of the name) */
    private final Map<String, float[]> pivots = new HashMap<>();

    // parse state
    private String format;
    private boolean boneRig, singleTexture, perTextureUv, projectBoxUv;
    private double resolutionW = 16.0, resolutionH = 16.0;
    private double[] texUvW, texUvH;
    private int defaultTexture;
    /** Blockbench pixels to model coordinates (blocks, RTM orientation) */
    Affine conversion;
    private final Map<String, GroupObject> groupsByName = new LinkedHashMap<>();

    // animation (bone-rig formats): the groups as bones, the locators, the animations of the file
    /** the bones in outliner order (a parent before its children) */
    final java.util.List<Bone> bones = new java.util.ArrayList<>();
    private final Map<String, Integer> boneByName = new HashMap<>(), boneByLowerName = new HashMap<>();
    final java.util.List<Locator> locators = new java.util.ArrayList<>();
    private java.util.List<BBAnimation> animations = java.util.List.of();
    /** Blockbench "variable placeholders" (animation_variable_placeholders): preview values of variables / queries */
    private String placeholders = "";
    /** the bone the walk is in (-1: none) */
    private int curBone = -1;

    /** a Blockbench group of a bone-rig format: its rest transform in Blockbench pixels */
    static final class Bone {
        final String name, uuid;
        final int parent;
        /** origin (pivot) and rotation (degrees) as in the file */
        final double[] origin, rotation;
        /** the group's frame at rest: parent frame * translate(origin - parent origin) * rotate(rotation) */
        final Affine rest;

        Bone(String name, String uuid, int parent, double[] origin, double[] rotation, Affine rest) {
            this.name = name;
            this.uuid = uuid;
            this.parent = parent;
            this.origin = origin;
            this.rotation = rotation;
            this.rest = rest;
        }
    }

    /** a locator (effects are placed there): its bone and its position in Blockbench pixels */
    static final class Locator {
        final String name;
        final int bone;
        final double[] position;

        Locator(String name, int bone, double[] position) {
            this.name = name;
            this.bone = bone;
            this.position = position;
        }
    }

    public BBModel(InputStream[] is, String name, VecAccuracy accuracy, float[] rotation) throws ModelFormatException {
        super(name, GL11.GL_TRIANGLES, accuracy);
        try (Reader reader = new InputStreamReader(is[0], StandardCharsets.UTF_8)) {
            this.parse(JsonParser.parseReader(reader).getAsJsonObject(), rotation != null ? rotation : DEFAULT_ROTATION);
        } catch (IOException | RuntimeException e) {
            throw new ModelFormatException("Can't read Blockbench model " + name + ": " + e, e);
        }
        this.groupObjects.addAll(this.groupsByName.values());
        this.groupsByName.clear();
        for (GroupObject group : this.groupObjects) {
            group.calcVertexNormals(this.accuracy); // PolygonModel(InputStream[], ...) does the same after init
        }
        this.vertices.clear();
    }

    /** the key ModelObject loads a model file under: the json rotation of a .bbmodel appended (null: the default) */
    public static String loadKey(String modelFile, float[] rotation) {
        if (rotation == null || rotation.length < 3 || !FileType.BBMODEL.match(modelFile)) {
            return modelFile;
        }
        return modelFile + ROTATION_KEY + rotation[0] + "," + rotation[1] + "," + rotation[2];
    }

    public static float[] parseRotation(String s) {
        String[] sa = s.split(",");
        float[] r = new float[3];
        for (int i = 0; i < 3 && i < sa.length; ++i) {
            r[i] = Float.parseFloat(sa[i].trim());
        }
        return r;
    }

    /** the origin of the first group of this name, in model coordinates (a copy), or null */
    public float[] getPivot(String group) {
        float[] p = this.pivots.get(group);
        return p == null ? null : p.clone();
    }

    /** the animations in the file (Blockbench "animations"), in file order */
    public java.util.List<BBAnimation> getAnimations() {
        return this.animations;
    }

    /** the file's variable placeholders text (Blockbench preview values), "" if none */
    public String getPlaceholders() {
        return this.placeholders;
    }

    /** whether the model has bones animations can move (groups of a bone-rig format) */
    public boolean hasBones() {
        return !this.bones.isEmpty();
    }

    /** the first bone of the group name (exact, then ignoring case), -1 if none */
    public int boneIndex(String name) {
        Integer i = this.boneByName.get(name);
        if (i == null && name != null) i = this.boneByLowerName.get(name.toLowerCase(java.util.Locale.ROOT));
        return i == null ? -1 : i;
    }

    public String formatName() {
        return this.format;
    }

    public Set<String> getPivotNames() {
        return Collections.unmodifiableSet(this.pivots.keySet());
    }

    /** the embedded texture of the material ("rtm:bbmodel/..."), or null when the file has none for it */
    public String getEmbeddedTexture(int materialId) {
        return materialId >= 0 && materialId < this.embeddedTextures.length ? this.embeddedTextures[materialId] : null;
    }

    /** whether any face is drawn with the material (a texture only listed in the file is not) */
    public boolean isMaterialUsed(int materialId) {
        return materialId >= 0 && this.usedMaterials.get(materialId);
    }

    // ------------------------------------------------------------------ parsing

    private void parse(JsonObject root, float[] rotation) {
        JsonObject meta = obj(root, "meta");
        String version = meta != null ? str(meta, "format_version", str(meta, "format", "0")) : "0";
        this.format = meta != null ? str(meta, "model_format", null) : null;
        if (this.format == null) {
            this.format = meta != null && bool(meta, "bone_rig", false) ? "bedrock_old" : "java_block";
        }
        this.boneRig = !"java_block".equals(this.format) && !"image".equals(this.format);
        this.singleTexture = SINGLE_TEXTURE_FORMATS.contains(this.format);
        this.perTextureUv = PER_TEXTURE_UV_FORMATS.contains(this.format);
        this.projectBoxUv = meta != null && bool(meta, "box_uv", false);
        JsonObject res = obj(root, "resolution");
        if (res != null) {
            this.resolutionW = num(res, "width", 16.0);
            this.resolutionH = num(res, "height", 16.0);
        }

        this.conversion = new Affine();
        this.conversion.rotate(rotation[0], rotation[1], rotation[2]);
        this.conversion.scale(1.0 / 16.0, 1.0 / 16.0, 1.0 / 16.0);
        if ("java_block".equals(this.format)) {
            this.conversion.translate(-8.0, 0.0, -8.0);
        }

        this.animations = BBAnimation.fromBBModel(arr(root, "animations"), this.fileName);
        this.placeholders = str(root, "animation_variable_placeholders", "");
        this.readTextures(root.has("textures") && root.get("textures").isJsonArray() ? root.getAsJsonArray("textures") : new JsonArray());

        // elements by uuid; the old key "cubes" (Blockbench B6 upgrade)
        JsonArray elements = arr(root, "elements");
        if (elements == null) elements = arr(root, "cubes");
        Map<String, JsonObject> elementsByUuid = new LinkedHashMap<>();
        if (elements != null) {
            for (JsonElement e : elements) {
                if (e.isJsonObject()) {
                    JsonObject o = e.getAsJsonObject();
                    elementsByUuid.put(str(o, "uuid", "#" + elementsByUuid.size()), o);
                }
            }
        }
        // old box UV files: shade false meant mirror (format < 4.5)
        if (this.projectBoxUv && compareVersion(version, "4.5") < 0) {
            for (JsonObject o : elementsByUuid.values()) {
                if (o.has("shade") && !bool(o, "shade", true)) o.addProperty("mirror_uv", true);
            }
        }
        // group data stored apart from the outliner (format 5)
        Map<String, JsonObject> groupsByUuid = new HashMap<>();
        JsonArray groups = arr(root, "groups");
        if (groups != null) {
            for (JsonElement g : groups) {
                if (g.isJsonObject()) groupsByUuid.put(str(g.getAsJsonObject(), "uuid", ""), g.getAsJsonObject());
            }
        }
        boolean flipGroupZ = compareVersion(version, "3.2") < 0;

        java.util.Set<String> placed = new java.util.HashSet<>();
        JsonArray outliner = arr(root, "outliner");
        if (outliner != null) {
            this.walk(outliner, null, new Affine(), new double[3], elementsByUuid, groupsByUuid, placed, flipGroupZ);
        }
        // elements the outliner does not list are at the root (Blockbench Outliner.loadJSON)
        for (Map.Entry<String, JsonObject> e : elementsByUuid.entrySet()) {
            if (!placed.contains(e.getKey())) {
                this.curBone = -1;
                this.addElement(e.getValue(), null, new Affine(), new double[3]);
            }
        }
    }

    private void walk(JsonArray nodes, String groupName, Affine parent, double[] parentOrigin, Map<String, JsonObject> elements,
                      Map<String, JsonObject> groups, java.util.Set<String> placed, boolean flipGroupZ) {
        for (JsonElement node : nodes) {
            if (node.isJsonPrimitive()) {
                String uuid = node.getAsString();
                JsonObject el = elements.get(uuid);
                if (el != null && placed.add(uuid)) {
                    this.addElement(el, groupName, parent, parentOrigin);
                }
                continue;
            }
            if (!node.isJsonObject()) continue;
            JsonObject g = node.getAsJsonObject();
            JsonObject data = g.has("name") ? g : groups.getOrDefault(str(g, "uuid", ""), g);
            String name = str(data, "name", groupName);
            double[] origin = vec(data, "origin", 0.0);
            double[] rot = vec(data, "rotation", 0.0);
            if (flipGroupZ) rot[2] = -rot[2];
            boolean export = bool(data, "export", true);

            Affine m = parent;
            double[] o = parentOrigin;
            if (this.boneRig) {
                m = parent.copy();
                m.translate(origin[0] - parentOrigin[0], origin[1] - parentOrigin[1], origin[2] - parentOrigin[2]);
                m.rotate(rot[0], rot[1], rot[2]);
                o = origin;
            }
            int bone = -1;
            if (this.boneRig && export) {
                bone = this.bones.size();
                this.bones.add(new Bone(name == null ? "" : name, str(data, "uuid", str(g, "uuid", "")), this.curBone, origin, rot, m.copy()));
                if (name != null) {
                    this.boneByName.putIfAbsent(name, bone);
                    this.boneByLowerName.putIfAbsent(name.toLowerCase(java.util.Locale.ROOT), bone);
                }
            }
            if (name != null && !this.pivots.containsKey(name)) {
                double[] p = this.boneRig ? m.apply(0.0, 0.0, 0.0) : origin;
                double[] c = this.conversion.apply(p[0], p[1], p[2]);
                this.pivots.put(name, new float[]{(float) c[0], (float) c[1], (float) c[2]});
            }
            JsonArray children = arr(g, "children");
            if (children == null) children = arr(g, "content");
            if (children == null) continue;
            if (!export) {
                // the subtree is not exported: its elements are not drawn (and not placed at the root either)
                markPlaced(children, placed, groups);
                continue;
            }
            int savedBone = this.curBone;
            if (bone >= 0) this.curBone = bone;
            this.walk(children, name, m, o, elements, groups, placed, flipGroupZ);
            this.curBone = savedBone;
        }
    }

    private static void markPlaced(JsonArray nodes, java.util.Set<String> placed, Map<String, JsonObject> groups) {
        for (JsonElement node : nodes) {
            if (node.isJsonPrimitive()) {
                placed.add(node.getAsString());
            } else if (node.isJsonObject()) {
                JsonArray c = arr(node.getAsJsonObject(), "children");
                if (c == null) c = arr(node.getAsJsonObject(), "content");
                if (c != null) markPlaced(c, placed, groups);
            }
        }
    }

    private void addElement(JsonObject el, String groupName, Affine parent, double[] parentOrigin) {
        if (!bool(el, "export", true)) return;
        String type = str(el, "type", "cube");
        String name = groupName != null ? groupName : str(el, "name", "default");
        if ("cube".equals(type)) {
            this.addCube(el, this.group(name, el), this.boneRig ? parent : new Affine(), this.boneRig ? parentOrigin : new double[3]);
        } else if ("mesh".equals(type)) {
            this.addMesh(el, this.group(name, el), this.boneRig ? parent : new Affine(), this.boneRig ? parentOrigin : new double[3]);
        }
        if ("locator".equals(type)) {
            // (no geometry: kept where animation effects are placed)
            this.locators.add(new Locator(str(el, "name", "locator"), this.curBone, vec(el, "position", 0.0)));
        }
        // locator, null_object, texture_mesh, billboard, armature...: no geometry RTM draws
    }

    private GroupObject group(String name, JsonObject el) {
        GroupObject g = this.groupsByName.computeIfAbsent(name, n -> {
            GroupObject go = new GroupObject(n, GL11.GL_TRIANGLES);
            go.smoothingAngle = 0.0F; // Blockbench draws faces flat
            return go;
        });
        if ("smooth".equals(str(el, "shading", "flat"))) {
            g.smoothingAngle = 180.0F; // smooth meshes: normals averaged over every face at a vertex
        }
        return g;
    }

    private void addCube(JsonObject el, GroupObject group, Affine parent, double[] parentOrigin) {
        double[] from = vec(el, "from", 0.0), to = vec(el, "to", 0.0), origin = vec(el, "origin", 0.0);
        double[] rot = vec(el, "rotation", 0.0);
        double[] stretch = vec(el, "stretch", 1.0);
        double inflate = num(el, "inflate", 0.0);
        // Blockbench wd(): from / to around the center, inflated and stretched
        double[] lo = new double[3], hi = new double[3];
        for (int k = 0; k < 3; ++k) {
            double half = (to[k] - from[k]) / 2.0;
            double center = from[k] + half;
            lo[k] = center - (half + inflate) * stretch[k] - origin[k];
            hi[k] = center + (half + inflate) * stretch[k] - origin[k];
            if (lo[k] == hi[k]) hi[k] += 0.001;
        }
        Affine m = parent.copy();
        m.translate(origin[0] - parentOrigin[0], origin[1] - parentOrigin[1], origin[2] - parentOrigin[2]);
        m.rotate(rot[0], rot[1], rot[2]);
        if ("java_block".equals(this.format) && bool(el, "rescale", false)) {
            double t0 = rescale(rot[0]), t1 = rescale(rot[1]), t2 = rescale(rot[2]);
            m.scale(t1 * t2, t0 * t2, t0 * t1);
        }

        JsonObject faces = obj(el, "faces");
        if (faces == null) return;
        boolean boxUv = el.has("box_uv") ? bool(el, "box_uv", false) : this.projectBoxUv;
        Map<String, double[]> boxRects = boxUv ? boxUvLayout(el, from, to, "modded_entity".equals(this.format)) : null;
        double[][] corners = new double[4][];
        for (String dir : FACE_ORDER) {
            JsonObject face = obj(faces, dir);
            if (face == null) continue;
            int tex = this.faceTexture(face);
            if (tex == -2) continue; // texture null: Blockbench draws nothing
            double[] uv = boxRects != null ? boxRects.get(dir).clone() : numArray(face, "uv", 4);
            if (uv == null) continue;
            if (boxUv) {
                for (int k = 0; k < 2; ++k) {
                    double g = uv[k] > uv[k + 2] ? -BOX_UV_INSET : BOX_UV_INSET;
                    uv[k] += g;
                    uv[k + 2] -= g;
                }
            }
            cubeFaceCorners(dir, lo, hi, corners);
            int mat = this.materialOf(tex);
            double uw = this.uvWidth(tex), uh = this.uvHeight(tex);
            // Blockbench corner UVs: 0 (u1,v1), 1 (u2,v1), 2 (u1,v2), 3 (u2,v2), turned by the face rotation
            double[][] t = {{uv[0], uv[1]}, {uv[2], uv[1]}, {uv[0], uv[3]}, {uv[2], uv[3]}};
            for (int h = (int) num(face, "rotation", 0.0); h > 0; h -= 90) {
                double[] x = t[0];
                t[0] = t[2];
                t[2] = t[3];
                t[3] = t[1];
                t[1] = x;
            }
            // triangles (0,2,1) (2,3,1) = the fan 1,0,2,3
            int[] order = {1, 0, 2, 3};
            double[][] pos = new double[4][];
            double[][] tc = new double[4][];
            for (int k = 0; k < 4; ++k) {
                double[] c = corners[order[k]];
                pos[k] = m.apply(c[0], c[1], c[2]);
                tc[k] = new double[]{t[order[k]][0] / uw, t[order[k]][1] / uh};
            }
            this.addPolygon(group, mat, pos, tc);
        }
    }

    /** Blockbench box UV rectangles [u1, v1, u2, v2] by face (Cube preview controller updateUV) */
    private Map<String, double[]> boxUvLayout(JsonObject el, double[] from, double[] to, boolean floatSize) {
        double[] s = new double[3];
        for (int k = 0; k < 3; ++k) {
            s[k] = floatSize ? to[k] - from[k] : Math.floor(to[k] - from[k] + 1e-7);
        }
        double[] off = vec2(el, "uv_offset");
        String[] names = {"east", "west", "up", "down", "south", "north"};
        double[][] fromXY = {{0, s[2]}, {s[2] + s[0], s[2]}, {s[2] + s[0], s[2]}, {s[2] + s[0] * 2, 0}, {s[2] * 2 + s[0], s[2]}, {s[2], s[2]}};
        double[][] size = {{s[2], s[1]}, {s[2], s[1]}, {-s[0], -s[2]}, {-s[0], s[2]}, {s[0], s[1]}, {s[0], s[1]}};
        if (bool(el, "mirror_uv", false)) {
            for (int k = 0; k < 6; ++k) {
                fromXY[k][0] += size[k][0];
                size[k][0] *= -1;
            }
            double[] f = fromXY[0], z = size[0];
            fromXY[0] = fromXY[1];
            size[0] = size[1];
            fromXY[1] = f;
            size[1] = z;
        }
        Map<String, double[]> out = new HashMap<>();
        for (int k = 0; k < 6; ++k) {
            out.put(names[k], new double[]{fromXY[k][0] + off[0], fromXY[k][1] + off[1],
                    fromXY[k][0] + size[k][0] + off[0], fromXY[k][1] + size[k][1] + off[1]});
        }
        return out;
    }

    /** the 4 corners of a cube face in Blockbench's vertex order (BufferGeometry#setShape) */
    private static void cubeFaceCorners(String dir, double[] i, double[] e, double[][] out) {
        switch (dir) {
            case "east" -> set(out, e[0], e[1], e[2], e[0], e[1], i[2], e[0], i[1], e[2], e[0], i[1], i[2]);
            case "west" -> set(out, i[0], e[1], i[2], i[0], e[1], e[2], i[0], i[1], i[2], i[0], i[1], e[2]);
            case "up" -> set(out, i[0], e[1], i[2], e[0], e[1], i[2], i[0], e[1], e[2], e[0], e[1], e[2]);
            case "down" -> set(out, i[0], i[1], e[2], e[0], i[1], e[2], i[0], i[1], i[2], e[0], i[1], i[2]);
            case "south" -> set(out, i[0], e[1], e[2], e[0], e[1], e[2], i[0], i[1], e[2], e[0], i[1], e[2]);
            default -> set(out, e[0], e[1], i[2], i[0], e[1], i[2], e[0], i[1], i[2], i[0], i[1], i[2]); // north
        }
    }

    private static void set(double[][] out, double... v) {
        for (int k = 0; k < 4; ++k) {
            out[k] = new double[]{v[k * 3], v[k * 3 + 1], v[k * 3 + 2]};
        }
    }

    private void addMesh(JsonObject el, GroupObject group, Affine parent, double[] parentOrigin) {
        JsonObject verts = obj(el, "vertices");
        JsonObject faces = obj(el, "faces");
        if (verts == null || faces == null) return;
        double[] origin = vec(el, "origin", 0.0), rot = vec(el, "rotation", 0.0);
        Affine m = parent.copy();
        m.translate(origin[0] - parentOrigin[0], origin[1] - parentOrigin[1], origin[2] - parentOrigin[2]);
        m.rotate(rot[0], rot[1], rot[2]);
        if (el.has("scale")) {
            double[] s = vec(el, "scale", 1.0);
            m.scale(s[0], s[1], s[2]);
        }
        Map<String, double[]> local = new HashMap<>();
        for (Map.Entry<String, JsonElement> v : verts.entrySet()) {
            JsonArray a = v.getValue().getAsJsonArray();
            local.put(v.getKey(), new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()});
        }
        for (Map.Entry<String, JsonElement> f : faces.entrySet()) {
            if (!f.getValue().isJsonObject()) continue;
            JsonObject face = f.getValue().getAsJsonObject();
            JsonArray vk = arr(face, "vertices");
            if (vk == null || vk.size() < 3 || vk.size() > 4) continue; // Blockbench draws triangles and quads only
            int tex = this.faceTexture(face);
            if (tex == -2) continue;
            String[] keys = new String[vk.size()];
            boolean ok = true;
            for (int k = 0; k < keys.length; ++k) {
                keys[k] = vk.get(k).getAsString();
                ok &= local.containsKey(keys[k]);
            }
            if (!ok) continue;
            if (keys.length == 4) keys = sortQuad(keys, local);
            JsonObject uvs = obj(face, "uv");
            int mat = this.materialOf(tex);
            double uw = this.uvWidth(tex), uh = this.uvHeight(tex);
            double[][] pos = new double[keys.length][];
            double[][] tc = new double[keys.length][];
            for (int k = 0; k < keys.length; ++k) {
                double[] p = local.get(keys[k]);
                pos[k] = m.apply(p[0], p[1], p[2]);
                double[] uv = uvs != null ? numArray(uvs, keys[k], 2) : null;
                tc[k] = uv == null ? new double[2] : new double[]{uv[0] / uw, uv[1] / uh};
            }
            this.addPolygon(group, mat, pos, tc);
        }
    }

    /** Blockbench MeshFace#getSortedVertices: the vertex order of a quad as Blockbench triangulates it */
    private static String[] sortQuad(String[] a, Map<String, double[]> v) {
        if (otherSide(v.get(a[1]), v.get(a[2]), v.get(a[0]), v.get(a[3]))) {
            return new String[]{a[2], a[0], a[1], a[3]};
        }
        if (otherSide(v.get(a[0]), v.get(a[1]), v.get(a[2]), v.get(a[3]))) {
            return new String[]{a[0], a[2], a[1], a[3]};
        }
        return a;
    }

    /** s on the other side of the line n-o than r (the plane through o whose normal points from r to the line) */
    private static boolean otherSide(double[] n, double[] o, double[] r, double[] s) {
        double[] d = {o[0] - n[0], o[1] - n[1], o[2] - n[2]};
        double dd = d[0] * d[0] + d[1] * d[1] + d[2] * d[2];
        double t = dd == 0.0 ? 0.0 : ((r[0] - n[0]) * d[0] + (r[1] - n[1]) * d[1] + (r[2] - n[2]) * d[2]) / dd;
        double[] l = {n[0] + d[0] * t - r[0], n[1] + d[1] * t - r[1], n[2] + d[2] * t - r[2]};
        return (s[0] - o[0]) * l[0] + (s[1] - o[1]) * l[1] + (s[2] - o[2]) * l[2] > 0.0;
    }

    /** a polygon (3 or 4 corners in drawing order) as one Face of triangles fanned from its first corner */
    private void addPolygon(GroupObject group, int material, double[][] pos, double[][] uv) {
        Vertex[] v = new Vertex[pos.length];
        TextureCoordinate[] t = new TextureCoordinate[pos.length];
        for (int k = 0; k < pos.length; ++k) {
            double[] c = this.conversion.apply(pos[k][0], pos[k][1], pos[k][2]);
            v[k] = Vertex.create((float) c[0], (float) c[1], (float) c[2], this.accuracy);
            t[k] = TextureCoordinate.create((float) uv[k][0], (float) uv[k][1], this.accuracy);
            this.calcSizeBox(v[k]);
        }
        int size = (pos.length - 2) * 3;
        Face face = new Face(size, material);
        for (int i = 0; i < size; ++i) {
            int index = (i % 3 == 0) ? 0 : (i / 3) + (i % 3); // ObjModel#parsePolygon's fan
            face.addVertex(i, v[index], t[index]);
        }
        face.calculateFaceNormal(this.accuracy);
        group.faces.add(face);
    }

    // ------------------------------------------------------------------ textures

    private void readTextures(JsonArray textures) {
        int n = Math.min(textures.size(), 127);
        this.texUvW = new double[n];
        this.texUvH = new double[n];
        this.embeddedTextures = new String[Math.max(n, 1)];
        this.defaultTexture = 0;
        Set<String> names = new java.util.HashSet<>();
        for (int i = 0; i < n; ++i) {
            JsonObject t = textures.get(i).getAsJsonObject();
            String name = str(t, "name", "texture" + i);
            if (!names.add(name)) name = name + "#" + i;
            this.materials.put(name, new Material((byte) i, null));
            this.texUvW[i] = num(t, "uv_width", this.resolutionW);
            this.texUvH[i] = num(t, "uv_height", this.resolutionH);
            if (bool(t, "use_as_default", false)) this.defaultTexture = i;
            String source = str(t, "source", null);
            int comma = source == null ? -1 : source.indexOf(',');
            if (source != null && source.startsWith("data:image/png;base64") && comma > 0) {
                try {
                    byte[] png = Base64.getMimeDecoder().decode(source.substring(comma + 1));
                    this.embeddedTextures[i] = BBModelTextures.register(png);
                } catch (IllegalArgumentException e) {
                    BBModelTextures.warn(this.fileName + ": texture \"" + name + "\" has broken embedded data");
                }
            }
        }
        if (n == 0) {
            this.materials.put("default", new Material((byte) 0, null)); // faces of a file without textures
        }
    }

    /** -2: no face (texture null), else the texture index (-1: none, drawn with the first texture) */
    private int faceTexture(JsonObject face) {
        if (!face.has("texture") || face.get("texture").isJsonNull()) {
            return face.has("texture") ? -2 : -1;
        }
        JsonElement t = face.get("texture");
        int index = -1;
        if (t.isJsonPrimitive() && t.getAsJsonPrimitive().isNumber()) {
            index = t.getAsInt();
        } else if (t.isJsonPrimitive() && t.getAsJsonPrimitive().isBoolean()) {
            index = -1;
        }
        if (index >= this.texUvW.length) index = -1;
        if (this.singleTexture) index = this.texUvW.length > 0 ? this.defaultTexture : -1;
        return index;
    }

    private int materialOf(int tex) {
        int mat = tex >= 0 ? tex : (this.texUvW.length > 0 ? this.defaultTexture : 0);
        this.usedMaterials.set(mat);
        return mat;
    }

    private double uvWidth(int tex) {
        int i = this.materialOf(tex);
        return this.perTextureUv && i < this.texUvW.length ? this.texUvW[i] : this.resolutionW;
    }

    private double uvHeight(int tex) {
        int i = this.materialOf(tex);
        return this.perTextureUv && i < this.texUvH.length ? this.texUvH[i] : this.resolutionH;
    }

    // ------------------------------------------------------------------ PolygonModel

    @Override
    protected void parseLine(String currentLine, int lineCount) {
    }

    @Override
    protected void postInit() {
    }

    @Override
    public FileType getType() {
        return FileType.BBMODEL;
    }

    @Override
    public Map<String, Material> getMaterials() {
        return this.materials;
    }

    // ------------------------------------------------------------------ json helpers

    private static JsonObject obj(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static JsonArray arr(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
    }

    private static String str(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    private static boolean bool(JsonObject o, String key, boolean def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsBoolean() : def;
    }

    private static double num(JsonObject o, String key, double def) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive()) return def;
        try {
            return e.getAsDouble();
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    private static double[] vec(JsonObject o, String key, double def) {
        double[] v = numArray(o, key, 3);
        return v != null ? v : new double[]{def, def, def};
    }

    private static double[] vec2(JsonObject o, String key) {
        double[] v = numArray(o, key, 2);
        return v != null ? v : new double[2];
    }

    private static double[] numArray(JsonObject o, String key, int n) {
        JsonArray a = arr(o, key);
        if (a == null || a.size() < n) return null;
        double[] v = new double[n];
        for (int i = 0; i < n; ++i) {
            JsonElement e = a.get(i);
            v[i] = e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : 0.0;
        }
        return v;
    }

    private static int compareVersion(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); ++i) {
            int p = i < x.length ? parseInt(x[i]) : 0, q = i < y.length ? parseInt(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*$", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double rescale(double deg) {
        deg = Math.abs(deg);
        if (deg > 45.0) deg = 90.0 - deg;
        return 1.0 / Math.cos(Math.toRadians(deg));
    }

    /** a 3x4 affine transform; each call multiplies on the right (applied to points before the earlier ones) */
    static final class Affine {
        private final double[] m = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};

        Affine copy() {
            Affine a = new Affine();
            System.arraycopy(this.m, 0, a.m, 0, 12);
            return a;
        }

        void translate(double x, double y, double z) {
            this.m[3] += this.m[0] * x + this.m[1] * y + this.m[2] * z;
            this.m[7] += this.m[4] * x + this.m[5] * y + this.m[6] * z;
            this.m[11] += this.m[8] * x + this.m[9] * y + this.m[10] * z;
        }

        void scale(double x, double y, double z) {
            for (int r = 0; r < 3; ++r) {
                this.m[r * 4] *= x;
                this.m[r * 4 + 1] *= y;
                this.m[r * 4 + 2] *= z;
            }
        }

        /** three.js Euler order ZYX in degrees: Rz * Ry * Rx */
        void rotate(double xDeg, double yDeg, double zDeg) {
            if (zDeg != 0.0) this.mulRot(2, zDeg);
            if (yDeg != 0.0) this.mulRot(1, yDeg);
            if (xDeg != 0.0) this.mulRot(0, xDeg);
        }

        private void mulRot(int axis, double deg) {
            double rad = Math.toRadians(deg), c = Math.cos(rad), s = Math.sin(rad);
            // exact quarter turns (180 deg conversion, 90 deg rotations) without sin/cos rounding
            if (deg % 90.0 == 0.0) {
                int q = (int) Math.floorMod((long) (deg / 90.0), 4L);
                c = q == 0 ? 1 : q == 2 ? -1 : 0;
                s = q == 1 ? 1 : q == 3 ? -1 : 0;
            }
            double[] r;
            switch (axis) {
                case 0 -> r = new double[]{1, 0, 0, 0, c, -s, 0, s, c};
                case 1 -> r = new double[]{c, 0, s, 0, 1, 0, -s, 0, c};
                default -> r = new double[]{c, -s, 0, s, c, 0, 0, 0, 1};
            }
            for (int row = 0; row < 3; ++row) {
                double a0 = this.m[row * 4], a1 = this.m[row * 4 + 1], a2 = this.m[row * 4 + 2];
                this.m[row * 4] = a0 * r[0] + a1 * r[3] + a2 * r[6];
                this.m[row * 4 + 1] = a0 * r[1] + a1 * r[4] + a2 * r[7];
                this.m[row * 4 + 2] = a0 * r[2] + a1 * r[5] + a2 * r[8];
            }
        }

        double[] raw() {
            return this.m;
        }

        /** this * b (b applied first) */
        Affine mul(Affine b) {
            Affine r = new Affine();
            for (int row = 0; row < 3; ++row) {
                for (int col = 0; col < 4; ++col) {
                    double v = this.m[row * 4] * b.m[col] + this.m[row * 4 + 1] * b.m[4 + col] + this.m[row * 4 + 2] * b.m[8 + col];
                    if (col == 3) v += this.m[row * 4 + 3];
                    r.m[row * 4 + col] = v;
                }
            }
            return r;
        }

        /** multiplies by a 3x3 rotation (row major) on the right */
        void mulMatrix3(double[] r) {
            for (int row = 0; row < 3; ++row) {
                double a0 = this.m[row * 4], a1 = this.m[row * 4 + 1], a2 = this.m[row * 4 + 2];
                this.m[row * 4] = a0 * r[0] + a1 * r[3] + a2 * r[6];
                this.m[row * 4 + 1] = a0 * r[1] + a1 * r[4] + a2 * r[7];
                this.m[row * 4 + 2] = a0 * r[2] + a1 * r[5] + a2 * r[8];
            }
        }

        /** the inverse (identity when singular) */
        Affine inverse() {
            double a = this.m[0], b = this.m[1], c = this.m[2], d = this.m[4], e = this.m[5], f = this.m[6], g = this.m[8], h = this.m[9], i = this.m[10];
            double A = e * i - f * h, B = -(d * i - f * g), C = d * h - e * g;
            double det = a * A + b * B + c * C;
            Affine r = new Affine();
            if (Math.abs(det) < 1e-300) return r;
            double inv = 1.0 / det;
            double[] n = {A * inv, -(b * i - c * h) * inv, (b * f - c * e) * inv,
                    B * inv, (a * i - c * g) * inv, -(a * f - c * d) * inv,
                    C * inv, -(a * h - b * g) * inv, (a * e - b * d) * inv};
            for (int row = 0; row < 3; ++row) {
                r.m[row * 4] = n[row * 3];
                r.m[row * 4 + 1] = n[row * 3 + 1];
                r.m[row * 4 + 2] = n[row * 3 + 2];
                r.m[row * 4 + 3] = -(n[row * 3] * this.m[3] + n[row * 3 + 1] * this.m[7] + n[row * 3 + 2] * this.m[11]);
            }
            return r;
        }

        /** the rotation part with the scale taken out of each column (row major 3x3) */
        double[] rotationPart() {
            double[] r = new double[9];
            for (int col = 0; col < 3; ++col) {
                double len = Math.sqrt(this.m[col] * this.m[col] + this.m[4 + col] * this.m[4 + col] + this.m[8 + col] * this.m[8 + col]);
                if (len == 0) len = 1;
                for (int row = 0; row < 3; ++row) r[row * 3 + col] = this.m[row * 4 + col] / len;
            }
            return r;
        }

        /** the transform as a column-major 4x4 (OpenGL / JOML order) */
        void toColumnMajor(float[] out) {
            out[0] = (float) this.m[0]; out[1] = (float) this.m[4]; out[2] = (float) this.m[8]; out[3] = 0;
            out[4] = (float) this.m[1]; out[5] = (float) this.m[5]; out[6] = (float) this.m[9]; out[7] = 0;
            out[8] = (float) this.m[2]; out[9] = (float) this.m[6]; out[10] = (float) this.m[10]; out[11] = 0;
            out[12] = (float) this.m[3]; out[13] = (float) this.m[7]; out[14] = (float) this.m[11]; out[15] = 1;
        }

        double[] apply(double x, double y, double z) {
            return new double[]{
                    this.m[0] * x + this.m[1] * y + this.m[2] * z + this.m[3],
                    this.m[4] * x + this.m[5] * y + this.m[6] * z + this.m[7],
                    this.m[8] * x + this.m[9] * y + this.m[10] * z + this.m[11]};
        }
    }
}
