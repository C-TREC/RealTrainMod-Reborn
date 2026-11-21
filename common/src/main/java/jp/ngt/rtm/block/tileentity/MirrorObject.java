/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.block.tileentity;

import tw.com.c_trec.rtmr.block.tileentity.MirrorWorldRenderer;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import jp.ngt.ngtlib.block.EnumFace;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.block.BlockMirror.MirrorType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 同じ鏡面に属するMirrorComponentの集合
 * <p>
 * port (user decision 2026-11-13: mirror reflections drawn): KaizPatchX 1.7.10 MirrorObject. AppleExtended 1.12 had an
 * empty dummy (mirrors invisible). The 1.7.10 DummyViewer entity is replaced by the view point fields, the Framebuffer
 * by a {@link TextureTarget}, DummyRenderer / SubRenderGlobal by {@link MirrorWorldRenderer}. Client only.
 */
public class MirrorObject {
    public static final List<MirrorObject> MIRROR_OBJECTS = new ArrayList<>();
    private static int tick;

    private final List<MirrorComponent> components = new ArrayList<>();
    /** created on the render thread at the first update (1.7.10: in the constructor, on the client thread) */
    private TextureTarget buffer;

    public MirrorType type;
    public EnumFace face;
    public Vec3 facePos;

    private boolean skipRender;
    public float top;
    public float bottom;
    public float left;
    public float right;
    public float depth;

    /** 1.7.10 DummyViewer position / rotation (yaw + 180 about Y, then pitch about X) */
    public double viewX;
    public double viewY;
    public double viewZ;
    public float viewYaw;
    public float viewPitch;

    private MirrorObject(EnumFace par1, Vec3 par2, MirrorType par3) {
        this.face = par1;
        this.facePos = par2;
        this.type = par3;
    }

    public static void add(Level world, MirrorComponent par1, EnumFace par2, MirrorType par3) {
        Vec3 vec = par1.getMirrorPos(par2);

        for (MirrorObject obj : MIRROR_OBJECTS) {
            if (par2 == obj.face && obj.facePos.equals(vec)) {
                obj.components.add(par1);
                par1.mirrorObject = obj;
                return;
            }
        }

        MirrorObject obj2 = new MirrorObject(par2, vec, par3);
        obj2.components.add(par1);
        par1.mirrorObject = obj2;
        MIRROR_OBJECTS.add(obj2);
    }

    public static void remove(MirrorComponent par1) {
        for (int i = 0; i < MIRROR_OBJECTS.size(); ++i) {
            MirrorObject obj = MIRROR_OBJECTS.get(i);
            if (obj.components.contains(par1)) {
                obj.components.remove(par1);
                if (obj.components.isEmpty()) {
                    MIRROR_OBJECTS.remove(i);
                    obj.onRemoved();
                }
                return;
            }
        }
    }

    /** port: leaving a world (1.20 does not unload the client chunks one by one then) */
    public static void clearAll() {
        for (MirrorObject obj : MIRROR_OBJECTS) {
            obj.onRemoved();
        }
        MIRROR_OBJECTS.clear();
    }

    /** test hook: the mirror texture as drawn last (null before the first update) */
    public TextureTarget getTarget() {
        return this.buffer;
    }

    /** 1.7.10 onTick(DummyRenderer) (RenderMirror#update, client tick start): every mirrorRenderingFrequency ticks */
    public static void onTick(float partialTicks) {
        ++tick;

        if (tick >= RTMConfig.mirrorRenderingFrequency) {
            tick = 0;
            for (MirrorObject obj : new ArrayList<>(MIRROR_OBJECTS)) {
                obj.update(partialTicks);
            }
        }
    }

    private void onRemoved() {
        TextureTarget target = this.buffer;
        this.buffer = null;
        if (target != null) {
            RenderSystem.recordRenderCall(target::destroyBuffers);
        }
    }

    private void update(float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        // 1.7.10 mc.renderViewEntity position (eye)
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();

        this.skipRender = !this.setViewPosition(eye);

        this.clear();
        this.updateMirrorComponents(eye, mc.level);
        this.updateViewFrustrum();

        if (this.skipRender) {
            this.clear();
            return;
        }

        MirrorWorldRenderer.render(this, this.getBuffer(), partialTicks);
    }

    private TextureTarget getBuffer() {
        int size = RTMConfig.mirrorTextureSize;
        if (this.buffer == null) {
            this.buffer = new TextureTarget(size, size, true, Minecraft.ON_OSX);
            this.buffer.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        } else if (this.buffer.width != size) {
            this.buffer.resize(size, size, Minecraft.ON_OSX);
        }
        return this.buffer;
    }

    private void updateMirrorComponents(Vec3 eye, Level level) {
        boolean b = true;
        for (MirrorComponent component : this.components) {
            component.update(this, eye, level);
            b &= component.skipRender();
        }
        this.skipRender |= b;
    }

    /**
     * @return 鏡面がプレーヤーから見えてるかどうか
     */
    private boolean setViewPosition(Vec3 eye) {
        double x0 = eye.x - this.facePos.x;
        double y0 = eye.y - this.facePos.y;
        double z0 = eye.z - this.facePos.z;

        double vx = x0 * (double) this.face.flip[0] + this.facePos.x;
        double vy = y0 * (double) this.face.flip[1] + this.facePos.y;
        double vz = z0 * (double) this.face.flip[2] + this.facePos.z;
        this.setViewPoint(vx, vy, vz);

        double d0 = x0 * (double) this.face.normal[0] + y0 * (double) this.face.normal[1] + z0 * (double) this.face.normal[2];
        this.depth = Math.abs((float) d0);
        return d0 > 0.0D;
    }

    private void clear() {
        this.top = 0.0F;
        this.bottom = 0.0F;
        this.left = 0.0F;
        this.right = 0.0F;
    }

    private void updateViewFrustrum() {
        this.components.forEach(component -> component.updateFrustrum(this.top, this.bottom, this.left, this.right));
    }

    private void setViewPoint(double px, double py, double pz) {
        float yaw = 0.0F;
        float pitch = 0.0F;
        switch (this.face) {
            case BOTTOM:
                pitch = -90.0F;
                break;
            case TOP:
                pitch = 90.0F;
                break;
            case BACK:
                yaw = 180.0F;
                break;
            case FRONT:
                yaw = 0.0F;
                break;
            case LEFT:
                yaw = 90.0F;
                break;
            case RIGHT:
                yaw = -90.0F;
                break;
            default:
                break;
        }

        this.viewX = px;
        this.viewY = py;
        this.viewZ = pz;
        this.viewYaw = yaw;
        this.viewPitch = pitch;
    }

    public void setSize(float t, float b, float l, float r) {
        if (t > this.top) {
            this.top = t;
        }

        if (b < this.bottom) {
            this.bottom = b;
        }

        if (l < this.left) {
            this.left = l;
        }

        if (r > this.right) {
            this.right = r;
        }
    }

    public boolean skipRender() {
        return this.skipRender;
    }

    /** 1.7.10 bindTexture (Framebuffer#bindFramebufferTexture): the colour texture, -1 before the first update */
    public int getTextureId() {
        return this.buffer == null ? -1 : this.buffer.getColorTextureId();
    }
}
