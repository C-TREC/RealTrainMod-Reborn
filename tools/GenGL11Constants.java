import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.TreeMap;

/**
 * Prints the constant block of {@code tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11}: every public static final field of
 * LWJGL3 {@code org.lwjgl.opengl.GL11} (its own and the ones inherited from GL11C), redeclared.
 * <p>
 * Why: Nashorn (dynalink) shows a class's own static members only, so a script's {@code GL11.GL_TEXTURE_2D} on the
 * compat class (which only extends LWJGL's GL11) was undefined, i.e. 0 for an int parameter.
 * <p>
 * Run: {@code java -cp <lwjgl-3.x.jar>;<lwjgl-opengl-3.x.jar> tools/GenGL11Constants.java > out.txt}
 * (classes are not initialised, no natives needed); paste between the GENERATED markers. Regenerate when LWJGL changes.
 */
public class GenGL11Constants {
    public static void main(String[] args) throws Exception {
        Class<?> gl11 = Class.forName("org.lwjgl.opengl.GL11", false, GenGL11Constants.class.getClassLoader());
        Map<String, Field> fields = new TreeMap<>();
        for (Field f : gl11.getFields()) {
            int m = f.getModifiers();
            if (Modifier.isStatic(m) && Modifier.isFinal(m) && f.getName().startsWith("GL_")) {
                fields.put(f.getName(), f);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Field f : fields.values()) {
            sb.append("    public static final ").append(f.getType().getSimpleName()).append(' ').append(f.getName())
                    .append(" = org.lwjgl.opengl.GL11.").append(f.getName()).append(";\n");
        }
        System.out.print(sb);
        System.err.println(fields.size() + " constants");
    }
}
