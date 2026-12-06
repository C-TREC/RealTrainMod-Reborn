import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Dev tool (render stress bench, StressBenchSelfTest / -PrtmStressbenchtest): writes the RTM model pack of the stress
 * scene - connectors (insulators) with many parts and render scripts, wires with renderWireStatic / renderWireDynamic
 * scripts, pole ornaments, vendor machines, signals, sign boards - each also as variants whose scripts call GL11
 * functions the draw recorder cannot hold (glLineWidth, glTexParameteri, glEnable / glDisable of untracked
 * capabilities, glCullFace) and as legitimately animated variants (parts moving with the time). MQO models, PNG
 * textures and JSON / JS are all generated here; nothing is copied from other packs.
 * <pre>
 * java tools/GenStressPack.java                       sources to run/_stress_pack_src, zip to run/mods/RTMR_StressPack.zip
 * java tools/GenStressPack.java --zip-only            zip run/_stress_pack_src again (after editing it by hand)
 * java tools/GenStressPack.java [--zip-only] &lt;src dir&gt; &lt;zip&gt;
 * </pre>
 * A pack in mods/ only loads with {@code ModelPack/packLoadMode=mods} in config/rtm.cfg (the default, resourcepacks,
 * reads resourcepacks/rtm/ instead: put the zip there and enable it). The bench stops if the models are missing.
 * Model names (the bench places these): STRESS_C_* connectors, STRESS_W_* wires, STRESS_O_* ornaments (Pole),
 * STRESS_M_* machines (Vendor), STRESS_S_* signals, textures/signboard/stress_board*.png sign boards.
 */
public class GenStressPack {
    /** insulator discs of the heavy connector (its parts: 4 metal + this) */
    static final int HEAVY_DISCS = 20;
    /** section length (blocks) of the heavy wires: draws per span = 2 * length / this + droppers + 2 clamps */
    static final double WIRE_SECTION = 0.5D;

    /** GL calls the draw recorder cannot capture: variant name, code before the parts, code after them */
    static final String[][] GL_VARIANTS = {
            {"LineWidth", "GL11.glLineWidth(1.0);", ""},
            {"TexParam", "GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);\n"
                    + "  GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);", ""},
            {"CapLineSmooth", "GL11.glEnable(GL11.GL_LINE_SMOOTH);", "GL11.glDisable(GL11.GL_LINE_SMOOTH);"},
            {"CapPolySmooth", "GL11.glEnable(GL11.GL_POLYGON_SMOOTH);", "GL11.glDisable(GL11.GL_POLYGON_SMOOTH);"},
            {"CapTexGen", "GL11.glEnable(GL11.GL_TEXTURE_GEN_S);", "GL11.glDisable(GL11.GL_TEXTURE_GEN_S);"},
            {"CullFace", "GL11.glCullFace(GL11.GL_FRONT);\n  FIRST.render(renderer);\n  GL11.glCullFace(GL11.GL_BACK);", ""}};

    static Path src;

    public static void main(String[] args) throws IOException {
        boolean zipOnly = args.length > 0 && args[0].equals("--zip-only");
        int o = zipOnly ? 1 : 0;
        src = Paths.get(args.length > o ? args[o] : "run/_stress_pack_src");
        Path zip = Paths.get(args.length > o + 1 ? args[o + 1] : "run/mods/RTMR_StressPack.zip");
        if (!zipOnly) {
            if (Files.exists(src)) {
                try (Stream<Path> s = Files.walk(src)) {
                    s.sorted((a, b) -> b.compareTo(a)).forEach(p -> p.toFile().delete());
                }
            }
            textures();
            connectors();
            wires();
            ornaments();
            machines();
            signals();
            signboards();
        }
        zip(src, zip);
        System.out.println("GenStressPack: " + src.toAbsolutePath().normalize() + " -> " + zip.toAbsolutePath().normalize());
    }

    // ------------------------------------------------------------------ connectors

    static void connectors() throws IOException {
        // heavy: pole, arm, brace, base plate + HEAVY_DISCS insulator discs in 4 stacks, one object each
        Mqo m = new Mqo("metal", "ceramic");
        m.obj("p0").box(0, -6, -50, -6, 6, 110, 6);
        m.obj("p1").box(0, -70, 100, -5, 70, 110, 5);
        m.obj("p2").box(0, 0, 60, -3, 50, 68, 3);
        m.obj("p3").box(0, -12, -50, -12, 12, -44, 12);
        int perStack = HEAVY_DISCS / 4;
        for (int i = 0; i < HEAVY_DISCS; ++i) {
            int stack = i / perStack, k = i % perStack;
            double x = -60 + stack * 40, y = 98 - 7 * (k + 1);
            m.obj("p" + (4 + i)).cylY(1, x, 0, y, y + 4, 9, 10);
        }
        m.write("assets/minecraft/models/stress/connector_heavy.mqo");
        int parts = 4 + HEAVY_DISCS;

        // basic: no script (BasicPartsRenderer, one draw per material)
        Mqo b = new Mqo("metal", "ceramic", "accent");
        b.obj("pole").box(0, -5, -50, -5, 5, 90, 5);
        b.obj("arm").box(0, -40, 80, -4, 40, 88, 4);
        for (int i = 0; i < 3; ++i) b.obj("disc" + i).cylY(1, -30 + i * 30, 0, 64, 79, 8, 10);
        b.obj("cap").box(2, -7, 88, -7, 7, 94, 7);
        b.write("assets/minecraft/models/stress/connector_basic.mqo");

        String tex = "[[\"metal\", \"textures/stress/metal.png\", \"\"], [\"ceramic\", \"textures/stress/ceramic.png\", \"\"]]";
        connectorJson("STRESS_C_Heavy", "stress/connector_heavy.mqo", tex, "scripts/stress/connector_heavy.js");
        connectorJson("STRESS_C_Anim", "stress/connector_heavy.mqo", tex, "scripts/stress/connector_anim.js");
        connectorJson("STRESS_C_Basic", "stress/connector_basic.mqo",
                "[[\"metal\", \"textures/stress/metal.png\", \"\"], [\"ceramic\", \"textures/stress/ceramic.png\", \"\"], [\"accent\", \"textures/stress/accent.png\", \"\"]]", null);
        script("scripts/stress/connector_heavy.js", connectorScript(parts, "", "", false));
        script("scripts/stress/connector_anim.js", connectorScript(parts, "", "", true));
        for (String[] v : GL_VARIANTS) {
            connectorJson("STRESS_C_GL_" + v[0], "stress/connector_heavy.mqo", tex, "scripts/stress/connector_gl_" + v[0].toLowerCase(Locale.ROOT) + ".js");
            script("scripts/stress/connector_gl_" + v[0].toLowerCase(Locale.ROOT) + ".js", connectorScript(parts, v[1], v[2], false));
        }
    }

    static String connectorScript(int parts, String pre, String post, boolean anim) {
        return "// RTMR stress pack: connector with " + parts + " parts, each drawn on its own (one draw per part and material)\n"
                + "var renderClass = \"jp.ngt.rtm.render.OrnamentPartsRenderer\";\n"
                + "importPackage(Packages.org.lwjgl.opengl);\n"
                + "importPackage(Packages.jp.ngt.rtm.render);\n\n"
                + "var P = [];\nvar FIRST;\n\n"
                + "function init(par1, par2) {\n"
                + "  for (var i = 0; i < " + parts + "; i++) P.push(renderer.registerParts(new Parts(\"p\" + i)));\n"
                + "  FIRST = P[0];\n"
                + "}\n\n"
                + "function render(entity, pass, par3) {\n"
                + "  if (pass != 0) return;\n"
                + (pre.isEmpty() ? "" : "  " + pre + "\n")
                + "  for (var i = 0; i < P.length; i++) {\n"
                + "    GL11.glPushMatrix();\n"
                + (anim ? "    if (i == 1) renderer.rotate((renderer.getSystemTimeMillis() % 3600) * 0.1, 'Y', 0.0, 0.0, 0.0);\n" : "")
                + "    P[i].render(renderer);\n"
                + "    GL11.glPopMatrix();\n"
                + "  }\n"
                + (post.isEmpty() ? "" : "  " + post + "\n")
                + "}\n";
    }

    static void connectorJson(String name, String model, String textures, String script) throws IOException {
        text("assets/minecraft/models/json/ModelConnector_" + name + ".json", "{\n"
                + "  \"name\": \"" + name + "\",\n"
                + "  \"model\": {\n"
                + "    \"modelFile\": \"" + model + "\",\n"
                + "    \"textures\": " + textures + (script != null ? ",\n    \"rendererPath\": \"" + script + "\"\n" : "\n")
                + "  },\n"
                + "  \"buttonTexture\": \"textures/stress/button.png\",\n"
                + "  \"connectorType\": \"Relay\",\n"
                + "  \"wirePos\": [0.0, 0.55, 0.0],\n"
                + "  \"smoothing\": true,\n"
                + "  \"doCulling\": true,\n"
                + "  \"accuracy\": \"LOW\",\n"
                + "  \"tags\": \"rtmr stress\"\n"
                + "}\n");
    }

    // ------------------------------------------------------------------ wires

    static void wires() throws IOException {
        Mqo m = new Mqo("wire");
        m.obj("wire").cylY(0, 0, 0, 0, WIRE_SECTION * 100.0D, 1.2, 6);
        m.obj("wirez").cylZ(0, 0, 0, 0, 100, 1.2, 6);
        m.obj("clamp").box(0, -4, -4, -4, 4, 4, 4);
        m.obj("dropper").box(0, -0.6, -60, -0.6, 0.6, 0, 0.6);
        m.write("assets/minecraft/models/stress/wire.mqo");

        wireJson("STRESS_W_Heavy", "scripts/stress/wire_heavy.js");
        wireJson("STRESS_W_Simple", "scripts/stress/wire_simple.js");
        wireJson("STRESS_W_Anim", "scripts/stress/wire_anim.js");
        script("scripts/stress/wire_heavy.js", wireHeavyScript("", ""));
        for (String[] v : GL_VARIANTS) {
            String s = "scripts/stress/wire_gl_" + v[0].toLowerCase(Locale.ROOT) + ".js";
            wireJson("STRESS_W_GL_" + v[0], s);
            script(s, wireHeavyScript(v[1], v[2]));
        }
        script("scripts/stress/wire_simple.js", WIRE_HEAD
                + "function renderWireStatic(tileEntity, connection, vec, par8, pass) {\n}\n\n"
                + "function renderWireDynamic(tileEntity, connection, vec, par8, pass) {\n"
                + "  if (pass != 0) return;\n"
                + "  var x = vec.getX(), y = vec.getY(), z = vec.getZ();\n"
                + "  var len = Math.sqrt(x * x + y * y + z * z);\n"
                + "  GL11.glPushMatrix();\n"
                + "  renderer.rotate(vec.getYaw(), 'Y', 0.0, 0.0, 0.0);\n"
                + "  renderer.rotate(-vec.getPitch(), 'X', 0.0, 0.0, 0.0);\n"
                + "  GL11.glScalef(1.0, 1.0, len);\n"
                + "  WIREZ.render(renderer);\n"
                + "  GL11.glPopMatrix();\n"
                + "}\n");
        script("scripts/stress/wire_anim.js", WIRE_HEAD
                + "function renderWireStatic(tileEntity, connection, vec, par8, pass) {\n"
                + "  if (pass != 0) return;\n"
                + "  CLAMP.render(renderer);\n"
                + "}\n\n"
                + "// the span swings with the time: drawn differently every frame\n"
                + "function renderWireDynamic(tileEntity, connection, vec, par8, pass) {\n"
                + "  if (pass != 0) return;\n"
                + "  var x = vec.getX(), y = vec.getY(), z = vec.getZ();\n"
                + "  var len = Math.sqrt(x * x + y * y + z * z);\n"
                + "  var swing = Math.sin(renderer.getSystemTimeMillis() / 300.0) * 12.0;\n"
                + "  GL11.glPushMatrix();\n"
                + "  renderer.rotate(vec.getYaw(), 'Y', 0.0, 0.0, 0.0);\n"
                + "  renderer.rotate(-vec.getPitch(), 'X', 0.0, 0.0, 0.0);\n"
                + "  GL11.glRotatef(swing, 0.0, 0.0, 1.0);\n"
                + "  GL11.glPushMatrix();\n"
                + "  GL11.glScalef(1.0, 1.0, len);\n"
                + "  WIREZ.render(renderer);\n"
                + "  GL11.glPopMatrix();\n"
                + "  for (var i = 1; i < 4; i++) {\n"
                + "    GL11.glPushMatrix();\n"
                + "    GL11.glTranslatef(0.0, 0.0, len * i / 4.0);\n"
                + "    DROPPER.render(renderer);\n"
                + "    GL11.glPopMatrix();\n"
                + "  }\n"
                + "  GL11.glPopMatrix();\n"
                + "}\n");
    }

    static final String WIRE_HEAD = "// RTMR stress pack wire\n"
            + "var renderClass = \"jp.ngt.rtm.render.WirePartsRenderer\";\n"
            + "importPackage(Packages.org.lwjgl.opengl);\n"
            + "importPackage(Packages.jp.ngt.rtm.render);\n\n"
            + "var WIRE, WIREZ, CLAMP, DROPPER, FIRST;\n\n"
            + "function init(par1, par2) {\n"
            + "  WIRE = renderer.registerParts(new Parts(\"wire\"));\n"
            + "  WIREZ = renderer.registerParts(new Parts(\"wirez\"));\n"
            + "  CLAMP = renderer.registerParts(new Parts(\"clamp\"));\n"
            + "  DROPPER = renderer.registerParts(new Parts(\"dropper\"));\n"
            + "  FIRST = CLAMP;\n"
            + "}\n\n"
            + "function shouldRenderObject(tileEntity, len, pos, pass) {\n"
            + "  return true;\n"
            + "}\n\n";

    /** a catenary span: clamps (static), sagging messenger wire, straight contact wire, a dropper per block (dynamic) */
    static String wireHeavyScript(String pre, String post) {
        return WIRE_HEAD
                + "function renderWireStatic(tileEntity, connection, vec, par8, pass) {\n"
                + "  if (pass != 0) return;\n"
                + "  CLAMP.render(renderer);\n"
                + "  GL11.glPushMatrix();\n"
                + "  GL11.glTranslatef(vec.getX(), vec.getY(), vec.getZ());\n"
                + "  CLAMP.render(renderer);\n"
                + "  GL11.glPopMatrix();\n"
                + "}\n\n"
                + "function renderWireDynamic(tileEntity, connection, vec, par8, pass) {\n"
                + "  if (pass != 0) return;\n"
                + (pre.isEmpty() ? "" : "  " + pre + "\n")
                + "  renderer.renderWireDeflection(tileEntity, connection, vec, par8, pass, WIRE);\n"
                + "  GL11.glPushMatrix();\n"
                + "  GL11.glTranslatef(0.0, -0.6, 0.0);\n"
                + "  renderer.renderWireStraight(tileEntity, connection, vec, par8, pass, WIRE);\n"
                + "  GL11.glPopMatrix();\n"
                + "  var x = vec.getX(), y = vec.getY(), z = vec.getZ();\n"
                + "  var n = Math.floor(Math.sqrt(x * x + y * y + z * z));\n"
                + "  for (var i = 1; i < n; i++) {\n"
                + "    var t = i / n;\n"
                + "    GL11.glPushMatrix();\n"
                + "    GL11.glTranslatef(x * t, y * t, z * t);\n"
                + "    DROPPER.render(renderer);\n"
                + "    GL11.glPopMatrix();\n"
                + "  }\n"
                + (post.isEmpty() ? "" : "  " + post + "\n")
                + "}\n";
    }

    static void wireJson(String name, String script) throws IOException {
        text("assets/minecraft/models/json/ModelWire_" + name + ".json", "{\n"
                + "  \"name\": \"" + name + "\",\n"
                + "  \"model\": {\n"
                + "    \"modelFile\": \"stress/wire.mqo\",\n"
                + "    \"textures\": [[\"wire\", \"textures/stress/wire.png\", \"\"]],\n"
                + "    \"rendererPath\": \"" + script + "\"\n"
                + "  },\n"
                + "  \"buttonTexture\": \"textures/stress/button.png\",\n"
                + "  \"deflectionCoefficient\": 0.05,\n"
                + "  \"lengthCoefficient\": 0.0,\n"
                + "  \"sectionLength\": " + WIRE_SECTION + ",\n"
                + "  \"smoothing\": true,\n"
                + "  \"doCulling\": true,\n"
                + "  \"tags\": \"rtmr stress\"\n"
                + "}\n");
    }

    // ------------------------------------------------------------------ ornaments (Pole)

    static void ornaments() throws IOException {
        Mqo m = new Mqo("metal", "ceramic");
        List<String> statics = new ArrayList<>();
        m.obj("pole").cylY(0, 0, 0, -50, 400, 10, 8);
        m.obj("base").box(0, -20, -50, -20, 20, -40, 20);
        m.obj("cap").box(0, -12, 400, -12, 12, 410, 12);
        statics.add("pole");
        statics.add("base");
        statics.add("cap");
        for (int a = 0; a < 4; ++a) {
            double y = 280 + a * 30;
            m.obj("arm" + a).box(0, -60, y, -5, 60, y + 8, 5);
            statics.add("arm" + a);
            for (int k = 0; k < 3; ++k) {
                m.obj("ins" + a + "_" + k).cylY(1, -45 + k * 45, 0, y + 8, y + 22, 4, 8);
                statics.add("ins" + a + "_" + k);
            }
        }
        // windmill head (animated variant only)
        m.obj("hub").box(0, -6, 412, -14, 6, 424, 0);
        for (int i = 0; i < 4; ++i) m.obj("blade" + i).box(1, -3, 0, -3, 3, 70, 3);
        m.write("assets/minecraft/models/stress/pole.mqo");

        String tex = "[[\"metal\", \"textures/stress/metal.png\", \"\"], [\"ceramic\", \"textures/stress/ceramic.png\", \"\"]]";
        modelJson("ModelOrnament_STRESS_O_Pole", "STRESS_O_Pole", "stress/pole.mqo", tex, "scripts/stress/ornament_pole.js", "\"ornamentType\": \"Pole\"");
        modelJson("ModelOrnament_STRESS_O_Windmill", "STRESS_O_Windmill", "stress/pole.mqo", tex, "scripts/stress/ornament_windmill.js", "\"ornamentType\": \"Pole\"");
        String head = "// RTMR stress pack ornament\n"
                + "var renderClass = \"jp.ngt.rtm.render.OrnamentPartsRenderer\";\n"
                + "importPackage(Packages.org.lwjgl.opengl);\n"
                + "importPackage(Packages.jp.ngt.rtm.render);\n\n"
                + "var NAMES = " + jsArray(statics) + ";\n"
                + "var P = [];\nvar HUB, BLADES = [];\n\n"
                + "function init(par1, par2) {\n"
                + "  for (var i = 0; i < NAMES.length; i++) P.push(renderer.registerParts(new Parts(NAMES[i])));\n"
                + "  HUB = renderer.registerParts(new Parts(\"hub\"));\n"
                + "  for (var i = 0; i < 4; i++) BLADES.push(renderer.registerParts(new Parts(\"blade\" + i)));\n"
                + "}\n\n"
                + "function renderStatic() {\n"
                + "  for (var i = 0; i < P.length; i++) {\n"
                + "    GL11.glPushMatrix();\n"
                + "    P[i].render(renderer);\n"
                + "    GL11.glPopMatrix();\n"
                + "  }\n"
                + "}\n\n";
        script("scripts/stress/ornament_pole.js", head
                + "function render(entity, pass, par3) {\n"
                + "  if (pass != 0) return;\n"
                + "  renderStatic();\n"
                + "}\n");
        script("scripts/stress/ornament_windmill.js", head
                + "// the blades turn with the time: drawn differently every frame\n"
                + "function render(entity, pass, par3) {\n"
                + "  if (pass != 0) return;\n"
                + "  renderStatic();\n"
                + "  HUB.render(renderer);\n"
                + "  var a = (renderer.getSystemTimeMillis() % 2000) * 0.18;\n"
                + "  for (var i = 0; i < 4; i++) {\n"
                + "    GL11.glPushMatrix();\n"
                + "    GL11.glTranslatef(0.0, 4.18, -0.16);\n"
                + "    GL11.glRotatef(a + i * 90.0, 0.0, 0.0, 1.0);\n"
                + "    BLADES[i].render(renderer);\n"
                + "    GL11.glPopMatrix();\n"
                + "  }\n"
                + "}\n");
        // a pole with a sign plate drawn with NGTTessellator (immediate geometry, as PIDS / sign scripts do): the call
        // stays recordable through RawMeshCache's static meshes
        modelJson("ModelOrnament_STRESS_O_Plate", "STRESS_O_Plate", "stress/pole.mqo", tex, "scripts/stress/ornament_plate.js", "\"ornamentType\": \"Pole\"");
        script("scripts/stress/ornament_plate.js", head
                + "importPackage(Packages.jp.ngt.ngtlib.renderer);\n\n"
                + "function render(entity, pass, par3) {\n"
                + "  if (pass != 0) return;\n"
                + "  renderStatic();\n"
                + "  var t = NGTTessellator.instance;\n"
                + "  for (var s = 0; s < 2; s++) {\n"
                + "    var z = s == 0 ? -0.13 : 0.13, nz = s == 0 ? -1.0 : 1.0;\n"
                + "    t.startDrawingQuads();\n"
                + "    t.setNormal(0.0, 0.0, nz);\n"
                + "    t.setColorOpaque_F(0.2, 0.45, 0.9);\n"
                + "    var x0 = s == 0 ? -0.45 : 0.45, x1 = -x0;\n"
                + "    t.addVertexWithUV(x0, 2.2, z, 0.0, 1.0);\n"
                + "    t.addVertexWithUV(x0, 2.6, z, 0.0, 0.0);\n"
                + "    t.addVertexWithUV(x1, 2.6, z, 1.0, 0.0);\n"
                + "    t.addVertexWithUV(x1, 2.2, z, 1.0, 1.0);\n"
                + "    t.draw();\n"
                + "  }\n"
                + "}\n");
    }

    // ------------------------------------------------------------------ machines (Vendor)

    static void machines() throws IOException {
        Mqo m = new Mqo("metal", "panel", "accent");
        List<String> statics = new ArrayList<>();
        m.obj("base").box(0, -45, 0, -35, 45, 10, 35);
        m.obj("body").box(1, -40, 10, -30, 40, 170, 30);
        m.obj("roof").box(0, -45, 170, -35, 45, 180, 35);
        m.obj("screen").box(2, -25, 110, -33, 25, 150, -30);
        m.obj("slot").box(0, -10, 40, -33, 10, 48, -30);
        statics.add("base");
        statics.add("body");
        statics.add("roof");
        statics.add("screen");
        statics.add("slot");
        for (int i = 0; i < 10; ++i) {
            double x = -30 + (i % 5) * 15, y = 70 + (i / 5) * 18;
            m.obj("btn" + i).box(2, x - 5, y, -34, x + 5, y + 10, -30);
            statics.add("btn" + i);
        }
        m.obj("head").cylY(0, 0, 0, 180, 190, 12, 10);
        statics.add("head");
        m.obj("beacon").box(2, -4, 190, -14, 4, 205, 14);
        m.write("assets/minecraft/models/stress/machine.mqo");

        String tex = "[[\"metal\", \"textures/stress/metal.png\", \"\"], [\"panel\", \"textures/stress/panel.png\", \"\"], [\"accent\", \"textures/stress/accent.png\", \"\"]]";
        modelJson("ModelMachine_STRESS_M_Box", "STRESS_M_Box", "stress/machine.mqo", tex, "scripts/stress/machine_box.js", "\"machineType\": \"Vendor\",\n  \"rotateByMetadata\": false");
        modelJson("ModelMachine_STRESS_M_Beacon", "STRESS_M_Beacon", "stress/machine.mqo", tex, "scripts/stress/machine_beacon.js", "\"machineType\": \"Vendor\",\n  \"rotateByMetadata\": false");
        String head = "// RTMR stress pack machine\n"
                + "var renderClass = \"jp.ngt.rtm.render.MachinePartsRenderer\";\n"
                + "importPackage(Packages.org.lwjgl.opengl);\n"
                + "importPackage(Packages.jp.ngt.rtm.render);\n\n"
                + "var NAMES = " + jsArray(statics) + ";\n"
                + "var P = [];\nvar BEACON;\n\n"
                + "function init(par1, par2) {\n"
                + "  for (var i = 0; i < NAMES.length; i++) P.push(renderer.registerParts(new Parts(NAMES[i])));\n"
                + "  BEACON = renderer.registerParts(new Parts(\"beacon\"));\n"
                + "}\n\n"
                + "function renderStatic() {\n"
                + "  for (var i = 0; i < P.length; i++) {\n"
                + "    GL11.glPushMatrix();\n"
                + "    P[i].render(renderer);\n"
                + "    GL11.glPopMatrix();\n"
                + "  }\n"
                + "}\n\n";
        script("scripts/stress/machine_box.js", head
                + "function render(entity, pass, par3) {\n"
                + "  if (pass != 0) return;\n"
                + "  renderStatic();\n"
                + "  BEACON.render(renderer);\n"
                + "}\n");
        script("scripts/stress/machine_beacon.js", head
                + "// the beacon turns with the time: drawn differently every frame\n"
                + "function render(entity, pass, par3) {\n"
                + "  if (pass != 0) return;\n"
                + "  renderStatic();\n"
                + "  GL11.glPushMatrix();\n"
                + "  renderer.rotate((renderer.getSystemTimeMillis() % 1500) * 0.24, 'Y', 0.0, 0.0, 0.0);\n"
                + "  BEACON.render(renderer);\n"
                + "  GL11.glPopMatrix();\n"
                + "}\n");
    }

    // ------------------------------------------------------------------ signals

    static void signals() throws IOException {
        Mqo m = new Mqo("body", "lamp");
        List<String> body = new ArrayList<>();
        m.obj("mast").cylY(0, 0, 0, 0, 330, 7, 8);
        m.obj("foot").box(0, -14, 0, -14, 14, 8, 14);
        m.obj("head").box(0, -16, 230, -24, 16, 330, -10);
        m.obj("back").box(0, -24, 222, -10, 24, 338, -8);
        m.obj("cap").box(0, -18, 330, -26, 18, 336, -8);
        m.obj("plate").box(0, -10, 200, -12, 10, 215, -8);
        m.obj("bracket0").box(0, -4, 240, -10, 4, 248, 0);
        m.obj("bracket1").box(0, -4, 310, -10, 4, 318, 0);
        body.add("mast");
        body.add("foot");
        body.add("head");
        body.add("back");
        body.add("cap");
        body.add("plate");
        body.add("bracket0");
        body.add("bracket1");
        for (int i = 0; i < 4; ++i) {
            double y = 245 + i * 22;
            m.obj("hood" + i).box(0, -11, y + 14, -34, 11, y + 17, -24);
            body.add("hood" + i);
            m.obj("lamp" + i).cylZ(1, 0, y + 7, -26, -25, 8, 10);
        }
        m.write("assets/minecraft/models/stress/signal.mqo");

        for (String[] s : new String[][]{{"STRESS_S_4Light", "scripts/stress/signal_4light.js"}, {"STRESS_S_Blink", "scripts/stress/signal_blink.js"}}) {
            text("assets/minecraft/models/json/ModelSignal_" + s[0] + ".json", "{\n"
                    + "  \"signalName\": \"" + s[0] + "\",\n"
                    + "  \"model\": {\n"
                    + "    \"modelFile\": \"stress/signal.mqo\",\n"
                    + "    \"textures\": [[\"body\", \"textures/stress/metal.png\", \"\"], [\"lamp\", \"textures/stress/lamp.png\", \"Light\"]],\n"
                    + "    \"rendererPath\": \"" + s[1] + "\"\n"
                    + "  },\n"
                    + "  \"buttonTexture\": \"textures/stress/button.png\",\n"
                    + "  \"smoothing\": true,\n"
                    + "  \"doCulling\": true,\n"
                    + "  \"tags\": \"rtmr stress\"\n"
                    + "}\n");
        }
        String head = "// RTMR stress pack signal\n"
                + "var renderClass = \"jp.ngt.rtm.render.SignalPartsRenderer\";\n"
                + "importPackage(Packages.org.lwjgl.opengl);\n"
                + "importPackage(Packages.jp.ngt.rtm.render);\n\n"
                + "var NAMES = " + jsArray(body) + ";\n"
                + "var P = [];\nvar LAMPS = [];\n\n"
                + "function init(par1, par2) {\n"
                + "  for (var i = 0; i < NAMES.length; i++) P.push(renderer.registerParts(new Parts(NAMES[i])));\n"
                + "  for (var i = 0; i < 4; i++) LAMPS.push(renderer.registerParts(new Parts(\"lamp\" + i)));\n"
                + "}\n\n"
                + "function renderBody() {\n"
                + "  for (var i = 0; i < P.length; i++) {\n"
                + "    GL11.glPushMatrix();\n"
                + "    P[i].render(renderer);\n"
                + "    GL11.glPopMatrix();\n"
                + "  }\n"
                + "}\n\n";
        script("scripts/stress/signal_4light.js", head
                + "function render(entity, pass, par3) {\n"
                + "  if (pass == 0) {\n"
                + "    renderBody();\n"
                + "  } else if (pass == 2) {\n"
                + "    var s = renderer.getSignal(entity);\n"
                + "    LAMPS[s <= 1 ? 0 : (s <= 3 ? 1 : (s <= 5 ? 2 : 3))].render(renderer);\n"
                + "  }\n"
                + "}\n");
        script("scripts/stress/signal_blink.js", head
                + "// the lamp blinks with the time: drawn differently every frame\n"
                + "function render(entity, pass, par3) {\n"
                + "  if (pass == 0) {\n"
                + "    renderBody();\n"
                + "  } else if (pass == 2) {\n"
                + "    if (Math.floor(renderer.getSystemTimeMillis() / 400) % 2 == 0) LAMPS[1].render(renderer);\n"
                + "  }\n"
                + "}\n");
    }

    // ------------------------------------------------------------------ sign boards

    static void signboards() throws IOException {
        for (int i = 1; i <= 4; ++i) {
            String t = String.format(Locale.ROOT, "stress_board%02d", i);
            text("assets/minecraft/textures/signboard/SignBoard_STRESS_B" + i + ".json", "{\n"
                    + "  \"texture\": \"" + t + "\",\n"
                    + "  \"height\": 1.0,\n  \"width\": 1.5,\n  \"depth\": 0.1,\n"
                    + "  \"frame\": 1,\n  \"animationCycle\": 1,\n  \"color\": 0,\n  \"lightValue\": 0\n}\n");
        }
        text("assets/minecraft/textures/signboard/SignBoard_STRESS_BAnim.json", "{\n"
                + "  \"texture\": \"stress_board_anim\",\n"
                + "  \"height\": 1.0,\n  \"width\": 1.5,\n  \"depth\": 0.1,\n"
                + "  \"frame\": 4,\n  \"animationCycle\": 5,\n  \"color\": 0,\n  \"lightValue\": 0\n}\n");
    }

    static void modelJson(String file, String name, String model, String textures, String script, String extra) throws IOException {
        text("assets/minecraft/models/json/" + file + ".json", "{\n"
                + "  \"name\": \"" + name + "\",\n"
                + "  \"model\": {\n"
                + "    \"modelFile\": \"" + model + "\",\n"
                + "    \"textures\": " + textures + ",\n"
                + "    \"rendererPath\": \"" + script + "\"\n"
                + "  },\n"
                + "  \"buttonTexture\": \"textures/stress/button.png\",\n"
                + "  " + extra + ",\n"
                + "  \"smoothing\": true,\n"
                + "  \"doCulling\": true,\n"
                + "  \"tags\": \"rtmr stress\"\n"
                + "}\n");
    }

    static String jsArray(List<String> l) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < l.size(); ++i) sb.append(i == 0 ? "" : ", ").append('"').append(l.get(i)).append('"');
        return sb.append(']').toString();
    }

    // ------------------------------------------------------------------ textures

    static void textures() throws IOException {
        solid("textures/stress/metal.png", new Color(150, 152, 158), 1);
        solid("textures/stress/ceramic.png", new Color(150, 90, 60), 2);
        solid("textures/stress/accent.png", new Color(200, 60, 40), 3);
        solid("textures/stress/wire.png", new Color(70, 55, 40), 4);
        solid("textures/stress/panel.png", new Color(40, 90, 170), 5);
        solid("textures/stress/lamp.png", new Color(90, 255, 120), 6);
        // the "Light" texture option draws the lit pass with <name>_light0..2.png (ModelObject / TextureSet)
        for (int i = 0; i < 3; ++i) solid("textures/stress/lamp_light" + i + ".png", new Color(150, 255, 170), 7 + i);
        BufferedImage btn = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = btn.createGraphics();
        g.setColor(new Color(60, 60, 70));
        g.fillRect(0, 0, 32, 32);
        g.setColor(new Color(255, 200, 40));
        g.fillRect(4, 4, 24, 24);
        g.setColor(Color.BLACK);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        g.drawString("ST", 7, 21);
        g.dispose();
        png("textures/stress/button.png", btn);
        Color[] cols = {new Color(20, 80, 170), new Color(20, 130, 60), new Color(180, 40, 40), new Color(210, 150, 20)};
        for (int i = 1; i <= 4; ++i) png(String.format(Locale.ROOT, "textures/signboard/stress_board%02d.png", i), board(cols[i - 1], "STRESS " + i, 1));
        BufferedImage anim = new BufferedImage(96, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D ga = anim.createGraphics();
        for (int f = 0; f < 4; ++f) ga.drawImage(board(cols[f], "FRAME " + (f + 1), 1), 0, f * 64, null);
        ga.dispose();
        png("textures/signboard/stress_board_anim.png", anim);
    }

    static BufferedImage board(Color bg, String label, int seed) {
        BufferedImage img = new BufferedImage(96, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(bg);
        g.fillRect(0, 0, 96, 64);
        g.setColor(Color.WHITE);
        g.fillRect(4, 4, 88, 4);
        g.fillRect(4, 56, 88, 4);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g.drawString(label, 8, 38);
        g.dispose();
        return img;
    }

    static void solid(String path, Color c, int seed) throws IOException {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(seed);
        for (int y = 0; y < 32; ++y) {
            for (int x = 0; x < 32; ++x) {
                int d = r.nextInt(24) - 12 + ((x / 8 + y / 8) % 2 == 0 ? 8 : -8);
                img.setRGB(x, y, new Color(clamp(c.getRed() + d), clamp(c.getGreen() + d), clamp(c.getBlue() + d)).getRGB());
            }
        }
        png(path, img);
    }

    static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    static void png(String path, BufferedImage img) throws IOException {
        Path p = src.resolve("assets/minecraft/" + path);
        Files.createDirectories(p.getParent());
        ImageIO.write(img, "png", p.toFile());
    }

    // ------------------------------------------------------------------ files

    static void script(String path, String body) throws IOException {
        text("assets/minecraft/" + path, body);
    }

    static void text(String path, String body) throws IOException {
        Path p = src.resolve(path);
        Files.createDirectories(p.getParent());
        Files.writeString(p, body, StandardCharsets.UTF_8);
    }

    static void zip(Path dir, Path zip) throws IOException {
        Files.createDirectories(zip.toAbsolutePath().getParent());
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.walk(dir)) {
            s.filter(Files::isRegularFile).sorted().forEach(files::add);
        }
        try (OutputStream os = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(os)) {
            for (Path f : files) {
                ZipEntry e = new ZipEntry(dir.relativize(f).toString().replace('\\', '/'));
                e.setTime(0L); // reproducible zip
                z.putNextEntry(e);
                z.write(Files.readAllBytes(f));
                z.closeEntry();
            }
        }
    }

    // ------------------------------------------------------------------ MQO writer (cm, Y up)

    static final class Mqo {
        final String[] materials;
        final List<Obj> objs = new ArrayList<>();

        Mqo(String... materials) {
            this.materials = materials;
        }

        Obj obj(String name) {
            Obj o = new Obj(name);
            this.objs.add(o);
            return o;
        }

        void write(String path) throws IOException {
            StringBuilder sb = new StringBuilder("Metasequoia Document\r\nFormat Text Ver 1.0\r\n\r\n");
            sb.append("Scene {\r\n\tpos 0.0000 0.0000 1500.0000\r\n\tlookat 0.0000 0.0000 0.0000\r\n\thead -0.5236\r\n\tpich 0.5236\r\n\tortho 0\r\n\tzoom2 5.0000\r\n\tamb 0.250 0.250 0.250\r\n}\r\n");
            sb.append("Material ").append(this.materials.length).append(" {\r\n");
            for (String m : this.materials) {
                sb.append("\t\"").append(m).append("\" shader(3) col(1.000 1.000 1.000 1.000) dif(0.800) amb(0.600) emi(0.000) spc(0.000) power(5.00) tex(\"")
                        .append(m).append(".png\")\r\n");
            }
            sb.append("}\r\n");
            for (Obj o : this.objs) o.write(sb);
            sb.append("Eof\r\n");
            text(path, sb.toString());
        }
    }

    static final class Obj {
        final String name;
        final List<double[]> v = new ArrayList<>();
        final List<String> f = new ArrayList<>();

        Obj(String name) {
            this.name = name;
        }

        int vert(double x, double y, double z) {
            this.v.add(new double[]{x, y, z});
            return this.v.size() - 1;
        }

        /** a face; written in MQO order (clockwise seen from outside, the loader reverses it) */
        void face(int mat, int[] idx, double[] uv, double[] out) {
            // Newell normal of the order given
            double nx = 0, ny = 0, nz = 0;
            for (int i = 0; i < idx.length; ++i) {
                double[] a = this.v.get(idx[i]), b = this.v.get(idx[(i + 1) % idx.length]);
                nx += (a[1] - b[1]) * (a[2] + b[2]);
                ny += (a[2] - b[2]) * (a[0] + b[0]);
                nz += (a[0] - b[0]) * (a[1] + b[1]);
            }
            boolean ccw = nx * out[0] + ny * out[1] + nz * out[2] > 0; // counter-clockwise seen from outside
            int n = idx.length;
            StringBuilder sb = new StringBuilder();
            sb.append(n).append(" V(");
            for (int i = 0; i < n; ++i) sb.append(i == 0 ? "" : " ").append(idx[ccw ? n - 1 - i : i]);
            sb.append(") M(").append(mat).append(") UV(");
            for (int i = 0; i < n; ++i) {
                int k = ccw ? n - 1 - i : i;
                sb.append(i == 0 ? "" : " ").append(fmt(uv[k * 2])).append(' ').append(fmt(uv[k * 2 + 1]));
            }
            sb.append(')');
            this.f.add(sb.toString());
        }

        Obj box(int mat, double x0, double y0, double z0, double x1, double y1, double z1) {
            int[] c = new int[8];
            for (int i = 0; i < 8; ++i) c[i] = this.vert((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1);
            double[] uv = {0, 0, 1, 0, 1, 1, 0, 1};
            this.face(mat, new int[]{c[1], c[3], c[7], c[5]}, uv, new double[]{1, 0, 0});
            this.face(mat, new int[]{c[0], c[4], c[6], c[2]}, uv, new double[]{-1, 0, 0});
            this.face(mat, new int[]{c[2], c[6], c[7], c[3]}, uv, new double[]{0, 1, 0});
            this.face(mat, new int[]{c[0], c[1], c[5], c[4]}, uv, new double[]{0, -1, 0});
            this.face(mat, new int[]{c[4], c[5], c[7], c[6]}, uv, new double[]{0, 0, 1});
            this.face(mat, new int[]{c[0], c[2], c[3], c[1]}, uv, new double[]{0, 0, -1});
            return this;
        }

        /** cylinder along Y at (cx, cz) from y0 to y1 */
        Obj cylY(int mat, double cx, double cz, double y0, double y1, double r, int seg) {
            return this.cyl(mat, 1, cx, cz, y0, y1, r, seg);
        }

        /** cylinder along Z at (cx, cy) from z0 to z1 */
        Obj cylZ(int mat, double cx, double cy, double z0, double z1, double r, int seg) {
            return this.cyl(mat, 2, cx, cy, z0, z1, r, seg);
        }

        private double[] p(int axis, double a, double b, double t) {
            return axis == 1 ? new double[]{a, t, b} : new double[]{a, b, t};
        }

        private Obj cyl(int mat, int axis, double ca, double cb, double t0, double t1, double r, int seg) {
            int[] lo = new int[seg], hi = new int[seg];
            for (int i = 0; i < seg; ++i) {
                double ang = Math.PI * 2 * i / seg;
                double a = ca + Math.cos(ang) * r, b = cb + Math.sin(ang) * r;
                double[] p0 = this.p(axis, a, b, t0), p1 = this.p(axis, a, b, t1);
                lo[i] = this.vert(p0[0], p0[1], p0[2]);
                hi[i] = this.vert(p1[0], p1[1], p1[2]);
            }
            for (int i = 0; i < seg; ++i) {
                int j = (i + 1) % seg;
                double mid = Math.PI * 2 * (i + 0.5) / seg;
                double[] out = this.p(axis, Math.cos(mid), Math.sin(mid), 0);
                double u0 = (double) i / seg, u1 = (double) (i + 1) / seg;
                this.face(mat, new int[]{lo[i], lo[j], hi[j], hi[i]}, new double[]{u0, 1, u1, 1, u1, 0, u0, 0}, out);
            }
            double[] capUv = new double[seg * 2];
            for (int i = 0; i < seg; ++i) {
                double ang = Math.PI * 2 * i / seg;
                capUv[i * 2] = 0.5 + Math.cos(ang) * 0.5;
                capUv[i * 2 + 1] = 0.5 + Math.sin(ang) * 0.5;
            }
            double dir = Math.signum(t1 - t0);
            this.face(mat, lo, capUv, this.p(axis, 0, 0, -dir));
            this.face(mat, hi, capUv, this.p(axis, 0, 0, dir));
            return this;
        }

        void write(StringBuilder sb) {
            sb.append("Object \"").append(this.name).append("\" {\r\n\tdepth 0\r\n\tfolding 0\r\n\tscale 1.000000 1.000000 1.000000\r\n")
                    .append("\trotation 0.000000 0.000000 0.000000\r\n\ttranslation 0.000000 0.000000 0.000000\r\n")
                    .append("\tvisible 15\r\n\tlocking 0\r\n\tshading 1\r\n\tfacet 59.5\r\n\tcolor 0.898 0.498 0.698\r\n\tcolor_type 0\r\n");
            sb.append("\tvertex ").append(this.v.size()).append(" {\r\n");
            for (double[] p : this.v) sb.append("\t\t").append(fmt(p[0])).append(' ').append(fmt(p[1])).append(' ').append(fmt(p[2])).append("\r\n");
            sb.append("\t}\r\n\tface ").append(this.f.size()).append(" {\r\n");
            for (String s : this.f) sb.append("\t\t").append(s).append("\r\n");
            sb.append("\t}\r\n}\r\n");
        }
    }

    static String fmt(double d) {
        return String.format(Locale.ROOT, "%.4f", d);
    }
}
