package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** 1.12 {@code DefaultVertexFormats}: which elements a {@link BufferBuilder} passes on */
@Environment(EnvType.CLIENT)
public final class DefaultVertexFormats {
    public record Format(boolean tex, boolean color, boolean normal, boolean lightmap) {
    }

    public static final Format POSITION = new Format(false, false, false, false);
    public static final Format POSITION_COLOR = new Format(false, true, false, false);
    public static final Format POSITION_TEX = new Format(true, false, false, false);
    public static final Format POSITION_NORMAL = new Format(false, false, true, false);
    public static final Format POSITION_TEX_COLOR = new Format(true, true, false, false);
    public static final Format POSITION_TEX_NORMAL = new Format(true, false, true, false);
    public static final Format POSITION_TEX_LMAP_COLOR = new Format(true, true, false, true);
    public static final Format POSITION_TEX_COLOR_NORMAL = new Format(true, true, true, false);
    public static final Format BLOCK = new Format(true, true, false, true);
    public static final Format ITEM = new Format(true, true, true, false);
    public static final Format OLDMODEL_POSITION_TEX_NORMAL = POSITION_TEX_NORMAL;
    public static final Format PARTICLE_POSITION_TEX_COLOR_LMAP = new Format(true, true, false, true);

    private DefaultVertexFormats() {
    }
}
