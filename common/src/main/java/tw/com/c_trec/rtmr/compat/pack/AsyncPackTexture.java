package tw.com.c_trec.rtmr.compat.pack;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * port (user decision 2026-11-14, async pack textures): an add-on pack texture registered in the vanilla TextureManager
 * like the SimpleTexture it replaces, but read + decoded on a background thread and uploaded in row slices over several
 * frames ({@link PackTextures}). Until the image is complete {@link #getId()} is the shared placeholder texture
 * (1x1, transparent; LegacyGL does not draw meshes while it is bound); then the id of a texture made with exactly the
 * calls of SimpleTexture#doLoad (TextureUtil.prepareImage + NativeImage.upload, same blur / clamp from the .mcmeta, no
 * mipmaps), so the loaded result is the same as before.
 * <p>
 * A resource reload (F3+T, pack manager) calls {@link #reset}: the image is decoded again in the background and the old
 * one stays bound until the new one is complete. {@link #close()} (TextureManager#release, replacing the entry) frees
 * the GL texture and drops a decode / upload in progress. Render thread only, except {@link #serial} (read by decoders).
 */
@Environment(EnvType.CLIENT)
public final class AsyncPackTexture extends AbstractTexture {
    final ResourceLocation location;
    /** GL texture of the last complete image, -1 = none yet */
    volatile int realId = -1;
    /** the last load failed (the missing texture replaced this one) */
    volatile boolean failed;
    /** load generation: a decode / upload of an older one is dropped */
    volatile int serial;
    /** glTexParameteri calls made while the placeholder stood in for this texture (pname, param pairs) */
    int[] deferredParams;
    /** setFilter while not loaded yet: {blur, mipmap} */
    boolean[] deferredFilter;
    /** bytes of the current image (w * h * 4), for the statistics */
    long bytes;
    /** System.nanoTime of the first request of the current load (statistics) */
    long requestedAt;
    private static boolean pbrRegistered;

    public AsyncPackTexture(ResourceLocation location) {
        this.location = location;
        if (!pbrRegistered) {
            pbrRegistered = true;
            // port (fix): the PBR maps (_n / _s) of pack textures under an Iris / Oculus shader pack
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisPbr.register(AsyncPackTexture.class, t -> ((AsyncPackTexture) t).location);
        }
    }

    public ResourceLocation location() {
        return this.location;
    }

    /** true once an image is uploaded (a reload in progress keeps the previous one: still true) */
    public boolean isReady() {
        return this.realId != -1;
    }

    /** TextureManager#register / #getTexture: start loading (nothing is read on this thread) */
    @Override
    public void load(ResourceManager resourceManager) {
        PackTextures.request(this, resourceManager);
    }

    @Override
    public int getId() {
        RenderSystem.assertOnRenderThreadOrInit();
        return this.realId != -1 ? this.realId : PackTextures.placeholderId();
    }

    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        if (this.realId == -1) {
            // would change the shared placeholder; applied to the image once it is uploaded
            this.deferredFilter = new boolean[]{blur, mipmap};
            return;
        }
        super.setFilter(blur, mipmap);
    }

    /** dispose (AbstractTexture#close calls it): GL texture freed, a pending decode / upload dropped */
    @Override
    public void releaseId() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(this::releaseId);
            return;
        }
        ++this.serial;
        PackTextures.dropUpload(this);
        if (this.realId != -1) {
            com.mojang.blaze3d.platform.TextureUtil.releaseTextureId(this.realId);
            this.realId = -1;
            PackTextures.onReleased(this);
        }
        this.deferredParams = null;
        this.deferredFilter = null;
    }

    @Override
    public String toString() {
        return "AsyncPackTexture[" + this.location + (this.realId != -1 ? ", id " + this.realId : ", loading") + "]";
    }
}
