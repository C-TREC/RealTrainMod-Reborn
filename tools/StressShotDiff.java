import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * dev tool (StressBenchSelfTest): compares the screenshots of a stress bench run.
 * <pre>
 *   java tools/StressShotDiff.java &lt;tag&gt; [docs dir]
 * </pre>
 * Per change k (-Drtm.stressbenchtest.changes=true): docs/stresschg_&lt;tag&gt;_&lt;k&gt;_regions.png against _truthA.png,
 * pixels that differ between _truthA and _truthB or between _regions and _regionsB (animated scripts; grown by a few pixels) left out.
 * Writes docs/stresschg_&lt;tag&gt;_&lt;k&gt;_diff.png (red: differs outside the animation, yellow: inside it) and prints the
 * differing pixel counts and their bounding box. Exit code 1 when a change has differing pixels outside the animation.
 */
public final class StressShotDiff {
    private static final int TOL = 24, GROW = 6;

    public static void main(String[] args) throws Exception {
        String tag = args.length > 0 ? args[0] : "test";
        File dir = new File(args.length > 1 ? args[1] : "docs");
        boolean bad = false;
        for (int k = 0; ; ++k) {
            File reg = new File(dir, "stresschg_" + tag + "_" + k + "_regions.png");
            File ta = new File(dir, "stresschg_" + tag + "_" + k + "_truthA.png");
            File tb = new File(dir, "stresschg_" + tag + "_" + k + "_truthB.png");
            File rb = new File(dir, "stresschg_" + tag + "_" + k + "_regionsB.png");
            if (!reg.exists() || !ta.exists() || !tb.exists() || !rb.exists()) {
                if (k == 0) System.out.println("no screenshots stresschg_" + tag + "_0_* in " + dir);
                break;
            }
            bad |= compare("change " + k, ImageIO.read(reg), ImageIO.read(rb), ImageIO.read(ta), ImageIO.read(tb), new File(dir, "stresschg_" + tag + "_" + k + "_diff.png"));
        }
        System.exit(bad ? 1 : 0);
    }

    private static boolean differs(int a, int b, int tol) {
        for (int s = 0; s < 24; s += 8) {
            if (Math.abs(((a >> s) & 255) - ((b >> s) & 255)) > tol) return true;
        }
        return false;
    }

    static boolean compare(String what, BufferedImage reg, BufferedImage regB, BufferedImage a, BufferedImage b, File out) throws Exception {
        int w = a.getWidth(), h = a.getHeight();
        boolean[] anim = new boolean[w * h];
        for (int y = 0; y < h; ++y) {
            for (int x = 0; x < w; ++x) {
                if (!differs(a.getRGB(x, y), b.getRGB(x, y), 8) && !differs(reg.getRGB(x, y), regB.getRGB(x, y), 8)) continue;
                for (int dy = -GROW; dy <= GROW; ++dy) {
                    for (int dx = -GROW; dx <= GROW; ++dx) {
                        int xx = x + dx, yy = y + dy;
                        if (xx >= 0 && yy >= 0 && xx < w && yy < h) anim[yy * w + xx] = true;
                    }
                }
            }
        }
        BufferedImage d = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int outside = 0, inside = 0, animPx = 0, x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int y = 0; y < h; ++y) {
            for (int x = 0; x < w; ++x) {
                int p = a.getRGB(x, y);
                int grey = (((p >> 16) & 255) + ((p >> 8) & 255) + (p & 255)) / 9;
                int c = grey * 0x010101;
                boolean m = anim[y * w + x];
                if (m) animPx++;
                if (differs(reg.getRGB(x, y), p, TOL)) {
                    if (m) {
                        inside++;
                        c = 0xFFFF00;
                    } else {
                        outside++;
                        c = 0xFF0000;
                        x0 = Math.min(x0, x);
                        y0 = Math.min(y0, y);
                        x1 = Math.max(x1, x);
                        y1 = Math.max(y1, y);
                    }
                }
                d.setRGB(x, y, c);
            }
        }
        ImageIO.write(d, "png", out);
        System.out.printf("%s: %d px differ outside the animation%s, %d inside it (animation %d px of %d)%n", what, outside,
                outside > 0 ? " in [" + x0 + "," + y0 + " - " + x1 + "," + y1 + "]" : "", inside, animPx, w * h);
        return outside > 0;
    }
}
